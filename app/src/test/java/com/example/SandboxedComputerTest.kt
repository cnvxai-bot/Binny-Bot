package com.example

import com.example.data.ai.AgentToolProtocol
import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.SafeWebBrowserService
import com.example.data.computer.SandboxedShellRunner
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.FileScope
import com.example.domain.model.ToolExecutionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SandboxedComputerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `file workspace writes reads searches isolates scopes and blocks traversal`() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("ws"))

        workspace.writeFile("bot-a", "notes/recon.txt", "target=libssl.so", FileScope.BOT)
        workspace.writeFile("bot-a", "notes/recon.txt", "\noffset=0x1a20", FileScope.BOT, append = true)
        workspace.writeFile("bot-a", "handoff.txt", "shared-token", FileScope.SHARED)

        assertEquals("target=libssl.so\noffset=0x1a20", workspace.readFileText("bot-a", "notes/recon.txt", FileScope.BOT))
        assertTrue(workspace.listFiles("bot-b", ".", FileScope.BOT).isEmpty())
        assertEquals("shared-token", workspace.readFileText("bot-b", "handoff.txt", FileScope.SHARED))

        val matches = workspace.searchFiles("bot-a", "0x1a20", FileScope.BOT)
        assertEquals(1, matches.size)
        assertTrue(matches.first().contains("notes/recon.txt"))

        var threwTraversal = false
        try {
            workspace.readFileText("bot-a", "../bot-b/secret.txt", FileScope.BOT)
        } catch (_: SecurityException) {
            threwTraversal = true
        }
        assertTrue("Expected traversal to throw SecurityException", threwTraversal)

        var threwAbsoluteTraversal = false
        try {
            workspace.writeFile("bot-a", "/../../etc/passwd", "x", FileScope.BOT)
        } catch (_: SecurityException) {
            threwAbsoluteTraversal = true
        }
        assertTrue("Expected absolute traversal to throw SecurityException", threwAbsoluteTraversal)

        assertTrue(workspace.deletePath("bot-a", "notes/recon.txt", FileScope.BOT))
        assertFalse(workspace.deletePath("bot-a", "notes/recon.txt", FileScope.BOT))
    }

    @Test
    fun `sandboxed shell executes pipes redirects hashing base64 and rejects escapes`() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("shell_ws"))
        val shell = SandboxedShellRunner(workspace)

        val writeRes = shell.execute("bot-1", "echo hello-binnylab > sample.txt")
        assertTrue(writeRes.output, writeRes.isSuccess)

        val pipeRes = shell.execute("bot-1", "cat sample.txt | grep binny")
        assertTrue(pipeRes.isSuccess)
        assertEquals("hello-binnylab", pipeRes.output)

        val b64 = shell.execute("bot-1", "echo secret | base64")
        assertTrue(b64.isSuccess)
        val decoded = shell.execute("bot-1", "echo ${b64.output} | base64 -d")
        assertTrue(decoded.isSuccess)
        assertTrue(decoded.output.contains("secret"))

        val sha = shell.execute("bot-1", "sha256 sample.txt")
        assertTrue(sha.isSuccess)
        assertTrue(sha.output.length >= 64)

        val stringsRes = shell.execute("bot-1", "strings sample.txt")
        assertTrue(stringsRes.isSuccess)
        assertTrue(stringsRes.output.contains("hello-binnylab"))

        val hexRes = shell.execute("bot-1", "hexdump sample.txt")
        assertTrue(hexRes.isSuccess)
        assertTrue(hexRes.output.contains("0000  "))
        assertTrue(hexRes.output.contains("hello-binnylab"))

        val unknown = shell.execute("bot-1", "sudo rm -rf /")
        assertFalse(unknown.isSuccess)

        val escape = shell.execute("bot-1", "cat ../../etc/passwd")
        assertFalse(escape.isSuccess)
    }

    @Test
    fun `safe web browser blocks private and metadata ips and sanitizes html`() {
        assertTrue(SafeWebBrowserService.isBlockedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(SafeWebBrowserService.isBlockedAddress(InetAddress.getByName("10.0.0.1")))
        assertTrue(SafeWebBrowserService.isBlockedAddress(InetAddress.getByName("192.168.1.10")))
        assertTrue(SafeWebBrowserService.isBlockedAddress(InetAddress.getByName("169.254.169.254")))
        assertFalse(SafeWebBrowserService.isBlockedAddress(InetAddress.getByName("93.184.216.34")))

        val html = """
            <html>
              <head>
                <title>Test Docs</title>
                <style>.hidden { display: none; }</style>
                <script>alert('xss')</script>
              </head>
              <body>
                <h1>Hello World</h1>
                <p>Analyze safely.</p>
                <a href="https://example.com/guide">Guide</a>
                <a href="javascript:alert(1)">Bad JS</a>
                <a href="data:text/html,hi">Bad Data</a>
              </body>
            </html>
        """.trimIndent()

        assertEquals("Test Docs", SafeWebBrowserService.extractTitle(html))
        val readable = SafeWebBrowserService.htmlToReadableText(html)
        assertTrue(readable.contains("Hello World"))
        assertTrue(readable.contains("Analyze safely."))
        assertFalse(readable.contains("alert('xss')"))
        assertFalse(readable.contains("display: none"))

        val links = SafeWebBrowserService.extractLinks(html, "https://example.com/")
        assertEquals(1, links.size)
        assertTrue(links.first().first.contains("https://example.com/guide") || links.first().second.contains("https://example.com/guide"))
    }

    @Test
    fun `agent tool protocol parses strips formats and gates spawning for helpers`() {
        val raw = "Let me check files.\n<tool_call>{\"tool\":\"run_command\",\"args\":{\"command\":\"ls -la\"}}</tool_call>"
        val parsed = AgentToolProtocol.extractToolCall(raw)
        assertNotNull(parsed)
        assertEquals("run_command", parsed?.tool)
        assertEquals("ls -la", parsed?.args?.get("command"))
        assertEquals("Let me check files.", AgentToolProtocol.stripToolCallTags(raw))
        assertNull(AgentToolProtocol.extractToolCall("No tool here."))

        val formatted = AgentToolProtocol.formatToolResultForModel(
            ToolExecutionResult(
                tool = "run_helper",
                summary = "Helper completed",
                output = "Found 2 JNI hooks",
                isSuccess = true,
                durationMs = 42L,
                helperBotName = "JNIHelper"
            )
        )
        assertTrue(formatted.contains("""tool="run_helper""""))
        assertTrue(formatted.contains("""helper="JNIHelper""""))
        assertTrue(formatted.contains("Found 2 JNI hooks"))

        val memories = listOf(BotMemory(id = 1L, threadId = "b1", key = "target", value = "libnative.so", category = "finding"))
        val bots = listOf(
            BotThread(
                id = "b2",
                title = "SmaliBot",
                roleLabel = "Smali",
                avatarShape = BotAvatarShape.HEXAGON,
                accentHex = 0xFF0A84FF,
                isFeatured = false,
                isGroup = false,
                systemInstruction = "Help",
                timestampLabel = "Now",
                lastPreview = "",
                sortOrder = 1
            )
        )

        val mainPrompt = AgentToolProtocol.buildAugmentedSystemInstruction(
            baseInstruction = "Base",
            botTitle = "Main",
            memories = memories,
            workspaceListing = "recon.txt",
            existingBots = bots,
            allowSpawningAndHelpers = true
        )
        assertTrue(mainPrompt.contains("target: libnative.so"))
        assertTrue(mainPrompt.contains("recon.txt"))
        assertTrue(mainPrompt.contains("spawn_bot"))
        assertTrue(mainPrompt.contains("run_helper"))

        val helperPrompt = AgentToolProtocol.buildAugmentedSystemInstruction(
            baseInstruction = "Helper",
            botTitle = "Temp",
            memories = emptyList(),
            workspaceListing = "",
            existingBots = bots,
            allowSpawningAndHelpers = false
        )
        assertFalse(helperPrompt.contains("- spawn_bot:"))
        assertFalse(helperPrompt.contains("- run_helper:"))
    }
}
