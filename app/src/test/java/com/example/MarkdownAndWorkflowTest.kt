package com.example

import com.example.domain.model.BotReplyTransformMode
import com.example.domain.model.MarkdownBlock
import com.example.domain.model.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAndWorkflowTest {

    @Test
    fun parse_handlesHeadingsListsQuotesDividersAndClosedCodeBlock() {
        val md = """
            # Feature Plan
            > Initial design notes
            - First task
            1. Create state model
            ---
            ```kotlin
            val ready = true
            return ready
            ```
            Done reviewing.
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Feature Plan", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.BlockQuote)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.NumberedItem)
        assertEquals(MarkdownBlock.Divider, blocks[4])

        val codeBlock = blocks[5] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.isClosed)
        assertTrue(codeBlock.code.contains("val ready = true"))
        assertTrue(blocks[6] is MarkdownBlock.Paragraph)
    }

    @Test
    fun parse_handlesUnclosedStreamingCodeFence() {
        val streaming = """
            Analyzing method:
            ```kotlin
            fun verify(): Boolean {
                return true
        """.trimIndent()

        val blocks = MarkdownParser.parse(streaming)
        assertEquals(2, blocks.size)
        val codeBlock = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertFalse(codeBlock.isClosed)
        assertTrue(codeBlock.code.contains("fun verify()"))
    }

    @Test
    fun suggestSkillName_andSlug_produceCleanPath() {
        val content = "## Compose State Flow Check\n1. Inspect ViewModel state\n2. Verify UI recomposition"
        val suggested = MarkdownParser.suggestSkillName(content)
        assertEquals("Compose State Flow Check", suggested)
        assertEquals("compose-state-flow-check", MarkdownParser.toSkillSlug(suggested))
    }

    @Test
    fun parse_handlesTaskChecklistItems() {
        val md = "- [x] Set up theme\n- [ ] Write unit tests\n- Regular bullet"
        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)
        assertEquals(MarkdownBlock.TaskItem("Set up theme", isChecked = true), blocks[0])
        assertEquals(MarkdownBlock.TaskItem("Write unit tests", isChecked = false), blocks[1])
        assertEquals(MarkdownBlock.BulletItem("Regular bullet"), blocks[2])
    }

    @Test
    fun botReplyTransformModes_includeEnhancePlanAndRegenerate() {
        val names = BotReplyTransformMode.entries.map { it.name }.toSet()
        assertTrue("ENHANCE" in names)
        assertTrue("PLAN" in names)
        assertTrue("REGENERATE" in names)
        assertTrue("EXPLAIN_REASONING" in names)
    }

    @Test
    fun parse_handlesTripleSingleAndDoubleQuoteCodeBlocksAndInlineFences() {
        val md = """
            '''kotlin
            fun greet(name: String) = "Hi ${'$'}name"
            '''
            Inline example: '''val count = 42''' done.
            ""${'"'}json
            {"ok": true}
            ""${'"'}
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        val firstCode = blocks[0] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", firstCode.language)
        assertTrue(firstCode.isClosed)
        assertTrue(firstCode.code.contains("fun greet"))

        assertEquals(MarkdownBlock.Paragraph("Inline example:"), blocks[1])
        val inlineCode = blocks[2] as MarkdownBlock.CodeBlock
        assertTrue(inlineCode.isClosed)
        assertEquals("val count = 42", inlineCode.code)
        assertEquals(MarkdownBlock.Paragraph("done."), blocks[3])

        val jsonCode = blocks[4] as MarkdownBlock.CodeBlock
        assertEquals("json", jsonCode.language)
        assertTrue(jsonCode.code.contains("\"ok\": true"))
    }

    @Test
    fun parse_handlesGfmTableWithAlignments() {
        val md = """
            | Name | Score | Status |
            | :--- | :---: | ---: |
            | Parser | 100 | Fast |
            | UI | 98 | Tidy |
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(1, blocks.size)
        val table = blocks[0] as MarkdownBlock.Table
        assertEquals(listOf("Name", "Score", "Status"), table.headers)
        assertEquals(
            listOf(
                com.example.domain.model.TableAlignment.LEFT,
                com.example.domain.model.TableAlignment.CENTER,
                com.example.domain.model.TableAlignment.RIGHT
            ),
            table.alignments
        )
        assertEquals(2, table.rows.size)
        assertEquals(listOf("Parser", "100", "Fast"), table.rows[0])
    }

    @Test
    fun parse_handlesGitHubAlertsAndDetailsBlocks() {
        val md = """
            > [!TIP]
            > Keep code blocks concise
            > and foldable.

            <details>
            <summary>More context</summary>
            Hidden details body
            </details>
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(2, blocks.size)
        val alert = blocks[0] as MarkdownBlock.BlockQuote
        assertEquals(com.example.domain.model.MarkdownAlertType.TIP, alert.alertType)
        assertTrue(alert.text.contains("Keep code blocks concise"))
        assertTrue(alert.text.contains("and foldable."))

        val details = blocks[1] as MarkdownBlock.Details
        assertEquals("More context", details.summary)
        assertEquals("Hidden details body", details.body)
        assertTrue(details.isClosed)
    }

    @Test
    fun groupIntoSections_groupsSubordinateBlocksUnderHeadings() {
        val md = """
            # Overview
            Intro paragraph
            ## Steps
            - Step one
            - Step two
            # Summary
            Final note
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        val sections = MarkdownParser.groupIntoSections(blocks)
        assertEquals(2, sections.size)

        val overview = sections[0] as com.example.domain.model.MarkdownSectionNode.Section
        assertEquals("Overview", overview.heading.text)
        assertEquals(4, overview.children.size)

        val summary = sections[1] as com.example.domain.model.MarkdownSectionNode.Section
        assertEquals("Summary", summary.heading.text)
        assertEquals(1, summary.children.size)
    }

    @Test
    fun parse_handlesNestedListIndentation() {
        val md = "- Top\n  - Child\n    - Grandchild"
        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)
        assertEquals(0, (blocks[0] as MarkdownBlock.BulletItem).indent)
        assertEquals(1, (blocks[1] as MarkdownBlock.BulletItem).indent)
        assertEquals(2, (blocks[2] as MarkdownBlock.BulletItem).indent)
    }

    @Test
    fun syntaxHighlighter_autoDetectsCommonLanguages() {
        assertEquals(
            com.example.ui.components.CodeLanguage.KOTLIN,
            com.example.ui.components.SyntaxHighlighter.detectLanguageFromContent("fun main() {\n val x = 1\n println(x)\n}")
        )
        assertEquals(
            com.example.ui.components.CodeLanguage.PYTHON,
            com.example.ui.components.SyntaxHighlighter.detectLanguageFromContent("def greet(name):\n    print(name)")
        )
        assertEquals(
            com.example.ui.components.CodeLanguage.JSON,
            com.example.ui.components.SyntaxHighlighter.detectLanguageFromContent("{\"name\": \"BinnyLab\", \"ok\": true}")
        )
        assertEquals(
            com.example.ui.components.CodeLanguage.SQL,
            com.example.ui.components.SyntaxHighlighter.detectLanguageFromContent("SELECT id, name FROM users WHERE active = 1")
        )
    }
}

