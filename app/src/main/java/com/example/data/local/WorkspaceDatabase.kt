package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.MessageSenderType

@Database(
    entities = [
        BotThreadEntity::class,
        ChatMessageEntity::class,
        EndpointConfigEntity::class,
        BotMemoryEntity::class,
        ToolExecutionLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class WorkspaceDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        @Volatile
        private var instance: WorkspaceDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE endpoint_configs ADD COLUMN type TEXT NOT NULL DEFAULT 'BRIDGE'")
                db.execSQL("ALTER TABLE endpoint_configs ADD COLUMN modelName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE endpoint_configs ADD COLUMN hasApiKey INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bot_memories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        threadId TEXT NOT NULL,
                        key TEXT NOT NULL,
                        value TEXT NOT NULL,
                        category TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(threadId) REFERENCES bot_threads(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bot_memories_threadId_key ON bot_memories(threadId, key)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bot_memories_threadId ON bot_memories(threadId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tool_execution_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        threadId TEXT NOT NULL,
                        toolName TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        outputPreview TEXT NOT NULL,
                        isSuccess INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        helperBotName TEXT,
                        spawnedThreadId TEXT,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(threadId) REFERENCES bot_threads(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tool_execution_logs_threadId ON tool_execution_logs(threadId)")
            }
        }

        fun getInstance(context: Context): WorkspaceDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WorkspaceDatabase::class.java,
                    "binnylab_workspace.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

object WorkspaceSeedData {
    fun initialThreads(): List<BotThreadEntity> = listOf(
        BotThreadEntity(
            id = "assistant",
            title = "Assistant",
            roleLabel = "General AI Assistant",
            avatarShape = BotAvatarShape.CIRCLE.name,
            accentHex = 0xFFFF3B4E,
            isFeatured = true,
            isGroup = false,
            systemInstruction = "You are Assistant, a versatile AI companion inside BinnyLab. " +
                "Help with everyday questions, brainstorming, writing, coding, and planning apps. " +
                "Respond clearly and concisely with code snippets and practical next steps when helpful.",
            timestampLabel = "Today",
            lastPreview = "Ask a question, share code, or plan an app.",
            sortOrder = 0
        ),
        BotThreadEntity(
            id = "chief",
            title = "Chief",
            roleLabel = "Project Orchestrator",
            avatarShape = BotAvatarShape.ROUNDED_SQUARE.name,
            accentHex = 0xFFFF7A1A,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are Chief, a pragmatic technical lead and specialist crew orchestrator. " +
                "Break complex app-building and coding goals into structured phases across architecture, implementation, UI polish, and testing.",
            timestampLabel = "Saturday",
            lastPreview = "Tell me what you want to build next.",
            sortOrder = 1
        ),
        BotThreadEntity(
            id = "code-architect",
            title = "Code Architect",
            roleLabel = "Kotlin & Multi-Stack Engineer",
            avatarShape = BotAvatarShape.CLOUD.name,
            accentHex = 0xFF0A84FF,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are Code Architect, a senior software engineer fluent in Kotlin, Jetpack Compose, Python, TypeScript, and SQL. " +
                "Design clean architectures, write modular production-ready code, and explain trade-offs clearly.",
            timestampLabel = "Sunday",
            lastPreview = "Share a feature spec or snippet to build.",
            sortOrder = 2
        ),
        BotThreadEntity(
            id = "prompt-builder",
            title = "Prompt Builder",
            roleLabel = "Spec & Prompt Synthesizer",
            avatarShape = BotAvatarShape.DROPLET.name,
            accentHex = 0xFF10B981,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are Prompt Builder. Turn rough ideas, notes, or code snippets " +
                "into structured app specs, user stories, implementation checklists, and crisp prompts.",
            timestampLabel = "10:17",
            lastPreview = "No messages yet",
            sortOrder = 3
        ),
        BotThreadEntity(
            id = "pr-reviewer",
            title = "PR-Reviewer",
            roleLabel = "Code Quality Reviewer",
            avatarShape = BotAvatarShape.BLOB.name,
            accentHex = 0xFF8E94A0,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are PR-Reviewer, a meticulous code and architecture reviewer. " +
                "Review diffs, pull requests, and designs for readability, edge cases, performance bottlenecks, and subtle regressions.",
            timestampLabel = "Dec 7",
            lastPreview = "No messages yet",
            sortOrder = 4
        ),
        BotThreadEntity(
            id = "testbot",
            title = "testbot",
            roleLabel = "Testing & QA Specialist",
            avatarShape = BotAvatarShape.BELL.name,
            accentHex = 0xFFF43F8E,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are testbot, an automated testing specialist. Write deterministic unit tests, " +
                "Robolectric specs, integration checks, and edge-case assertions for apps and libraries.",
            timestampLabel = "10:16",
            lastPreview = "No messages yet",
            sortOrder = 5
        ),
        BotThreadEntity(
            id = "app-studio",
            title = "app-studio",
            roleLabel = "App Builder Crew (+4)",
            avatarShape = BotAvatarShape.GROUP_CLUSTER.name,
            accentHex = 0xFFFF3B4E,
            isFeatured = false,
            isGroup = true,
            systemInstruction = "You coordinate the App Builder Crew (Assistant, Chief, Code Architect, and Prompt Builder). " +
                "When replying, synthesize ideas cleanly and optionally attribute sections like [Chief], [Code Architect], or [Assistant] when multi-perspective planning is helpful.",
            timestampLabel = "10:17",
            lastPreview = "Ready to brainstorm, code, and build.",
            sortOrder = 6
        )
    )

    fun initialMessages(): List<ChatMessageEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            ChatMessageEntity(
                threadId = "assistant",
                senderType = MessageSenderType.BOT.name,
                senderName = "Assistant",
                accentHex = 0xFFFF3B4E,
                content = "Assistant ready via Gemini AI. Ask anything, paste code to refactor, or outline an app you want to build.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 60_000L
            ),
            ChatMessageEntity(
                threadId = "chief",
                senderType = MessageSenderType.BOT.name,
                senderName = "Chief",
                accentHex = 0xFFFF7A1A,
                content = "Share your project goal and I’ll coordinate specs, architecture, coding, and testing across the crew.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 50_000L
            ),
            ChatMessageEntity(
                threadId = "code-architect",
                senderType = MessageSenderType.BOT.name,
                senderName = "Code Architect",
                accentHex = 0xFF0A84FF,
                content = "Bring a screen idea, API contract, or bug — we’ll design clean Kotlin, Compose, Python, or web code together.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 40_000L
            ),
            ChatMessageEntity(
                threadId = "app-studio",
                senderType = MessageSenderType.STATUS_CARD.name,
                senderName = "Workspace Ready",
                accentHex = 0xFFF59E0B,
                content = "Gemini AI Crew is active via Firebase AI Logic. Optionally configure & validate custom OpenAI-compatible or local API endpoints in Settings.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = "Details",
                createdAt = now - 10_000L
            )
        )
    }

    fun initialEndpoints(): List<EndpointConfigEntity> = listOf(
        EndpointConfigEntity(
            id = "local-dev-bridge",
            name = "Local Dev API Bridge",
            baseUrl = "http://127.0.0.1:8080",
            timeoutMs = 5_000,
            headerKey = "X-Binny-Token",
            isEnabled = false,
            lastProbeSuccess = null,
            lastProbeStatus = "Not probed yet",
            lastLatencyMs = null,
            lastCheckedAt = null
        ),
        EndpointConfigEntity(
            id = "public-health-https",
            name = "Public Connectivity Check",
            baseUrl = "https://www.google.com",
            timeoutMs = 8_000,
            headerKey = "",
            isEnabled = true,
            lastProbeSuccess = null,
            lastProbeStatus = "Ready to validate",
            lastLatencyMs = null,
            lastCheckedAt = null
        )
    )
}
