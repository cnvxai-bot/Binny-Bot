package com.example

import com.example.data.ai.ApprovalCoordinator
import com.example.data.computer.BotFileWorkspace
import com.example.data.network.RemoteComputerBridgeService
import com.example.domain.model.ApprovalCardPayload
import com.example.domain.model.ApprovalCardStatus
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.FileScope
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.RemoteComputerConfig
import com.example.domain.model.RemoteSecurityLevel
import com.example.domain.model.ToolApprovalPolicy
import com.example.ui.viewmodel.OPEN_AI_PRESETS
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenCodeFeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun approvalCoordinator_resolvesAndCancelsThreadWaiters() = runBlocking {
        val coordinator = ApprovalCoordinator()

        assertTrue(coordinator.requiresApproval(ToolApprovalPolicy.ASK_SENSITIVE, "run_command"))
        assertFalse(coordinator.requiresApproval(ToolApprovalPolicy.ASK_SENSITIVE, "read_file"))
        assertTrue(coordinator.requiresApproval(ToolApprovalPolicy.ASK_ALWAYS, "read_file"))
        assertFalse(coordinator.requiresApproval(ToolApprovalPolicy.AUTO_APPROVE, "run_command"))

        val pending = PendingToolApproval(
            id = "appr-1",
            threadId = "bot-alpha",
            botTitle = "Alpha",
            botAccentHex = 0xFF7B61FF,
            toolName = "run_command",
            targetSummary = "Run unit tests",
            commandOrPreview = "./gradlew test"
        )
        val deferred = async { coordinator.awaitApproval(pending) }
        delay(30)
        assertEquals(1, coordinator.pendingApprovals.value.size)

        assertTrue(coordinator.resolve("appr-1", ApprovalResolution.APPROVE_ALWAYS_BOT))
        assertEquals(ApprovalResolution.APPROVE_ALWAYS_BOT, deferred.await())
        assertTrue(coordinator.pendingApprovals.value.isEmpty())

        val pendingCancel = PendingToolApproval(
            id = "appr-2",
            threadId = "bot-beta",
            botTitle = "Beta",
            botAccentHex = 0xFF1CC8A4,
            toolName = "write_file",
            targetSummary = "Write patch",
            commandOrPreview = "Main.kt"
        )
        val cancelledDeferred = async { coordinator.awaitApproval(pendingCancel) }
        delay(30)
        coordinator.cancelThreadApprovals("bot-beta")
        assertEquals(ApprovalResolution.DENY, cancelledDeferred.await())
        assertTrue(coordinator.pendingApprovals.value.isEmpty())
    }

    @Test
    fun approvalCardPayload_roundTripsThroughJson() {
        val original = ApprovalCardPayload(
            approvalId = "appr-42",
            botTitle = "Kotlin Architect",
            toolName = "run_script",
            targetSummary = "Execute test verification",
            commandPreview = "python3 check.py",
            status = ApprovalCardStatus.ALWAYS_APPROVED,
            decidedAt = 1_700_000_000_000L
        )
        val decoded = ApprovalCardPayload.decode(original.encode())
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun remoteHostValidation_enforcesHttpsAndPrivateLanPolicy() {
        val httpsCheck = RemoteComputerConfig.validateHostUrl(
            "https://macbook.tailnet.ts.net:8443/",
            allowInsecureLan = false
        )
        assertTrue(httpsCheck.isValid)
        assertEquals(RemoteSecurityLevel.TLS_HTTPS, httpsCheck.securityLevel)
        assertEquals("https://macbook.tailnet.ts.net:8443", httpsCheck.normalizedUrl)

        val lanBlocked = RemoteComputerConfig.validateHostUrl(
            "http://100.64.10.2:8443",
            allowInsecureLan = false
        )
        assertFalse(lanBlocked.isValid)
        assertEquals(RemoteSecurityLevel.UNTRUSTED_CLEARTEXT, lanBlocked.securityLevel)

        val lanAllowed = RemoteComputerConfig.validateHostUrl(
            "http://100.64.10.2:8443",
            allowInsecureLan = true
        )
        assertTrue(lanAllowed.isValid)
        assertEquals(RemoteSecurityLevel.TRUSTED_TUNNEL_OR_LAN, lanAllowed.securityLevel)

        val publicCleartext = RemoteComputerConfig.validateHostUrl(
            "http://8.8.8.8:8443",
            allowInsecureLan = true
        )
        assertFalse(publicCleartext.isValid)
        assertEquals(RemoteSecurityLevel.UNTRUSTED_CLEARTEXT, publicCleartext.securityLevel)
    }

    @Test
    fun remoteComputerBridge_executesHealthPointerKeyAndShellWithBearerToken() = runBlocking {
        var lastAuthHeader: String? = null
        var lastPointerBody = ""
        var lastKeyBody = ""
        var lastShellBody = ""

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/health") { ex ->
            lastAuthHeader = ex.requestHeaders.getFirst("Authorization")
            val body = """{"hostname":"dev-macbook","os":"macOS","agents":"OpenCode + Claude","width":1920,"height":1080}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/input/pointer") { ex ->
            lastPointerBody = ex.requestBody.bufferedReader().readText()
            val body = """{"ok":true}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/input/key") { ex ->
            lastKeyBody = ex.requestBody.bufferedReader().readText()
            val body = """{"ok":true}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/shell") { ex ->
            lastShellBody = ex.requestBody.bufferedReader().readText()
            val body = """{"output":"all checks green","exitCode":0}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val bridge = RemoteComputerBridgeService()

            val health = bridge.checkHealth(baseUrl, allowInsecureLan = true, bearerToken = "secret-pairing-token")
            assertEquals("dev-macbook", health.hostname)
            assertEquals(1920, health.screenWidth)
            assertEquals("Bearer secret-pairing-token", lastAuthHeader)

            bridge.sendPointerEvent(
                hostUrl = baseUrl,
                allowInsecureLan = true,
                bearerToken = "secret-pairing-token",
                action = "click",
                normalizedX = 0.5f,
                normalizedY = 0.25f
            )
            assertTrue(lastPointerBody.contains("\"action\":\"click\""))

            bridge.sendKeyOrText(
                hostUrl = baseUrl,
                allowInsecureLan = true,
                bearerToken = "secret-pairing-token",
                key = "Return",
                text = "ls"
            )
            assertTrue(lastKeyBody.contains("\"key\":\"Return\""))

            val shellResult = bridge.runRemoteShell(
                hostUrl = baseUrl,
                allowInsecureLan = true,
                bearerToken = "secret-pairing-token",
                command = "opencode status"
            )
            assertEquals("all checks green", shellResult.output)
            assertEquals(0, shellResult.exitCode)
            assertTrue(lastShellBody.contains("opencode status"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun botFileWorkspace_isolatesCustomBotFoldersAndBlocksTraversal() {
        val workspace = BotFileWorkspace(tempFolder.root)
        workspace.setCustomWorkspaceFolder("bot-a", "frontend-app")
        workspace.setCustomWorkspaceFolder("bot-b", "backend-api")

        assertEquals("frontend-app", workspace.workspaceFolderSlug("bot-a"))
        assertEquals("backend-api", workspace.workspaceFolderSlug("bot-b"))

        val fileA = workspace.resolveConfined("bot-a", "src/Main.kt", FileScope.BOT)
        val fileB = workspace.resolveConfined("bot-b", "src/Main.kt", FileScope.BOT)
        assertTrue(fileA.path.contains("frontend-app"))
        assertTrue(fileB.path.contains("backend-api"))
        assertFalse(fileA.path == fileB.path)

        var blocked = false
        try {
            workspace.resolveConfined("bot-a", "../../etc/passwd", FileScope.BOT)
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue("Expected path traversal to throw SecurityException", blocked)
    }

    @Test
    fun openAiPresets_includeCommonCodingAgents() {
        val labels = OPEN_AI_PRESETS.map { it.label }.toSet()
        assertTrue("OpenCode" in labels)
        assertTrue("Claude Code" in labels)
        assertTrue("Grok Build" in labels)
        assertTrue("Codex CLI" in labels)
        assertTrue("Aider" in labels)
    }
}
