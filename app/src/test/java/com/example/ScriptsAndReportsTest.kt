package com.example

import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.SandboxedScriptRunner
import com.example.data.computer.SandboxedShellRunner
import com.example.data.local.PreferencesRepository
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.ChatMessage
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.FileScope
import com.example.domain.model.MessageSenderType
import com.example.domain.model.MessageThinkingHelper
import com.example.domain.model.ReportFormat
import com.example.domain.model.ThreadReportExporter
import com.example.ui.screens.SCRIPT_STARTER_TEMPLATES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScriptsAndReportsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun bashScript_supportsVariablesLoopsConditionalsAndFileOutput() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("ws_bash"))
        val shell = SandboxedShellRunner(workspace)
        val runner = SandboxedScriptRunner(workspace, shell)
        shell.scriptRunner = runner

        val script = """
            # Sample bash script
            TARGET="alpha"
            for item in alpha beta; do
              if [ "${'$'}item" = "${'$'}TARGET" ]; then
                echo "matched:${'$'}item"
              fi
            done
            echo "done" > out.txt
        """.trimIndent()

        val result = runner.runScript("bot1", "bash", script, "scripts/check.sh")
        assertTrue(result.output, result.isSuccess)
        assertTrue(result.output.contains("matched:alpha"))
        assertFalse(result.output.contains("matched:beta"))
        assertEquals("done", workspace.readFileText("bot1", "out.txt", FileScope.BOT).trim())
    }

    @Test
    fun pythonScript_supportsBase64HashlibFileIoAndReportsUnsupported() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("ws_py"))
        val shell = SandboxedShellRunner(workspace)
        val runner = SandboxedScriptRunner(workspace, shell)
        shell.scriptRunner = runner

        val script = """
            import base64
            import hashlib
            encoded = base64.b64encode("hello")
            digest = hashlib.sha256("hello").hexdigest()
            print(encoded)
            print(digest)
            open("saved.txt", "w").write(encoded)
            print(open("saved.txt", "r").read())
        """.trimIndent()

        val result = runner.runScript("bot2", "python", script, "scripts/decode.py")
        assertTrue(result.output, result.isSuccess)
        assertTrue(result.output.contains("aGVsbG8="))
        assertTrue(result.output.contains("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"))

        val shellRun = shell.execute("bot2", "python3 -c \"print(len('binnylab'))\"")
        assertTrue(shellRun.output, shellRun.isSuccess)
        assertTrue(shellRun.output.contains("8"))

        val bad = runner.runScript("bot2", "python", "import subprocess\nsubprocess.Popen(['ls'])")
        assertFalse(bad.isSuccess)
    }

    @Test
    fun reportExporter_formatsMarkdownAndJson() {
        val thread = BotThread(
            id = "arch-1",
            title = "Code Architect",
            roleLabel = "Kotlin Specialist",
            avatarShape = BotAvatarShape.CIRCLE,
            accentHex = 0xFF3B82F6,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "Design Kotlin apps",
            timestampLabel = "12:00",
            lastPreview = "Ready to build",
            sortOrder = 0
        )
        val messages = listOf(
            ChatMessage(
                id = 1L,
                threadId = thread.id,
                senderType = MessageSenderType.USER,
                senderName = "You",
                accentHex = 0xFF35353D,
                content = "Build login screen"
            ),
            ChatMessage(
                id = 2L,
                threadId = thread.id,
                senderType = MessageSenderType.BOT,
                senderName = thread.title,
                accentHex = thread.accentHex,
                content = "Verified token check.",
                actionLabel = MessageThinkingHelper.encodeThinkingAction("Checked state flow")
            )
        )
        val memories = listOf(
            BotMemory(threadId = thread.id, key = "Token Check", value = "AuthHelper.verify", category = "skill")
        )

        val mdPath = ThreadReportExporter.buildFileName(thread.title, ReportFormat.MARKDOWN, 1_700_000_000_000L)
        assertTrue(mdPath.startsWith("reports/code-architect-"))
        assertTrue(mdPath.endsWith(".md"))

        val md = ThreadReportExporter.formatMarkdown(thread, "Gemini Pro", messages, memories, 1_700_000_000_000L)
        assertTrue(md.contains("# OpenCode Bot Session Report — Code Architect"))
        assertTrue(md.contains("<details><summary>Model Thinking</summary>"))
        assertTrue(md.contains("Token Check"))

        val json = ThreadReportExporter.formatJson(thread, "Gemini Pro", messages, memories, 1_700_000_000_000L)
        assertTrue(json.contains("\"app\": \"OpenCode Bot\""))
        assertTrue(json.contains("\"Verified token check.\""))
    }

    @Test
    fun customSlashTemplates_roundTripAndMatchWithBotSkills() {
        val templates = listOf(
            CustomSlashTemplate(
                id = "t1",
                command = "UI Review",
                title = "UI Audit",
                description = "Check Compose accessibility",
                promptTemplate = "Inspect touch targets and contrast."
            )
        )
        val encoded = PreferencesRepository.encodeCustomTemplates(templates)
        val decoded = PreferencesRepository.decodeCustomTemplates(encoded)
        assertEquals(1, decoded.size)
        assertEquals("/ui-review", decoded.first().command)

        val skills = listOf(
            BotMemory(threadId = "b1", key = "Compose Layout", value = "skills/compose-layout.md", category = "skill")
        )
        val matches = ChatCollaborationHelper.matchSlashCommands(
            query = "",
            customTemplates = decoded,
            botSkills = skills
        )
        assertTrue(matches.any { it.command == "/ui-review" && it.isCustom })
        assertTrue(matches.any { it.command == "/skill:compose-layout" && it.isSkill })
    }

    @Test
    fun scriptConsoleStarterTemplates_allExecuteSuccessfully() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("ws_templates"))
        val shell = SandboxedShellRunner(workspace)
        val runner = SandboxedScriptRunner(workspace, shell)
        shell.scriptRunner = runner

        assertTrue(SCRIPT_STARTER_TEMPLATES.isNotEmpty())
        SCRIPT_STARTER_TEMPLATES.forEach { template ->
            val result = runner.runScript(
                threadId = "console-bot",
                language = template.language.id,
                code = template.code,
                scriptPath = template.filename
            )
            assertTrue("Template ${template.id} failed: ${result.output}", result.isSuccess)
            assertTrue("Template ${template.id} produced blank output", result.output.isNotBlank())
        }
        assertTrue(
            workspace.readFileText("console-bot", "scripts/check_log.txt", FileScope.BOT)
                .contains("check complete")
        )
    }
}
