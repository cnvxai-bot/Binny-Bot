package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM bot_threads ORDER BY sortOrder ASC")
    fun observeThreads(): Flow<List<BotThreadEntity>>

    @Query("SELECT COUNT(*) FROM bot_threads")
    suspend fun getThreadCount(): Int

    @Query("SELECT * FROM bot_threads WHERE id = :threadId LIMIT 1")
    suspend fun getThreadById(threadId: String): BotThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThreads(threads: List<BotThreadEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: BotThreadEntity)

    @Query("DELETE FROM bot_threads WHERE id = :threadId")
    suspend fun deleteThreadById(threadId: String)

    @Query("UPDATE bot_threads SET lastPreview = :preview, timestampLabel = :timestampLabel WHERE id = :threadId")
    suspend fun updateThreadPreview(threadId: String, preview: String, timestampLabel: String)

    @Query("UPDATE bot_threads SET systemInstruction = :instruction WHERE id = :threadId")
    suspend fun updateThreadInstruction(threadId: String, instruction: String)

    @Query(
        "UPDATE bot_threads SET title = :title, roleLabel = :roleLabel, " +
            "avatarShape = :avatarShape, accentHex = :accentHex, systemInstruction = :instruction " +
            "WHERE id = :threadId"
    )
    suspend fun updateThreadProfile(
        threadId: String,
        title: String,
        roleLabel: String,
        avatarShape: String,
        accentHex: Long,
        instruction: String
    )

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt ASC, id ASC")
    fun observeMessages(threadId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesSnapshot(threadId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessageEntity>)

    @Query("SELECT * FROM chat_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: Long): ChatMessageEntity?

    @Query("UPDATE chat_messages SET content = :content, actionLabel = :actionLabel WHERE id = :messageId")
    suspend fun updateMessageContentAndAction(messageId: Long, content: String, actionLabel: String?)

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId")
    suspend fun clearThreadMessages(threadId: String)

    @Query(
        """
        DELETE FROM chat_messages
        WHERE senderType IN ('BOT', 'STATUS_CARD')
          AND (
            content LIKE 'Grok Bot ready via Gemini%'
            OR content LIKE '%binary signature, APK manifest, or disassembly snippet%'
            OR content LIKE 'Assistant ready via Gemini AI. Ask anything, paste code to refactor%'
            OR content LIKE 'Share your project goal and I%ll coordinate specs, architecture, coding, and testing across the crew.'
            OR content LIKE 'Bring a screen idea, API contract, or bug%'
            OR content LIKE 'Gemini AI Crew is active via Firebase AI Logic.%'
            OR (senderName = 'Workspace Ready' AND senderType = 'STATUS_CARD')
          )
        """
    )
    suspend fun deleteLegacySeedMessages()

    @Query(
        """
        UPDATE bot_threads
        SET lastPreview = 'No messages yet'
        WHERE lastPreview != 'No messages yet'
          AND NOT EXISTS (
            SELECT 1 FROM chat_messages WHERE chat_messages.threadId = bot_threads.id
          )
        """
    )
    suspend fun resetStaleEmptyPreviews()

    @Query("SELECT * FROM endpoint_configs ORDER BY name ASC")
    fun observeEndpoints(): Flow<List<EndpointConfigEntity>>

    @Query("SELECT COUNT(*) FROM endpoint_configs")
    suspend fun getEndpointCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEndpoint(endpoint: EndpointConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEndpoints(endpoints: List<EndpointConfigEntity>)

    @Query("SELECT * FROM endpoint_configs WHERE id = :endpointId LIMIT 1")
    suspend fun getEndpointById(endpointId: String): EndpointConfigEntity?

    @Query("DELETE FROM endpoint_configs WHERE id = :endpointId")
    suspend fun deleteEndpointById(endpointId: String)

    // Per-bot persistent memory
    @Query("SELECT * FROM bot_memories WHERE threadId = :threadId ORDER BY updatedAt DESC")
    fun observeMemories(threadId: String): Flow<List<BotMemoryEntity>>

    @Query("SELECT * FROM bot_memories ORDER BY updatedAt DESC")
    fun observeAllMemories(): Flow<List<BotMemoryEntity>>

    @Query("SELECT * FROM bot_memories WHERE threadId = :threadId ORDER BY updatedAt DESC")
    suspend fun getMemoriesSnapshot(threadId: String): List<BotMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: BotMemoryEntity)

    @Query("DELETE FROM bot_memories WHERE threadId = :threadId AND key = :key")
    suspend fun deleteMemoryByKey(threadId: String, key: String)

    @Query("DELETE FROM bot_memories WHERE id = :memoryId")
    suspend fun deleteMemoryById(memoryId: Long)

    // Per-bot tool & helper execution history
    @Query("SELECT * FROM tool_execution_logs WHERE threadId = :threadId ORDER BY createdAt DESC LIMIT 100")
    fun observeToolLogs(threadId: String): Flow<List<ToolExecutionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertToolLog(log: ToolExecutionLogEntity): Long

    @Query("DELETE FROM tool_execution_logs WHERE threadId = :threadId")
    suspend fun clearToolLogs(threadId: String)

    // Unified global search across chats & tool logs
    @Query(
        """
        SELECT * FROM chat_messages
        WHERE content LIKE '%' || :query || '%' ESCAPE '\'
           OR senderName LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY createdAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchMessages(query: String, limit: Int = 50): List<ChatMessageEntity>

    @Query(
        """
        SELECT * FROM tool_execution_logs
        WHERE toolName LIKE '%' || :query || '%' ESCAPE '\'
           OR summary LIKE '%' || :query || '%' ESCAPE '\'
           OR outputPreview LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY createdAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchToolLogs(query: String, limit: Int = 50): List<ToolExecutionLogEntity>
}
