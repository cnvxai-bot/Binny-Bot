package com.example.domain.model

import java.util.LinkedHashMap
import java.util.Locale

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String, val isClosed: Boolean = true) : MarkdownBlock
    data class TaskItem(val text: String, val isChecked: Boolean) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

/**
 * Single-pass, allocation-lean Markdown block parser with zero per-line regexes
 * and a bounded LRU cache so streaming and scrolling stay smooth.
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

    private fun parseInternal(raw: String): List<MarkdownBlock> {
        val len = raw.length
        val blocks = ArrayList<MarkdownBlock>(12)
        val paragraphBuf = StringBuilder()
        val codeBuf = StringBuilder()
        var inCodeFence = false
        var fenceLang: String? = null
        var hasCodeLine = false

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                var end = paragraphBuf.length
                while (end > 0 && paragraphBuf[end - 1].isWhitespace()) end--
                if (end > 0) {
                    blocks.add(MarkdownBlock.Paragraph(paragraphBuf.substring(0, end)))
                }
                paragraphBuf.setLength(0)
            }
        }

        var pos = 0
        while (pos < len) {
            val lineStart = pos
            val nl = raw.indexOf('\n', pos)
            val rawEnd = if (nl >= 0) nl else len
            val lineEnd = if (rawEnd > pos && raw[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd
            var start = pos
            while (start < lineEnd && (raw[start] == ' ' || raw[start] == '\t')) start++
            var trimmedEnd = lineEnd
            while (trimmedEnd > start && (raw[trimmedEnd - 1] == ' ' || raw[trimmedEnd - 1] == '\t')) trimmedEnd--
            val trimmedLen = trimmedEnd - start
            pos = if (nl >= 0) nl + 1 else len

            if (inCodeFence) {
                if (trimmedLen == 3 && raw[start] == '`' && raw[start + 1] == '`' && raw[start + 2] == '`') {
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
                    codeBuf.append(raw, lineStart, lineEnd)
                    hasCodeLine = true
                }
                continue
            }

            // Fence opening: ```lang
            if (trimmedLen >= 3 && raw[start] == '`' && raw[start + 1] == '`' && raw[start + 2] == '`') {
                var langValid = true
                for (k in start + 3 until trimmedEnd) {
                    val c = raw[k]
                    val ok = (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') ||
                        c == '_' || c == '+' || c == '#' || c == '-'
                    if (!ok) {
                        langValid = false
                        break
                    }
                }
                if (langValid) {
                    flushParagraph()
                    inCodeFence = true
                    fenceLang = if (trimmedLen > 3) raw.substring(start + 3, trimmedEnd) else null
                    codeBuf.setLength(0)
                    hasCodeLine = false
                    continue
                }
            }

            // Blank line
            if (trimmedLen == 0) {
                flushParagraph()
                continue
            }

            val first = raw[start]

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

            // Block quote: > text
            if (first == '>') {
                flushParagraph()
                var qStart = start + 1
                while (qStart < trimmedEnd && (raw[qStart] == ' ' || raw[qStart] == '\t')) qStart++
                blocks.add(MarkdownBlock.BlockQuote(raw.substring(qStart, trimmedEnd)))
                continue
            }

            // Bullet or Task item: -, *, •
            if ((first == '-' || first == '*' || first == '•') &&
                start + 1 < trimmedEnd &&
                (raw[start + 1] == ' ' || raw[start + 1] == '\t')
            ) {
                var bStart = start + 2
                while (bStart < trimmedEnd && (raw[bStart] == ' ' || raw[bStart] == '\t')) bStart++
                if (bStart < trimmedEnd) {
                    flushParagraph()
                    // Check for GitHub-style task checkbox: [ ] or [x] / [X]
                    if (first == '-' && trimmedEnd - bStart >= 4 &&
                        raw[bStart] == '[' && raw[bStart + 2] == ']' && raw[bStart + 3] == ' ' &&
                        (raw[bStart + 1] == ' ' || raw[bStart + 1] == 'x' || raw[bStart + 1] == 'X')
                    ) {
                        val checked = raw[bStart + 1] != ' '
                        var tStart = bStart + 4
                        while (tStart < trimmedEnd && raw[tStart] == ' ') tStart++
                        blocks.add(MarkdownBlock.TaskItem(text = raw.substring(tStart, trimmedEnd), isChecked = checked))
                    } else {
                        blocks.add(MarkdownBlock.BulletItem(raw.substring(bStart, trimmedEnd)))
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
                                text = raw.substring(nStart, trimmedEnd)
                            )
                        )
                        continue
                    }
                }
            }

            // Plain paragraph line
            if (paragraphBuf.isNotEmpty()) paragraphBuf.append('\n')
            paragraphBuf.append(raw, lineStart, lineEnd)
        }

        if (inCodeFence) {
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = fenceLang,
                    code = codeBuf.toString(),
                    isClosed = false
                )
            )
        } else {
            flushParagraph()
        }

        return blocks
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
