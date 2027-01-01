package com.example.domain.model

enum class BotAvatarStyle {
    PLUSH,
    FLAT
}

enum class BotAvatarShape {
    CIRCLE,
    ROUNDED_SQUARE,
    CLOUD,
    DROPLET,
    BLOB,
    BELL,
    BEAN,
    CAPSULE,
    TRIANGLE,
    FLOWER,
    GHOST,
    STAR,
    HEXAGON,
    GROUP_CLUSTER
}

val SELECTABLE_BOT_SHAPES: List<BotAvatarShape> = listOf(
    // Row 1 (5)
    BotAvatarShape.CIRCLE,
    BotAvatarShape.BEAN,
    BotAvatarShape.ROUNDED_SQUARE,
    BotAvatarShape.CAPSULE,
    BotAvatarShape.TRIANGLE,
    // Row 2 (5)
    BotAvatarShape.CLOUD,
    BotAvatarShape.GHOST,
    BotAvatarShape.FLOWER,
    BotAvatarShape.BELL,
    BotAvatarShape.DROPLET,
    // Row 3 (3 centered)
    BotAvatarShape.BLOB,
    BotAvatarShape.STAR,
    BotAvatarShape.HEXAGON
)

val BOT_COLOR_PALETTE: List<Long> = listOf(
    // Row 1 (6)
    0xFFFFFFFF, // White
    0xFFA87654, // Warm Brown
    0xFF9E5A38, // Rust Brown
    0xFFFF3E30, // Coral Red
    0xFFFF881A, // Orange
    0xFFFFC800, // Yellow
    // Row 2 (6)
    0xFF1CC8A4, // Turquoise Teal
    0xFF00B4D8, // Cyan
    0xFF2B6CFF, // Blue
    0xFF7C4DFF, // Violet
    0xFFFF3B8E, // Hot Pink
    0xFF9898A2  // Slate Gray
)

enum class GeminiModelTier(
    val modelId: String,
    val displayName: String,
    val description: String
) {
    HYDROGEN_BALANCED(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        description = "Balanced reasoning (Low Thinking) with Flash-Lite failover"
    ),
    FLASH_LITE_FAST(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Ultra-low latency interactive streaming"
    )
}

enum class EndpointType(
    val displayName: String,
    val description: String
) {
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible",
        description = "Chat Completions & /models API (OpenAI, OpenRouter, Groq, Ollama, LM Studio, vLLM)"
    ),
    BRIDGE(
        displayName = "API Bridge",
        description = "Custom HTTP endpoint health & reachability check"
    )
}

enum class MessageSenderType {
    USER,
    BOT,
    STATUS_CARD,
    ANALYSIS_CARD,
    TOOL_CARD,
    APPROVAL_CARD
}

object WorkspaceSections {
    const val GENERAL_CHAT = "General Chat"
    const val CODING = "Coding"
    const val APP_BUILDING = "App Building"
    const val UNASSIGNED = "Unassigned"

    val BUILT_IN = listOf(
        GENERAL_CHAT,
        CODING,
        APP_BUILDING
    )
}

data class SectionWorkflow(
    val sectionName: String,
    val description: String = "",
    val workflowInstruction: String = "",
    val defaultEndpointId: String? = null,
    val pipelineBotIds: List<String> = emptyList(),
    val handoffPromptTemplate: String = ""
)

enum class EngineSource(val badgeLabel: String) {
    BOT_OVERRIDE("Bot Profile"),
    SECTION_DEFAULT("Section Route"),
    GLOBAL_DEFAULT("Global")
}

data class ResolvedBotEngine(
    val source: EngineSource,
    val geminiTier: GeminiModelTier,
    val openAiEndpoint: EndpointConfig?
) {
    val isCustomOpenAi: Boolean get() = openAiEndpoint != null
    val displayLabel: String
        get() = if (openAiEndpoint != null) {
            "${openAiEndpoint.name} · ${openAiEndpoint.modelName}"
        } else {
            geminiTier.displayName
        }
    val displayUrl: String
        get() = if (openAiEndpoint != null) {
            val trimmed = openAiEndpoint.baseUrl.trim().trimEnd('/')
            if (trimmed.endsWith("/chat/completions", ignoreCase = true)) trimmed else "$trimmed/chat/completions"
        } else {
            "gemini://${geminiTier.modelId}"
        }
}

