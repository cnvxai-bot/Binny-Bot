package com.example

import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotThread
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.SlashCommandAction
import com.example.ui.components.CodeLanguage
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.components.SyntaxPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollaborationAndSyntaxTest {

    private fun bot(id: String, title: String, role: String = "Specialist") = BotThread(
        id = id,
        title = title,
        roleLabel = role,
        avatarShape = BotAvatarShape.CIRCLE,
        accentHex = 0xFF64B5F6L,
        isFeatured = false,
        isGroup = false,
        systemInstruction = "Help analyze.",
        timestampLabel = "Now",
        lastPreview = "",
        sortOrder = 0
    )

    private val team = listOf(
        bot("b1", "CodeLab", "Kotlin Engineer"),
        bot("b2", "UI Builder", "Compose Designer"),
        bot("b3", "NetProbe", "API Specialist")
    )

    @Test
    fun findActiveMentionQuery_detectsTrailingAtTokenOnly() {
        assertEquals("", ChatCollaborationHelper.findActiveMentionQuery("@"))
        assertEquals("ui", ChatCollaborationHelper.findActiveMentionQuery("Check @ui"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("Check @ui done"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("email@domain.com"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("no mention here"))
    }

    @Test
    fun replaceActiveMentionToken_insertsUnderscoreHandle() {
        assertEquals(
            "@UI_Builder ",
            ChatCollaborationHelper.replaceActiveMentionToken("@ui", "UI Builder")
        )
        assertEquals(
            "Please ask @CodeLab ",
            ChatCollaborationHelper.replaceActiveMentionToken("Please ask @cod", "CodeLab")
        )
    }

    @Test
    fun parseLeadingMention_routesByHandleOrSpacedTitle_andSkipsSelf() {
        val exactSpaced = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@UI Builder design task card",
            threads = team,
            currentThreadId = "b1"
        )
        assertNotNull(exactSpaced)
        assertEquals("b2", exactSpaced?.targetBot?.id)
        assertEquals("design task card", exactSpaced?.messageBody)

        val handleMatch = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@ui_builder: check spacing",
            threads = team,
            currentThreadId = "b1"
        )
        assertNotNull(handleMatch)
        assertEquals("b2", handleMatch?.targetBot?.id)
        assertEquals("check spacing", handleMatch?.messageBody)

        val selfMention = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@CodeLab self check",
            threads = team,
            currentThreadId = "b1"
        )
        assertNull(selfMention)
    }

    @Test
    fun slashCommands_matchAndClassifyActions() {
        assertEquals("re", ChatCollaborationHelper.findActiveSlashQuery("/re"))
        assertNull(ChatCollaborationHelper.findActiveSlashQuery("/review done"))
        assertNull(ChatCollaborationHelper.findActiveSlashQuery("not a command"))

        val build = ChatCollaborationHelper.matchSlashCommands("build")
        assertTrue(build.any { it.command == "/build" })

        val review = ChatCollaborationHelper.findExactSlashCommand("/review")
        assertEquals(SlashCommandAction.RUN_TRIAGE, review?.action)
        val desktop = ChatCollaborationHelper.findExactSlashCommand("/desktop")
        assertEquals(SlashCommandAction.OPEN_DESKTOP, desktop?.action)
    }

    @Test
    fun buildForwardPrompt_includesSourceAndOptionalNote() {
        val prompt = ChatCollaborationHelper.buildForwardPrompt(
            sourceBotName = "UI Builder",
            originalContent = "Refactored TaskCard composable in Main.kt",
            note = "Double check accessibility touch target"
        )
        assertTrue(prompt.contains("UI Builder"))
        assertTrue(prompt.contains("Refactored TaskCard composable in Main.kt"))
        assertTrue(prompt.contains("Double check accessibility touch target"))
    }

    @Test
    fun syntaxHighlighter_detectsLanguagesAndPreservesExactText() {
        assertEquals(CodeLanguage.KOTLIN, SyntaxHighlighter.detectLanguage("app/Main.kt"))
        assertEquals(CodeLanguage.JAVA, SyntaxHighlighter.detectLanguage("src/App.java"))
        assertEquals(CodeLanguage.JSON, SyntaxHighlighter.detectLanguage("config.json"))
        assertEquals(CodeLanguage.XML, SyntaxHighlighter.detectLanguage("AndroidManifest.xml"))
        assertEquals(CodeLanguage.SHELL, SyntaxHighlighter.detectLanguage("run.sh"))
        assertEquals(CodeLanguage.PYTHON, SyntaxHighlighter.detectLanguage("app.py"))

        val kotlinSample = """
            // Sample check
            fun verify(key: String): Boolean {
                val hex = 0xFF
                return key == "ok" && hex > 0
            }
        """.trimIndent()
        val highlighted = SyntaxHighlighter.highlight(kotlinSample, CodeLanguage.KOTLIN, SyntaxPalette.Dark)
        assertEquals(kotlinSample, highlighted.text)
        assertTrue(highlighted.spanStyles.isNotEmpty())

        val pythonSample = """
            # Build helper
            def greet(name):
                return f"Hello, {name}"
        """.trimIndent()
        val pythonHighlighted = SyntaxHighlighter.highlight(pythonSample, CodeLanguage.PYTHON, SyntaxPalette.Dark)
        assertEquals(pythonSample, pythonHighlighted.text)
        assertTrue(pythonHighlighted.spanStyles.isNotEmpty())
    }

    @Test
    fun syntaxHighlighter_avoidsKeywordSpansInsideCommentsAndStrings() {
        val snippet = """// fun val class inside comment"""
        val highlighted = SyntaxHighlighter.highlight(snippet, CodeLanguage.KOTLIN, SyntaxPalette.Dark)
        assertEquals(1, highlighted.spanStyles.size)
        assertEquals(0, highlighted.spanStyles.first().start)
        assertEquals(snippet.length, highlighted.spanStyles.first().end)
    }
}
