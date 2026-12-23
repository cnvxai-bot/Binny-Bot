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
        bot("b1", "PatchLab", "Binary Patcher"),
        bot("b2", "Dex Hunter", "Smali & DEX"),
        bot("b3", "NetProbe", "Traffic Analyst")
    )

    @Test
    fun findActiveMentionQuery_detectsTrailingAtTokenOnly() {
        assertEquals("", ChatCollaborationHelper.findActiveMentionQuery("@"))
        assertEquals("dex", ChatCollaborationHelper.findActiveMentionQuery("Check @dex"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("Check @dex done"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("email@domain.com"))
        assertNull(ChatCollaborationHelper.findActiveMentionQuery("no mention here"))
    }

    @Test
    fun replaceActiveMentionToken_insertsUnderscoreHandle() {
        assertEquals(
            "@Dex_Hunter ",
            ChatCollaborationHelper.replaceActiveMentionToken("@dex", "Dex Hunter")
        )
        assertEquals(
            "Please ask @PatchLab ",
            ChatCollaborationHelper.replaceActiveMentionToken("Please ask @pat", "PatchLab")
        )
    }

    @Test
    fun parseLeadingMention_routesByHandleOrSpacedTitle_andSkipsSelf() {
        val exactSpaced = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@Dex Hunter trace onCreate",
            threads = team,
            currentThreadId = "b1"
        )
        assertNotNull(exactSpaced)
        assertEquals("b2", exactSpaced?.targetBot?.id)
        assertEquals("trace onCreate", exactSpaced?.messageBody)

        val handleMatch = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@dex_hunter: check crypto",
            threads = team,
            currentThreadId = "b1"
        )
        assertNotNull(handleMatch)
        assertEquals("b2", handleMatch?.targetBot?.id)
        assertEquals("check crypto", handleMatch?.messageBody)

        val selfMention = ChatCollaborationHelper.parseLeadingMention(
            rawText = "@PatchLab self check",
            threads = team,
            currentThreadId = "b1"
        )
        assertNull(selfMention)
    }

    @Test
    fun slashCommands_matchAndClassifyActions() {
        assertEquals("fr", ChatCollaborationHelper.findActiveSlashQuery("/fr"))
        assertNull(ChatCollaborationHelper.findActiveSlashQuery("/frida done"))
        assertNull(ChatCollaborationHelper.findActiveSlashQuery("not a command"))

        val frida = ChatCollaborationHelper.matchSlashCommands("frida")
        assertTrue(frida.any { it.command == "/frida" })

        val triage = ChatCollaborationHelper.findExactSlashCommand("/triage")
        assertEquals(SlashCommandAction.RUN_TRIAGE, triage?.action)
        val desktop = ChatCollaborationHelper.findExactSlashCommand("/desktop")
        assertEquals(SlashCommandAction.OPEN_DESKTOP, desktop?.action)
    }

    @Test
    fun buildForwardPrompt_includesSourceAndOptionalNote() {
        val prompt = ChatCollaborationHelper.buildForwardPrompt(
            sourceBotName = "Dex Hunter",
            originalContent = "Found AES key setup in Foo.kt",
            note = "Double check IV reuse"
        )
        assertTrue(prompt.contains("Dex Hunter"))
        assertTrue(prompt.contains("Found AES key setup in Foo.kt"))
        assertTrue(prompt.contains("Double check IV reuse"))
    }

    @Test
    fun syntaxHighlighter_detectsLanguagesAndPreservesExactText() {
        assertEquals(CodeLanguage.KOTLIN, SyntaxHighlighter.detectLanguage("app/Main.kt"))
        assertEquals(CodeLanguage.SMALI, SyntaxHighlighter.detectLanguage("classes/Foo.smali"))
        assertEquals(CodeLanguage.JSON, SyntaxHighlighter.detectLanguage("config.json"))
        assertEquals(CodeLanguage.XML, SyntaxHighlighter.detectLanguage("AndroidManifest.xml"))
        assertEquals(CodeLanguage.SHELL, SyntaxHighlighter.detectLanguage("run.sh"))
        assertEquals(CodeLanguage.PYTHON, SyntaxHighlighter.detectLanguage("hook.py"))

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

        val smaliSample = """
            .method public static check(Ljava/lang/String;)Z
                .registers 2
                const/4 v0, 0x1
                return v0
            .end method
        """.trimIndent()
        val smaliHighlighted = SyntaxHighlighter.highlight(smaliSample, CodeLanguage.SMALI, SyntaxPalette.Dark)
        assertEquals(smaliSample, smaliHighlighted.text)
        assertTrue(smaliHighlighted.spanStyles.isNotEmpty())
    }
}
