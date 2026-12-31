package com.example.domain.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.util.Locale

enum class CodingAgentKind(
    val displayName: String,
    val shortBadge: String,
    val protocolHint: String,
    val suggestedBaseUrl: String,
    val suggestedModel: String,
    val summary: String
) {
    GEMINI_NATIVE(
        displayName = "Gemini Built-in",
        shortBadge = "Gemini",
        protocolHint = "Firebase AI Logic",
        suggestedBaseUrl = "gemini://default",
        suggestedModel = "gemini-4-hydrogen",
        summary = "Built-in Gemini engine ready immediately without external keys or tunnels."
    ),
    OPENCODE(
        displayName = "OpenCode",
        shortBadge = "OpenCode",
        protocolHint = "OpenCode CLI / HTTP Server",
        suggestedBaseUrl = "http://127.0.0.1:4096/v1",
        suggestedModel = "anthropic/claude-sonnet-4",
        summary = "Pairs with OpenCode serve / OpenAI-compatible bridge for multi-file coding & tools."
    ),
    CLAUDE_CODE(
        displayName = "Claude Code",
        shortBadge = "Claude Code",
        protocolHint = "Anthropic / Claude Bridge",
        suggestedBaseUrl = "http://127.0.0.1:8787/v1",
        suggestedModel = "claude-sonnet-4-20250514",
        summary = "Designed for Claude Code bridge servers, deep repo refactors, and code reviews."
    ),
    GROK_BUILD(
        displayName = "Grok Build",
        shortBadge = "Grok Build",
        protocolHint = "xAI / Grok API",
        suggestedBaseUrl = "https://api.x.ai/v1",
        suggestedModel = "grok-3-beta",
        summary = "Fast Grok coding & architecture agent over xAI's OpenAI-compatible endpoint."
    ),
    CODEX_CLI(
        displayName = "Codex CLI",
        shortBadge = "Codex",
        protocolHint = "OpenAI / Codex Bridge",
        suggestedBaseUrl = "https://api.openai.com/v1",
        suggestedModel = "gpt-4.1",
        summary = "OpenAI Codex / GPT coding profile tuned for patches, shell commands, and tests."
    ),
    AIDER(
        displayName = "Aider",
        shortBadge = "Aider",
        protocolHint = "Git-Aware Coding Bridge",
        suggestedBaseUrl = "http://127.0.0.1:8080/v1",
        suggestedModel = "deepseek-coder",
        summary = "Lightweight pair-programming profile for diff reviews and incremental edits."
    ),
    LOCAL_LLM(
        displayName = "Local LLM",
        shortBadge = "Local",
        protocolHint = "Ollama / LM Studio / vLLM",
        suggestedBaseUrl = "http://127.0.0.1:11434/v1",
        suggestedModel = "qwen2.5-coder:14b",
        summary = "Self-hosted local or LAN coding models running on your workstation."
    ),
    CUSTOM_AGENT(
        displayName = "Custom Agent",
        shortBadge = "Custom",
        protocolHint = "Any OpenAI / Bridge URL",
        suggestedBaseUrl = "https://openrouter.ai/api/v1",
        suggestedModel = "anthropic/claude-3.5-sonnet",
        summary = "Connect any custom CLI wrapper, gateway, or cloud coding endpoint."
    );

    fun buildAgentRuntimeBanner(workspaceFolder: String): String =
        "Agent Runtime: $displayName ($protocolHint) | Dedicated Workspace: bots/$workspaceFolder"
}

enum class ToolApprovalPolicy(
    val displayLabel: String,
    val description: String
) {
    ASK_SENSITIVE(
        displayLabel = "Ask Before Tools",
        description = "Requires tap approval for shell commands, scripts, file writes, and deletes."
    ),
    ASK_ALWAYS(
        displayLabel = "Ask Always",
        description = "Requires tap approval before every workspace, terminal, or browser tool."
    ),
    AUTO_APPROVE(
        displayLabel = "Auto-Approve",
        description = "Runs sandboxed tools automatically without pausing for confirmation."
    )
}

enum class ApprovalResolution {
    APPROVE_ONCE,
    APPROVE_ALWAYS_BOT,
    DENY
}

enum class ApprovalCardStatus(val badgeText: String) {
    PENDING("Permission Needed"),
    APPROVED("Approved"),
    ALWAYS_APPROVED("Allowed for Bot"),
    DENIED("Denied")
}

