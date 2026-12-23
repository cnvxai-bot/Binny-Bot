package com.example.domain.model

import java.util.Locale

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String, val isClosed: Boolean = true) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

object MarkdownParser {
    private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
    private val BULLET_REGEX = Regex("""^\s*[-*•]\s+(.+)$""")
    private val NUMBERED_REGEX = Regex("""^\s*(\d+)[.)]\s+(.+)$""")
    private val DIVIDER_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
    private val FENCE_REGEX = Regex("""^\s*```([A-Za-z0-9_+#\-]*)?\s*$""")

    fun parse(raw: String): List<MarkdownBlock> {
        if (raw.isEmpty()) return emptyList()
        val lines = raw.replace("\r\n", "\n").split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraphLines = mutableListOf<String>()
        var inCodeFence = false
        var fenceLang: String? = null
        val codeLines = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphLines.isNotEmpty()) {
                val text = paragraphLines.joinToString("\n").trimEnd()
                if (text.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(text))
                }
                paragraphLines.clear()
            }
        }

        for (line in lines) {
            if (inCodeFence) {
                if (line.trimStart().startsWith("```") && line.trim() == "```") {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = fenceLang,
                            code = codeLines.joinToString("\n"),
                            isClosed = true
                        )
                    )
                    codeLines.clear()
                    fenceLang = null
                    inCodeFence = false
                } else {
                    codeLines.add(line)
                }
                continue
            }

            val fenceMatch = FENCE_REGEX.matchEntire(line)
            if (fenceMatch != null) {
                flushParagraph()
                inCodeFence = true
                fenceLang = fenceMatch.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
                continue
            }

            if (line.isBlank()) {
                flushParagraph()
                continue
            }

            if (DIVIDER_REGEX.matches(line)) {
                flushParagraph()
                blocks.add(MarkdownBlock.Divider)
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(line.trim())
            if (headingMatch != null) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.Heading(
                        level = headingMatch.groupValues[1].length,
                        text = headingMatch.groupValues[2].trim()
                    )
                )
                continue
            }

            if (line.trimStart().startsWith(">")) {
                flushParagraph()
                val quoteText = line.trimStart().removePrefix(">").trimStart()
                blocks.add(MarkdownBlock.BlockQuote(quoteText))
                continue
            }

            val bulletMatch = BULLET_REGEX.matchEntire(line)
            if (bulletMatch != null) {
                flushParagraph()
                blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[1].trim()))
                continue
            }

            val numberedMatch = NUMBERED_REGEX.matchEntire(line)
            if (numberedMatch != null) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numberedMatch.groupValues[1],
                        text = numberedMatch.groupValues[2].trim()
                    )
                )
                continue
            }

            paragraphLines.add(line)
        }

        if (inCodeFence) {
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = fenceLang,
                    code = codeLines.joinToString("\n"),
                    isClosed = false
                )
            )
        } else {
            flushParagraph()
        }

        return blocks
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
            ?: "RE Workflow"
        return candidate
            .replace(Regex("[*_`]+"), "")
            .trim()
            .take(40)
            .ifBlank { "RE Workflow" }
    }

    fun toSkillSlug(name: String): String {
        val slug = name.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
        return slug.ifBlank { "custom-skill" }
    }
}
