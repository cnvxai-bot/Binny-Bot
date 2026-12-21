package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotThread
import com.example.domain.model.ChatMessage
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.MessageSenderType

@Entity(tableName = "bot_threads")
data class BotThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val roleLabel: String,
    val avatarShape: String,
    val accentHex: Long,
    val isFeatured: Boolean,
    val isGroup: Boolean,
    val systemInstruction: String,
    val timestampLabel: String,
    val lastPreview: String,
    val sortOrder: Int
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = BotThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("threadId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: String,
    val senderType: String,
    val senderName: String,
    val accentHex: Long,
    val content: String,
    val isMonospace: Boolean,
    val hasImageAttachment: Boolean,
    val actionLabel: String?,
    val createdAt: Long
)

@Entity(tableName = "endpoint_configs")
data class EndpointConfigEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val timeoutMs: Int,
    val headerKey: String,
    val isEnabled: Boolean,
    val type: String = EndpointType.BRIDGE.name,
    val modelName: String = "",
    val hasApiKey: Boolean = false,
    val lastProbeSuccess: Boolean?,
    val lastProbeStatus: String?,
    val lastLatencyMs: Long?,
    val lastCheckedAt: Long?
)

fun BotThreadEntity.toDomain(): BotThread = BotThread(
    id = id,
    title = title,
    roleLabel = roleLabel,
    avatarShape = runCatching { BotAvatarShape.valueOf(avatarShape) }
        .getOrDefault(BotAvatarShape.CIRCLE),
    accentHex = accentHex,
    isFeatured = isFeatured,
    isGroup = isGroup,
    systemInstruction = systemInstruction,
    timestampLabel = timestampLabel,
    lastPreview = lastPreview,
    sortOrder = sortOrder
)

fun BotThread.toEntity(): BotThreadEntity = BotThreadEntity(
    id = id,
    title = title,
    roleLabel = roleLabel,
    avatarShape = avatarShape.name,
    accentHex = accentHex,
    isFeatured = isFeatured,
    isGroup = isGroup,
    systemInstruction = systemInstruction,
    timestampLabel = timestampLabel,
    lastPreview = lastPreview,
    sortOrder = sortOrder
)

fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    threadId = threadId,
    senderType = runCatching { MessageSenderType.valueOf(senderType) }
        .getOrDefault(MessageSenderType.BOT),
    senderName = senderName,
    accentHex = accentHex,
    content = content,
    isMonospace = isMonospace,
    hasImageAttachment = hasImageAttachment,
    actionLabel = actionLabel,
    createdAt = createdAt
)

fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
    id = id,
    threadId = threadId,
    senderType = senderType.name,
    senderName = senderName,
    accentHex = accentHex,
    content = content,
    isMonospace = isMonospace,
    hasImageAttachment = hasImageAttachment,
    actionLabel = actionLabel,
    createdAt = createdAt
)

fun EndpointConfigEntity.toDomain(): EndpointConfig = EndpointConfig(
    id = id,
    name = name,
    baseUrl = baseUrl,
    timeoutMs = timeoutMs,
    headerKey = headerKey,
    isEnabled = isEnabled,
    type = runCatching { EndpointType.valueOf(type) }
        .getOrDefault(EndpointType.BRIDGE),
    modelName = modelName,
    hasApiKey = hasApiKey,
    lastProbeSuccess = lastProbeSuccess,
    lastProbeStatus = lastProbeStatus,
    lastLatencyMs = lastLatencyMs,
    lastCheckedAt = lastCheckedAt
)

fun EndpointConfig.toEntity(): EndpointConfigEntity = EndpointConfigEntity(
    id = id,
    name = name,
    baseUrl = baseUrl,
    timeoutMs = timeoutMs,
    headerKey = headerKey,
    isEnabled = isEnabled,
    type = type.name,
    modelName = modelName,
    hasApiKey = hasApiKey,
    lastProbeSuccess = lastProbeSuccess,
    lastProbeStatus = lastProbeStatus,
    lastLatencyMs = lastLatencyMs,
    lastCheckedAt = lastCheckedAt
)

@Entity(
    tableName = "bot_memories",
    foreignKeys = [
        ForeignKey(
            entity = BotThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["threadId", "key"], unique = true),
        Index("threadId")
    ]
)
data class BotMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: String,
    val key: String,
    val value: String,
    val category: String,
    val updatedAt: Long
)

@Entity(
    tableName = "tool_execution_logs",
    foreignKeys = [
        ForeignKey(
            entity = BotThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("threadId")]
)
data class ToolExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: String,
    val toolName: String,
    val summary: String,
    val outputPreview: String,
    val isSuccess: Boolean,
    val durationMs: Long,
    val helperBotName: String?,
    val spawnedThreadId: String?,
    val createdAt: Long
)

fun BotMemoryEntity.toDomain(): com.example.domain.model.BotMemory =
    com.example.domain.model.BotMemory(
        id = id,
        threadId = threadId,
        key = key,
        value = value,
        category = category,
        updatedAt = updatedAt
    )

fun com.example.domain.model.BotMemory.toEntity(): BotMemoryEntity = BotMemoryEntity(
    id = id,
    threadId = threadId,
    key = key,
    value = value,
    category = category,
    updatedAt = updatedAt
)

fun ToolExecutionLogEntity.toDomain(): com.example.domain.model.ToolExecutionLog =
    com.example.domain.model.ToolExecutionLog(
        id = id,
        threadId = threadId,
        toolName = toolName,
        summary = summary,
        outputPreview = outputPreview,
        isSuccess = isSuccess,
        durationMs = durationMs,
        helperBotName = helperBotName,
        spawnedThreadId = spawnedThreadId,
        createdAt = createdAt
    )

fun com.example.domain.model.ToolExecutionLog.toEntity(): ToolExecutionLogEntity =
    ToolExecutionLogEntity(
        id = id,
        threadId = threadId,
        toolName = toolName,
        summary = summary,
        outputPreview = outputPreview,
        isSuccess = isSuccess,
        durationMs = durationMs,
        helperBotName = helperBotName,
        spawnedThreadId = spawnedThreadId,
        createdAt = createdAt
    )
