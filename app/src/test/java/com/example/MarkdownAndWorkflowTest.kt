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
}
