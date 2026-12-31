package com.example.domain.model

import java.util.LinkedHashMap
import java.util.Locale

enum class MarkdownAlertType(val label: String) {
    NOTE("Note"),
    TIP("Tip"),
    IMPORTANT("Important"),
    WARNING("Warning"),
    CAUTION("Caution")
}

enum class TableAlignment {
    LEFT,
    CENTER,
    RIGHT
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String, val isClosed: Boolean = true) : MarkdownBlock
    data class TaskItem(val text: String, val isChecked: Boolean, val indent: Int = 0) : MarkdownBlock
    data class BulletItem(val text: String, val indent: Int = 0) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String, val indent: Int = 0) : MarkdownBlock
    data class BlockQuote(val text: String, val alertType: MarkdownAlertType? = null) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlignment>,
        val rows: List<List<String>>
    ) : MarkdownBlock
    data class Details(
        val summary: String,
        val body: String,
        val isClosed: Boolean = true
    ) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

/**
 * Represents a display entry in [MarkdownContentView]: either a standalone top-level block,
 * or a foldable heading section containing all subordinate blocks up to the next heading
 * of equal or higher level.
 */
sealed interface MarkdownSectionNode {
    data class Single(val index: Int, val block: MarkdownBlock) : MarkdownSectionNode
    data class Section(
        val headingIndex: Int,
        val heading: MarkdownBlock.Heading,
        val children: List<Pair<Int, MarkdownBlock>>
    ) : MarkdownSectionNode
}

/**
 * High-performance single-pass GitHub Flavored Markdown (GFM) block parser
 * with bounded LRU caching.
 *
 * Supports:
 * - ATX headings (# .. ######)
 * - Fenced code blocks using ```, ~~~, ''' or """ (both multi-line and single-line)
 * - GFM tables with column alignment
 * - Multi-line blockquotes and GitHub Alerts ([!NOTE], [!TIP], [!IMPORTANT], [!WARNING], [!CAUTION])
 * - Foldable <details><summary>...</summary>...</details> blocks
 * - Nested bullet, numbered, and task checklist items
 * - Horizontal rules (---, ***, ___)
 */
object MarkdownParser {
    private const val MAX_CACHE_ENTRIES = 64
    private val SKILL_STRIP_REGEX = Regex("[*_`]+")
    private val SLUG_REGEX = Regex("[^a-z0-9]+")

    private val parseCache = object : LinkedHashMap<String, List<MarkdownBlock>>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<MarkdownBlock>>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun clearCache() {
        synchronized(parseCache) { parseCache.clear() }
    }

    fun parse(raw: String): List<MarkdownBlock> {
        if (raw.isEmpty()) return emptyList()
        synchronized(parseCache) {
            parseCache[raw]?.let { return it }
        }

        val blocks = parseInternal(raw)
        synchronized(parseCache) {
            parseCache[raw] = blocks
        }
        return blocks
    }