const val GEMINI_OVERRIDE_PREFIX = "__gemini__:"

data class BotThread(
    val id: String,
    val title: String,
    val roleLabel: String,
    val avatarShape: BotAvatarShape,
    val accentHex: Long,
    val isFeatured: Boolean,
    val isGroup: Boolean,
    val systemInstruction: String,
    val timestampLabel: String,
    val lastPreview: String,
    val sortOrder: Int,
    val avatarStyle: BotAvatarStyle = BotAvatarStyle.PLUSH,
    val assignedSection: String? = null,
    val assignedEndpointId: String? = null,
    val agentKind: CodingAgentKind = CodingAgentKind.GEMINI_NATIVE,
    val workspaceFolder: String = "",
    val approvalPolicy: ToolApprovalPolicy = ToolApprovalPolicy.ASK_SENSITIVE,
    val groupMemberIds: List<String> = emptyList(),
    val customAvatarPath: String? = null
) {
    val effectiveWorkspaceSlug: String
        get() = workspaceFolder.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .ifBlank { id }
}

fun resolveBotEngine(
    thread: BotThread,
    endpoints: List<EndpointConfig>,
    sectionWorkflows: Map<String, SectionWorkflow>,
    customSections: Set<String>,
    globalActiveOpenAiId: String?,
    globalGeminiTier: GeminiModelTier
): ResolvedBotEngine {
    val openAiById = endpoints
        .filter { it.type == EndpointType.OPENAI_COMPATIBLE }
        .associateBy { it.id }

    // 1. Explicit per-bot override
    val botOverride = thread.assignedEndpointId?.trim()?.takeIf { it.isNotEmpty() }
    if (botOverride != null) {
        if (botOverride.startsWith(GEMINI_OVERRIDE_PREFIX)) {
            val tierName = botOverride.removePrefix(GEMINI_OVERRIDE_PREFIX)
            val tier = runCatching { GeminiModelTier.valueOf(tierName) }.getOrNull()
            if (tier != null) {
                return ResolvedBotEngine(
                    source = EngineSource.BOT_OVERRIDE,
                    geminiTier = tier,
                    openAiEndpoint = null
                )
            }
        } else {
            openAiById[botOverride]?.let { ep ->
                return ResolvedBotEngine(
                    source = EngineSource.BOT_OVERRIDE,
                    geminiTier = globalGeminiTier,
                    openAiEndpoint = ep
                )
            }
        }
    }

    // 2. Section workflow default route
    val sectionName = resolveBotSection(thread, customSections)
    val sectionEndpointId = sectionWorkflows[sectionName]?.defaultEndpointId?.trim()?.takeIf { it.isNotEmpty() }
    if (sectionEndpointId != null) {
        if (sectionEndpointId.startsWith(GEMINI_OVERRIDE_PREFIX)) {
            val tierName = sectionEndpointId.removePrefix(GEMINI_OVERRIDE_PREFIX)
            val tier = runCatching { GeminiModelTier.valueOf(tierName) }.getOrNull()
            if (tier != null) {
                return ResolvedBotEngine(
                    source = EngineSource.SECTION_DEFAULT,
                    geminiTier = tier,
                    openAiEndpoint = null
                )
            }
        } else {
            openAiById[sectionEndpointId]?.let { ep ->
                return ResolvedBotEngine(
                    source = EngineSource.SECTION_DEFAULT,
                    geminiTier = globalGeminiTier,
                    openAiEndpoint = ep
                )
            }
        }
    }

    // 3. Global workspace engine fallback
    val globalOpenAi = globalActiveOpenAiId?.let { openAiById[it] }
    return ResolvedBotEngine(
        source = EngineSource.GLOBAL_DEFAULT,
        geminiTier = globalGeminiTier,
        openAiEndpoint = globalOpenAi
    )
}