data class PendingToolApproval(
    val id: String,
    val threadId: String,
    val botTitle: String,
    val botAccentHex: Long,
    val toolName: String,
    val targetSummary: String,
    val commandOrPreview: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ApprovalCardPayload(
    val approvalId: String,
    val botTitle: String,
    val toolName: String,
    val targetSummary: String,
    val commandPreview: String,
    val status: ApprovalCardStatus,
    val decidedAt: Long? = null
) {
    fun encode(): String = JSONObject().apply {
        put("approvalId", approvalId)
        put("botTitle", botTitle)
        put("toolName", toolName)
        put("targetSummary", targetSummary)
        put("commandPreview", commandPreview)
        put("status", status.name)
        if (decidedAt != null) put("decidedAt", decidedAt)
    }.toString()

    companion object {
        fun decode(raw: String): ApprovalCardPayload? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val approvalId = obj.optString("approvalId").trim()
                if (approvalId.isEmpty()) return@runCatching null
                val statusName = obj.optString("status", ApprovalCardStatus.PENDING.name)
                val status = runCatching { ApprovalCardStatus.valueOf(statusName) }
                    .getOrDefault(ApprovalCardStatus.PENDING)
                val decided = if (obj.has("decidedAt")) obj.optLong("decidedAt") else null
                ApprovalCardPayload(
                    approvalId = approvalId,
                    botTitle = obj.optString("botTitle", "Bot"),
                    toolName = obj.optString("toolName", "tool"),
                    targetSummary = obj.optString("targetSummary", ""),
                    commandPreview = obj.optString("commandPreview", ""),
                    status = status,
                    decidedAt = decided
                )
            }.getOrNull()
        }
    }
}

enum class RemoteSecurityLevel(val label: String) {
    TLS_HTTPS("Encrypted HTTPS"),
    TRUSTED_TUNNEL_OR_LAN("Private Tunnel / LAN"),
    UNTRUSTED_CLEARTEXT("Cleartext HTTP Blocked")
}

data class RemoteHostValidation(
    val isValid: Boolean,
    val normalizedUrl: String,
    val securityLevel: RemoteSecurityLevel,
    val message: String
)

data class RemoteComputerConfig(
    val hostUrl: String = "",
    val label: String = "My Workstation",
    val allowInsecureLan: Boolean = false,
    val hasToken: Boolean = false,
    val pollIntervalMs: Int = 1200
) {
    companion object {
        const val REMOTE_TOKEN_CREDENTIAL_ID = "__opencode_remote_host_token__"

        fun validateHostUrl(rawUrl: String, allowInsecureLan: Boolean): RemoteHostValidation {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return RemoteHostValidation(
                    isValid = false,
                    normalizedUrl = "",
                    securityLevel = RemoteSecurityLevel.UNTRUSTED_CLEARTEXT,
                    message = "Enter your Tailscale, Cloudflare Tunnel, or LAN bridge URL."
                )
            }
            val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
            val parsed = candidate.toHttpUrlOrNull()
                ?: return RemoteHostValidation(
                    isValid = false,
                    normalizedUrl = trimmed,
                    securityLevel = RemoteSecurityLevel.UNTRUSTED_CLEARTEXT,
                    message = "Invalid URL format (example: https://macbook.tailnet.ts.net:8443)."
                )
            val scheme = parsed.scheme.lowercase(Locale.ROOT)
            val host = parsed.host.lowercase(Locale.ROOT)
            if (scheme == "https") {
                return RemoteHostValidation(
                    isValid = true,
                    normalizedUrl = parsed.toString().trimEnd('/'),
                    securityLevel = RemoteSecurityLevel.TLS_HTTPS,
                    message = "TLS-encrypted remote connection."
                )
            }
            if (scheme != "http") {
                return RemoteHostValidation(
                    isValid = false,
                    normalizedUrl = trimmed,
                    securityLevel = RemoteSecurityLevel.UNTRUSTED_CLEARTEXT,
                    message = "Only https:// (or private http:// tunnels) are supported."
                )
            }

            val isLocalOrTunnel = isLoopbackOrTailscaleOrPrivateHost(host)
            return if (isLocalOrTunnel && (allowInsecureLan || host in setOf("127.0.0.1", "localhost", "10.0.2.2", "::1"))) {
                RemoteHostValidation(
                    isValid = true,
                    normalizedUrl = parsed.toString().trimEnd('/'),
                    securityLevel = RemoteSecurityLevel.TRUSTED_TUNNEL_OR_LAN,
                    message = "Private tunnel / LAN bridge mode."
                )
            } else if (isLocalOrTunnel) {
                RemoteHostValidation(
                    isValid = false,
                    normalizedUrl = parsed.toString().trimEnd('/'),
                    securityLevel = RemoteSecurityLevel.UNTRUSTED_CLEARTEXT,
                    message = "Enable 'Allow Private LAN HTTP' or switch to https:// for Tailscale/LAN."
                )
            } else {
                RemoteHostValidation(
                    isValid = false,
                    normalizedUrl = parsed.toString().trimEnd('/'),
                    securityLevel = RemoteSecurityLevel.UNTRUSTED_CLEARTEXT,
                    message = "Public remote hosts require https:// to protect your pairing token and screen stream."
                )
            }
        }

        internal fun isLoopbackOrTailscaleOrPrivateHost(host: String): Boolean {
            if (host in setOf("127.0.0.1", "localhost", "10.0.2.2", "::1") || host.endsWith(".local") || host.endsWith(".ts.net")) {
                return true
            }
            val parsed = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
            if (parsed.isLoopbackAddress || parsed.isSiteLocalAddress || parsed.isLinkLocalAddress) {
                return true
            }
            if (parsed is Inet4Address) {
                val b = parsed.address
                val b0 = b[0].toInt() and 0xFF
                val b1 = b[1].toInt() and 0xFF
                // Tailscale CGNAT 100.64.0.0/10
                if (b0 == 100 && b1 in 64..127) return true
            }
            return false
        }
    }
}