    /**
     * Groups flat parsed blocks into foldable heading sections so structured responses
     * can be folded in and out cleanly. Only headings with at least one child block
     * become foldable [MarkdownSectionNode.Section] entries.
     */
    fun groupIntoSections(blocks: List<MarkdownBlock>): List<MarkdownSectionNode> {
        if (blocks.isEmpty()) return emptyList()
        val result = ArrayList<MarkdownSectionNode>(blocks.size)
        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            if (block is MarkdownBlock.Heading) {
                val children = ArrayList<Pair<Int, MarkdownBlock>>()
                var j = i + 1
                while (j < blocks.size) {
                    val next = blocks[j]
                    if (next is MarkdownBlock.Heading && next.level <= block.level) {
                        break
                    }
                    children.add(j to next)
                    j++
                }
                if (children.isNotEmpty()) {
                    result.add(
                        MarkdownSectionNode.Section(
                            headingIndex = i,
                            heading = block,
                            children = children
                        )
                    )
                    i = j
                    continue
                }
            }
            result.add(MarkdownSectionNode.Single(i, block))
            i++
        }
        return result
    }

    private data class LineSlice(
        val lineStart: Int,
        val lineEnd: Int,
        val trimmedStart: Int,
        val trimmedEnd: Int,
        val indentSpaces: Int,
        val nextPos: Int
    ) {
        val trimmedLen: Int get() = trimmedEnd - trimmedStart
    }

    private fun readLine(raw: String, pos: Int): LineSlice {
        val len = raw.length
        val nl = raw.indexOf('\n', pos)
        val rawEnd = if (nl >= 0) nl else len
        val lineEnd = if (rawEnd > pos && raw[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd
        var start = pos
        var spaces = 0
        while (start < lineEnd && (raw[start] == ' ' || raw[start] == '\t')) {
            spaces += if (raw[start] == '\t') 2 else 1
            start++
        }
        var trimmedEnd = lineEnd
        while (trimmedEnd > start && (raw[trimmedEnd - 1] == ' ' || raw[trimmedEnd - 1] == '\t')) {
            trimmedEnd--
        }
        return LineSlice(
            lineStart = pos,
            lineEnd = lineEnd,
            trimmedStart = start,
            trimmedEnd = trimmedEnd,
            indentSpaces = spaces,
            nextPos = if (nl >= 0) nl + 1 else len
        )
    }

    private fun parseInternal(raw: String): List<MarkdownBlock> {
        val len = raw.length
        val blocks = ArrayList<MarkdownBlock>(12)
        val paragraphBuf = StringBuilder()
        val codeBuf = StringBuilder()
        val quoteBuf = StringBuilder()
        val detailsBuf = StringBuilder()

        var inCodeFence = false
        var fenceChar = '`'
        var fenceLen = 3
        var fenceLang: String? = null
        var hasCodeLine = false

        var inDetails = false
        var detailsSummary = "Details"
        var hasDetailsLine = false

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                var end = paragraphBuf.length
                while (end > 0 && paragraphBuf[end - 1].isWhitespace()) end--
                if (end > 0) {
                    emitParagraphWithInlineFences(paragraphBuf.substring(0, end), blocks)
                }
                paragraphBuf.setLength(0)
            }
        }

        fun flushQuote() {
            if (quoteBuf.isNotEmpty()) {
                val content = quoteBuf.toString().trim()
                quoteBuf.setLength(0)
                if (content.isNotEmpty()) {
                    val (alertType, cleaned) = extractAlert(content)
                    blocks.add(MarkdownBlock.BlockQuote(cleaned, alertType))
                }
            }
        }

        fun flushPendingText() {
            flushParagraph()
            flushQuote()
        }

        var pos = 0
        while (pos < len) {
            val line = readLine(raw, pos)
            val start = line.trimmedStart
            val trimmedEnd = line.trimmedEnd
            val trimmedLen = line.trimmedLen
            pos = line.nextPos

            // Inside <details> block
            if (inDetails) {
                val lowerTrimmed = if (trimmedLen in 10..12) {
                    raw.substring(start, trimmedEnd).lowercase(Locale.ROOT)
                } else {
                    ""
                }
                if (lowerTrimmed == "</details>") {
                    blocks.add(
                        MarkdownBlock.Details(
                            summary = detailsSummary.ifBlank { "Details" },
                            body = detailsBuf.toString().trim(),
                            isClosed = true
                        )
                    )
                    detailsBuf.setLength(0)
                    detailsSummary = "Details"
                    hasDetailsLine = false
                    inDetails = false
                } else {
                    val trimmedLine = raw.substring(start, trimmedEnd)
                    if (!hasDetailsLine &&
                        detailsSummary == "Details" &&
                        trimmedLine.startsWith("<summary", ignoreCase = true) &&
                        trimmedLine.contains("</summary>", ignoreCase = true)
                    ) {
                        val openEnd = trimmedLine.indexOf('>')
                        val closeStart = trimmedLine.indexOf("</summary>", ignoreCase = true)
                        if (openEnd in 0 until closeStart) {
                            detailsSummary = trimmedLine.substring(openEnd + 1, closeStart).trim()
                            val rest = trimmedLine.substring(closeStart + 10).trim()
                            if (rest.isNotEmpty()) {
                                detailsBuf.append(rest)
                                hasDetailsLine = true
                            }
                            continue
                        }
                    }
                    if (hasDetailsLine) detailsBuf.append('\n')
                    detailsBuf.append(raw, line.lineStart, line.lineEnd)
                    hasDetailsLine = true
                }
                continue
            }

            // Inside fenced code block (```, ~~~, ''', """)
            if (inCodeFence) {
                if (isClosingFence(raw, start, trimmedEnd, fenceChar, fenceLen)) {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = fenceLang,
                            code = codeBuf.toString(),
                            isClosed = true
                        )
                    )
                    codeBuf.setLength(0)
                    hasCodeLine = false
                    fenceLang = null
                    inCodeFence = false
                } else {
                    if (hasCodeLine) codeBuf.append('\n')
                    codeBuf.append(raw, line.lineStart, line.lineEnd)
                    hasCodeLine = true
                }
                continue
            }

            // Blank line
            if (trimmedLen == 0) {
                flushPendingText()
                continue
            }

            val first = raw[start]

            // Opening fenced code block: ```, ~~~, ''', or """
            val fenceCandidate = detectFenceOpening(raw, start, trimmedEnd)
            if (fenceCandidate != null) {
                flushPendingText()
                val (fChar, fLen, langOrInline, inlineCode) = fenceCandidate
                if (inlineCode != null) {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = langOrInline,
                            code = inlineCode,
                            isClosed = true
                        )
                    )
                } else {
                    inCodeFence = true
                    fenceChar = fChar
                    fenceLen = fLen
                    fenceLang = langOrInline
                    codeBuf.setLength(0)
                    hasCodeLine = false
                }
                continue
            }

            // Opening <details> tag
            if (first == '<' && raw.regionMatches(start, "<details", 0, 8, ignoreCase = true)) {
                val closeTagEnd = raw.indexOf('>', start + 8)
                if (closeTagEnd in (start + 8) until trimmedEnd) {
                    flushPendingText()
                    inDetails = true
                    detailsSummary = "Details"
                    detailsBuf.setLength(0)
                    hasDetailsLine = false
                    val afterOpen = raw.substring(closeTagEnd + 1, trimmedEnd).trim()
                    if (afterOpen.isNotEmpty()) {
                        if (afterOpen.startsWith("<summary", ignoreCase = true) &&
                            afterOpen.contains("</summary>", ignoreCase = true)
                        ) {
                            val sOpenEnd = afterOpen.indexOf('>')
                            val sCloseStart = afterOpen.indexOf("</summary>", ignoreCase = true)
                            if (sOpenEnd in 0 until sCloseStart) {
                                detailsSummary = afterOpen.substring(sOpenEnd + 1, sCloseStart).trim()
                                val tail = afterOpen.substring(sCloseStart + 10).trim()
                                if (tail.endsWith("</details>", ignoreCase = true)) {
                                    blocks.add(
                                        MarkdownBlock.Details(
                                            summary = detailsSummary.ifBlank { "Details" },
                                            body = tail.dropLast(10).trim(),
                                            isClosed = true
                                        )
                                    )
                                    inDetails = false
                                } else if (tail.isNotEmpty()) {
                                    detailsBuf.append(tail)
                                    hasDetailsLine = true
                                }
                            }
                        } else if (afterOpen.endsWith("</details>", ignoreCase = true)) {
                            blocks.add(
                                MarkdownBlock.Details(
                                    summary = "Details",
                                    body = afterOpen.dropLast(10).trim(),
                                    isClosed = true
                                )
                            )
                            inDetails = false
                        } else {
                            detailsBuf.append(afterOpen)
                            hasDetailsLine = true
                        }
                    }
                    continue
                }
            }

            // Block quote: > text (merges consecutive lines!)
            if (first == '>') {
                flushParagraph()
                var qStart = start + 1
                while (qStart < trimmedEnd && (raw[qStart] == ' ' || raw[qStart] == '\t')) qStart++
                if (quoteBuf.isNotEmpty()) quoteBuf.append('\n')
                quoteBuf.append(raw, qStart, trimmedEnd)
                continue
            } else if (quoteBuf.isNotEmpty()) {
                flushQuote()
            }

            // GFM Table: header row containing '|' followed by separator row
            if (raw.indexOf('|', start).let { it >= 0 && it < trimmedEnd } && pos < len) {
                val sepLine = readLine(raw, pos)
                val headerCells = splitTableRow(raw, start, trimmedEnd)
                val alignments = parseTableSeparator(raw, sepLine.trimmedStart, sepLine.trimmedEnd)
                if (headerCells.isNotEmpty() && alignments != null && headerCells.size == alignments.size) {
                    flushParagraph()
                    val rows = ArrayList<List<String>>()
                    var tablePos = sepLine.nextPos
                    while (tablePos < len) {
                        val rowLine = readLine(raw, tablePos)
                        if (rowLine.trimmedLen == 0) break
                        val pipeIdx = raw.indexOf('|', rowLine.trimmedStart)
                        if (pipeIdx < 0 || pipeIdx >= rowLine.trimmedEnd) break
                        val cells = splitTableRow(raw, rowLine.trimmedStart, rowLine.trimmedEnd)
                        if (cells.isEmpty()) break
                        val normalizedRow = ArrayList<String>(headerCells.size)
                        for (c in 0 until headerCells.size) {
                            normalizedRow.add(cells.getOrElse(c) { "" })
                        }
                        rows.add(normalizedRow)
                        tablePos = rowLine.nextPos
                    }
                    blocks.add(
                        MarkdownBlock.Table(
                            headers = headerCells,
                            alignments = alignments,
                            rows = rows
                        )
                    )
                    pos = tablePos
                    continue
                }
            }

            // Divider: ---, ***, ___
            if (trimmedLen >= 3 && (first == '-' || first == '*' || first == '_') && isAllChar(raw, start, trimmedEnd, first)) {
                flushParagraph()
                blocks.add(MarkdownBlock.Divider)
                continue
            }

            // Heading: #..###### text
            if (first == '#') {
                var hEnd = start
                while (hEnd < trimmedEnd && hEnd - start < 6 && raw[hEnd] == '#') hEnd++
                val level = hEnd - start
                if (hEnd < trimmedEnd && raw[hEnd] == ' ') {
                    var tStart = hEnd + 1
                    while (tStart < trimmedEnd && raw[tStart] == ' ') tStart++
                    if (tStart < trimmedEnd) {
                        flushParagraph()
                        blocks.add(MarkdownBlock.Heading(level = level, text = raw.substring(tStart, trimmedEnd)))
                        continue
                    }
                }
            }

            val indentLevel = (line.indentSpaces / 2).coerceIn(0, 4)

            // Bullet or Task item: -, *, +, •
            if ((first == '-' || first == '*' || first == '+' || first == '•') &&
                start + 1 < trimmedEnd &&
                (raw[start + 1] == ' ' || raw[start + 1] == '\t')
            ) {
                var bStart = start + 2
                while (bStart < trimmedEnd && (raw[bStart] == ' ' || raw[bStart] == '\t')) bStart++
                if (bStart < trimmedEnd) {
                    flushParagraph()
                    // GitHub-style task checkbox: [ ] or [x] / [X]
                    if ((first == '-' || first == '*' || first == '+') &&
                        trimmedEnd - bStart >= 4 &&
                        raw[bStart] == '[' && raw[bStart + 2] == ']' && raw[bStart + 3] == ' ' &&
                        (raw[bStart + 1] == ' ' || raw[bStart + 1] == 'x' || raw[bStart + 1] == 'X')
                    ) {
                        val checked = raw[bStart + 1] != ' '
                        var tStart = bStart + 4
                        while (tStart < trimmedEnd && raw[tStart] == ' ') tStart++
                        blocks.add(
                            MarkdownBlock.TaskItem(
                                text = raw.substring(tStart, trimmedEnd),
                                isChecked = checked,
                                indent = indentLevel
                            )
                        )
                    } else {
                        blocks.add(
                            MarkdownBlock.BulletItem(
                                text = raw.substring(bStart, trimmedEnd),
                                indent = indentLevel
                            )
                        )
                    }
                    continue
                }
            }

            // Numbered item: 1. text or 1) text
            if (first in '0'..'9') {
                var dEnd = start
                while (dEnd < trimmedEnd && raw[dEnd] in '0'..'9') dEnd++
                if (dEnd + 1 < trimmedEnd && (raw[dEnd] == '.' || raw[dEnd] == ')') &&
                    (raw[dEnd + 1] == ' ' || raw[dEnd + 1] == '\t')
                ) {
                    var nStart = dEnd + 2
                    while (nStart < trimmedEnd && (raw[nStart] == ' ' || raw[nStart] == '\t')) nStart++
                    if (nStart < trimmedEnd) {
                        flushParagraph()
                        blocks.add(
                            MarkdownBlock.NumberedItem(
                                number = raw.substring(start, dEnd),
                                text = raw.substring(nStart, trimmedEnd),
                                indent = indentLevel
                            )
                        )
                        continue
                    }
                }
            }

            // Plain paragraph line
            if (paragraphBuf.isNotEmpty()) paragraphBuf.append('\n')
            paragraphBuf.append(raw, line.lineStart, line.lineEnd)
        }

        if (inCodeFence) {
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = fenceLang,
                    code = codeBuf.toString(),
                    isClosed = false
                )
            )
        } else if (inDetails) {
            blocks.add(
                MarkdownBlock.Details(
                    summary = detailsSummary.ifBlank { "Details" },
                    body = detailsBuf.toString().trim(),
                    isClosed = false
                )
            )
        } else {
            flushPendingText()
        }

        return blocks
    }

    private data class FenceOpening(
        val fenceChar: Char,
        val fenceLen: Int,
        val language: String?,
        val inlineCode: String?
    )

    private fun detectFenceOpening(raw: String, start: Int, end: Int): FenceOpening? {
        val len = end - start
        if (len < 3) return null
        val ch = raw[start]
        if (ch != '`' && ch != '~' && ch != '\'' && ch != '"') return null
        var fEnd = start
        while (fEnd < end && raw[fEnd] == ch) fEnd++
        val fLen = fEnd - start
        if (fLen < 3) return null
        val delim = raw.substring(start, fEnd)

        // Check for single-line fenced code block: '''code''' or ```kt code``` or """json"""
        val restStart = fEnd
        if (restStart < end) {
            val closeIdx = raw.indexOf(delim, restStart)
            if (closeIdx > restStart && closeIdx + fLen <= end) {
                var afterCloseValid = true
                for (k in closeIdx + fLen until end) {
                    if (raw[k] != ' ' && raw[k] != '\t') {
                        afterCloseValid = false
                        break
                    }
                }
                if (afterCloseValid) {
                    val inner = raw.substring(restStart, closeIdx).trim()
                    if (inner.isNotEmpty()) {
                        val (lang, code) = splitOptionalInlineLang(inner)
                        return FenceOpening(ch, fLen, lang, code)
                    }
                }
            }
        }

        // Standard multi-line fence opening: ```lang / '''lang / """lang / ~~~lang
        val rawLang = raw.substring(restStart, end).trim()
        if (rawLang.isEmpty()) {
            return FenceOpening(ch, fLen, null, null)
        }
        // Only treat as a language tag if all chars are valid language characters
        for (k in rawLang.indices) {
            val c = rawLang[k]
            val ok = (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') ||
                c == '_' || c == '+' || c == '#' || c == '-'
            if (!ok) return null
        }
        return FenceOpening(ch, fLen, rawLang, null)
    }

    private fun isClosingFence(
        raw: String,
        start: Int,
        end: Int,
        fenceChar: Char,
        minFenceLen: Int
    ): Boolean {
        val len = end - start
        if (len < minFenceLen) return false
        for (i in start until end) {
            if (raw[i] != fenceChar) return false
        }
        return true
    }

    /**
     * Splits a single-line paragraph containing embedded triple-quote/backtick code snippets
     * (e.g., `Try '''val x = 1''' now`) into alternating text and [MarkdownBlock.CodeBlock] blocks.
     */
    private fun emitParagraphWithInlineFences(text: String, out: MutableList<MarkdownBlock>) {
        if (text.indexOf("'''") < 0 && text.indexOf("\"\"\"") < 0 && text.indexOf("```") < 0) {
            out.add(MarkdownBlock.Paragraph(text))
            return
        }
        var pos = 0
        val len = text.length
        while (pos < len) {
            val idxSq = text.indexOf("'''", pos)
            val idxDq = text.indexOf("\"\"\"", pos)
            val idxBt = text.indexOf("```", pos)
            val nextIdx = listOf(idxSq, idxDq, idxBt).filter { it >= 0 }.minOrNull()
            if (nextIdx == null) {
                val tail = text.substring(pos).trim()
                if (tail.isNotEmpty()) out.add(MarkdownBlock.Paragraph(tail))
                break
            }
            val delim = text.substring(nextIdx, nextIdx + 3)
            val closeIdx = text.indexOf(delim, nextIdx + 3)
            if (closeIdx < 0) {
                val rest = text.substring(pos).trim()
                if (rest.isNotEmpty()) out.add(MarkdownBlock.Paragraph(rest))
                break
            }
            val before = text.substring(pos, nextIdx).trim()
            if (before.isNotEmpty()) out.add(MarkdownBlock.Paragraph(before))
            val inner = text.substring(nextIdx + 3, closeIdx).trim()
            if (inner.isNotEmpty()) {
                val (lang, code) = splitOptionalInlineLang(inner)
                out.add(MarkdownBlock.CodeBlock(language = lang, code = code, isClosed = true))
            }
            pos = closeIdx + 3
        }
    }

    private fun splitOptionalInlineLang(inner: String): Pair<String?, String> {
        val sp = inner.indexOf(' ')
        val nl = inner.indexOf('\n')
        val sep = when {
            nl > 0 && (sp < 0 || nl < sp) -> nl
            sp > 0 -> sp
            else -> -1
        }
        if (sep in 1..16) {
            val candidate = inner.substring(0, sep).lowercase(Locale.ROOT)
            if (candidate in KNOWN_INLINE_LANGS) {
                val rest = inner.substring(sep + 1).trim()
                if (rest.isNotEmpty()) return candidate to rest
            }
        }
        return null to inner
    }

    private val KNOWN_INLINE_LANGS = hashSetOf(
        "kt", "kotlin", "kts", "java", "js", "javascript", "ts", "typescript",
        "py", "python", "json", "xml", "html", "svg", "sh", "bash", "zsh",
        "shell", "sql", "c", "cpp", "h", "hpp", "md", "markdown", "yml", "yaml", "gradle"
    )

    private fun extractAlert(content: String): Pair<MarkdownAlertType?, String> {
        val firstNl = content.indexOf('\n')
        val firstLine = if (firstNl >= 0) content.substring(0, firstNl).trim() else content.trim()
        val type = when (firstLine.uppercase(Locale.ROOT)) {
            "[!NOTE]" -> MarkdownAlertType.NOTE
            "[!TIP]" -> MarkdownAlertType.TIP
            "[!IMPORTANT]" -> MarkdownAlertType.IMPORTANT
            "[!WARNING]" -> MarkdownAlertType.WARNING
            "[!CAUTION]" -> MarkdownAlertType.CAUTION
            else -> null
        } ?: return null to content
        val rest = if (firstNl >= 0) content.substring(firstNl + 1).trim() else ""
        return type to rest
    }

    private fun splitTableRow(raw: String, start: Int, end: Int): List<String> {
        var s = start
        var e = end
        if (s < e && raw[s] == '|') s++
        if (e > s && raw[e - 1] == '|') e--
        val cells = ArrayList<String>(4)
        val buf = StringBuilder()
        var i = s
        while (i < e) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < e && raw[i + 1] == '|') {
                buf.append('|')
                i += 2
            } else if (ch == '|') {
                cells.add(buf.toString().trim())
                buf.setLength(0)
                i++
            } else {
                buf.append(ch)
                i++
            }
        }
        cells.add(buf.toString().trim())
        return cells
    }

    private fun parseTableSeparator(raw: String, start: Int, end: Int): List<TableAlignment>? {
        if (start >= end) return null
        if (raw.indexOf('-', start).let { it < 0 || it >= end }) return null
        val cells = splitTableRow(raw, start, end)
        if (cells.isEmpty()) return null
        val alignments = ArrayList<TableAlignment>(cells.size)
        for (cell in cells) {
            if (cell.length < 3) return null
            val startsColon = cell.startsWith(':')
            val endsColon = cell.endsWith(':')
            val dashStart = if (startsColon) 1 else 0
            val dashEnd = if (endsColon) cell.length - 1 else cell.length
            if (dashEnd - dashStart < 3) return null
            for (k in dashStart until dashEnd) {
                if (cell[k] != '-') return null
            }
            alignments.add(
                when {
                    startsColon && endsColon -> TableAlignment.CENTER
                    endsColon -> TableAlignment.RIGHT
                    else -> TableAlignment.LEFT
                }
            )
        }
        return alignments
    }

    private fun isAllChar(s: String, start: Int, end: Int, target: Char): Boolean {
        for (i in start until end) {
            if (s[i] != target) return false
        }
        return true
    }

    fun suggestSkillName(content: String): String {
        val firstHeading = parse(content)
            .filterIsInstance<MarkdownBlock.Heading>()
            .firstOrNull()
            ?.text
        val candidate = firstHeading
            ?: content.lineSequence()
                .map { it.trim().trimStart('#', '-', '*', '>', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.', ' ') }
                .firstOrNull { it.length >= 6 }
            ?: "App Workflow"
        return candidate
            .replace(SKILL_STRIP_REGEX, "")
            .trim()
            .take(40)
            .ifBlank { "App Workflow" }
    }

    fun toSkillSlug(name: String): String {
        val slug = name.trim()
            .lowercase(Locale.ROOT)
            .replace(SLUG_REGEX, "-")
            .trim('-')
            .take(36)
        return slug.ifBlank { "custom-skill" }
    }
}