fun resolveBotSection(
    thread: BotThread,
    validCustomSections: Set<String> = emptySet()
): String {
    val explicit = thread.assignedSection?.trim()?.takeIf { it.isNotEmpty() }
    if (explicit != null) {
        val isKnown = explicit == WorkspaceSections.UNASSIGNED ||
            explicit in WorkspaceSections.BUILT_IN ||
            explicit in validCustomSections
        if (isKnown) return explicit
    }

    val haystack = "${thread.id} ${thread.title} ${thread.roleLabel}".lowercase()
    return when {
        thread.id in setOf("assistant", "grok-bot") ||
            haystack.contains("general") ||
            haystack.contains("assistant") ||
            haystack.contains("chat") ||
            haystack.contains("research") ||
            haystack.contains("writer") ||
            haystack.contains("idea") -> WorkspaceSections.GENERAL_CHAT

        thread.id in setOf("code-architect", "pr-reviewer", "testbot") ||
            haystack.contains("code") ||
            haystack.contains("coding") ||
            haystack.contains("kotlin") ||
            haystack.contains("python") ||
            haystack.contains("rust") ||
            haystack.contains("sql") ||
            haystack.contains("review") ||
            haystack.contains("test") ||
            haystack.contains("debug") ||
            haystack.contains("refactor") ||
            haystack.contains("git") -> WorkspaceSections.CODING

        thread.id in setOf("app-studio", "chief", "prompt-builder", "code-to-prompt") ||
            haystack.contains("app") ||
            haystack.contains("build") ||
            haystack.contains("compose") ||
            haystack.contains("ui") ||
            haystack.contains("spec") ||
            haystack.contains("prompt") ||
            haystack.contains("architect") ||
            haystack.contains("studio") ||
            haystack.contains("crew") ||
            haystack.contains("product") -> WorkspaceSections.APP_BUILDING

        else -> WorkspaceSections.UNASSIGNED
    }
}

data class ChatMessage(
    val id: Long = 0L,
    val threadId: String,
    val senderType: MessageSenderType,
    val senderName: String,
    val accentHex: Long,
    val content: String,
    val isMonospace: Boolean = false,
    val hasImageAttachment: Boolean = false,
    val actionLabel: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class EndpointConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val timeoutMs: Int,
    val headerKey: String,
    val isEnabled: Boolean,
    val type: EndpointType = EndpointType.BRIDGE,
    val modelName: String = "",
    val hasApiKey: Boolean = false,
    val lastProbeSuccess: Boolean? = null,
    val lastProbeStatus: String? = null,
    val lastLatencyMs: Long? = null,
    val lastCheckedAt: Long? = null
)

data class StructuredTriageResult(
    val riskLevel: String,
    val summary: String,
    val indicators: List<String>,
    val recommendedBot: String,
    val nextSteps: List<String>
)
enum class UnifiedSearchCategory(val label: String) {
    ALL("All"),
    CHATS("Chats"),
    FILES("Files"),
    LOGS("Tool Logs"),
    BOTS("Bots")
}

data class SearchMessageHit(
    val messageId: Long,
    val threadId: String,
    val botTitle: String,
    val botAccentHex: Long,
    val senderName: String,
    val snippet: String,
    val createdAt: Long
)

data class SearchFileHit(
    val threadId: String,
    val botTitle: String,
    val scope: FileScope,
    val relativePath: String,
    val sizeBytes: Long,
    val matchedInContent: Boolean,
    val snippet: String
)

data class SearchToolLogHit(
    val logId: Long,
    val threadId: String,
    val botTitle: String,
    val toolName: String,
    val summary: String,
    val outputPreview: String,
    val isSuccess: Boolean,
    val durationMs: Long,
    val createdAt: Long
)

data class UnifiedSearchResults(
    val query: String = "",
    val botHits: List<BotThread> = emptyList(),
    val messageHits: List<SearchMessageHit> = emptyList(),
    val fileHits: List<SearchFileHit> = emptyList(),
    val logHits: List<SearchToolLogHit> = emptyList()
) {
    val totalCount: Int
        get() = botHits.size + messageHits.size + fileHits.size + logHits.size
}
