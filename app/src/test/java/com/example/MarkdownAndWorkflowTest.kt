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
            # Recon Report
            > Initial static scan notes
            - First finding
            1. Check manifest
            ---
            ```smali
            const/4 v0, 0x1
            return v0
            ```
            Done reviewing.
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Recon Report", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.BlockQuote)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.NumberedItem)
        assertEquals(MarkdownBlock.Divider, blocks[4])

        val codeBlock = blocks[5] as MarkdownBlock.CodeBlock
        assertEquals("smali", codeBlock.language)
        assertTrue(codeBlock.isClosed)
        assertTrue(codeBlock.code.contains("const/4 v0, 0x1"))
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
        val content = "## APK SSL Pinning Check\n1. Inspect networkSecurityConfig\n2. Trace TrustManager"
        val suggested = MarkdownParser.suggestSkillName(content)
        assertEquals("APK SSL Pinning Check", suggested)
        assertEquals("apk-ssl-pinning-check", MarkdownParser.toSkillSlug(suggested))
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
