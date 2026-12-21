package com.example.domain.model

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
    BotAvatarShape.CLOUD,
    // Row 2 (5)
    BotAvatarShape.GHOST,
    BotAvatarShape.FLOWER,
    BotAvatarShape.BELL,
    BotAvatarShape.DROPLET,
    BotAvatarShape.TRIANGLE,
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
    0xFFFF3B30, // Red
    0xFFFF881A, // Orange
    0xFFFFC800, // Yellow
    // Row 2 (6)
    0xFF00A86B, // Emerald Green
    0xFF00B4D8, // Teal Cyan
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
        displayName = "Analysis Bridge",
        description = "Custom HTTP endpoint health & reachability check"
    )
}

enum class MessageSenderType {
    USER,
    BOT,
    STATUS_CARD,
    ANALYSIS_CARD,
    TOOL_CARD
}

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
    val sortOrder: Int
)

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
