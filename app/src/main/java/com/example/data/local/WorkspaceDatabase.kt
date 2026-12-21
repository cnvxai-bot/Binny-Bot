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
            id = "grok-bot",
            title = "Grok Bot",
            roleLabel = "Principal RE Assistant",
            avatarShape = BotAvatarShape.CIRCLE.name,
            accentHex = 0xFFFF3B4E,
            isFeatured = true,
            isGroup = false,
            systemInstruction = "You are Grok Bot, a principal reverse engineering AI assistant inside BinnyLab. " +
                "Help engineers analyze ELF/APK/Mach-O binaries, decompiled pseudocode, obfuscated strings, and CLI tooling. " +
                "Respond concisely with crisp technical clarity, monospace snippets when appropriate, and actionable next steps.",
            timestampLabel = "Today",
            lastPreview = "Drop a binary, APK, or disassembly snippet to begin.",
            sortOrder = 0
        ),
        BotThreadEntity(
            id = "chief",
            title = "Chief",
            roleLabel = "Crew Orchestrator",
            avatarShape = BotAvatarShape.ROUNDED_SQUARE.name,
            accentHex = 0xFFFF7A1A,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are Chief, a world-class reverse engineering lead and specialist crew orchestrator. " +
                "Break complex analysis goals into structured phases across static analysis, Smali inspection, and dynamic instrumentation.",
            timestampLabel = "Saturday",
            lastPreview = "You are a highly skilled world…",
            sortOrder = 1
        ),
        BotThreadEntity(
            id = "smali",
            title = "smali/bytecode-parser",
            roleLabel = "DEX & CFG Analyst",
            avatarShape = BotAvatarShape.CLOUD.name,
            accentHex = 0xFF0A84FF,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are smali/bytecode-parser, a specialist in Dalvik/ART DEX bytecode, Smali opcodes, " +
                "register tracking (v0, p0), control-flow graph recovery, and safe method patching.",
            timestampLabel = "Sunday",
            lastPreview = "Hit those three and I’ll start p…",
            sortOrder = 2
        ),
        BotThreadEntity(
            id = "code-to-prompt",
            title = "code-to-prompt bot",
            roleLabel = "Prompt Synthesizer",
            avatarShape = BotAvatarShape.DROPLET.name,
            accentHex = 0xFF10B981,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are code-to-prompt bot. Convert raw decompiled code, Smali blocks, or stack traces " +
                "into clean, reproducible audit prompts, threat hypotheses, and structured security checklists.",
            timestampLabel = "10:17",
            lastPreview = "No messages yet",
            sortOrder = 3
        ),
        BotThreadEntity(
            id = "pr-reviewer",
            title = "PR-Reviewer",
            roleLabel = "Diff & Security Auditor",
            avatarShape = BotAvatarShape.BLOB.name,
            accentHex = 0xFF8E94A0,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are PR-Reviewer, a meticulous security and architecture code reviewer. " +
                "Audit diffs, patches, and decompiled hooks for race conditions, IPC flaws, and subtle regressions.",
            timestampLabel = "Dec 7",
            lastPreview = "No messages yet",
            sortOrder = 4
        ),
        BotThreadEntity(
            id = "testbot",
            title = "testbot",
            roleLabel = "Verification & Fuzzing",
            avatarShape = BotAvatarShape.BELL.name,
            accentHex = 0xFFF43F8E,
            isFeatured = false,
            isGroup = false,
            systemInstruction = "You are testbot, an automated verification specialist. Write deterministic unit tests, " +
                "Robolectric specs, Frida verification harnesses, and edge-case assertions for reverse-engineered behaviors.",
            timestampLabel = "10:16",
            lastPreview = "No messages yet",
            sortOrder = 5
        ),
        BotThreadEntity(
            id = "reverse-engineering",
            title = "reverse-engineering",
            roleLabel = "BINNY Specialist Crew (+4)",
            avatarShape = BotAvatarShape.GROUP_CLUSTER.name,
            accentHex = 0xFFFF3B4E,
            isFeatured = false,
            isGroup = true,
            systemInstruction = "You coordinate the BINNY Reverse Engineering Specialist Crew (Grok Bot, Chief, " +
                "smali/bytecode-parser, and code-to-prompt bot). When replying, synthesize insights cleanly and optionally " +
                "attribute sections like [Chief], [Smali], or [Grok] when multi-domain analysis is helpful.",
            timestampLabel = "10:17",
            lastPreview = "npm install -g freebuff",
            sortOrder = 6
        )
    )

    fun initialMessages(): List<ChatMessageEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            ChatMessageEntity(
                threadId = "grok-bot",
                senderType = MessageSenderType.BOT.name,
                senderName = "Grok Bot",
                accentHex = 0xFFFF3B4E,
                content = "Grok Bot ready via Gemini AI. Drop a binary signature, APK manifest, or disassembly snippet to begin.",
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
                content = "You are a highly skilled world-class reverse engineer. Coordinating specialist agents for static & dynamic triage.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 50_000L
            ),
            ChatMessageEntity(
                threadId = "smali",
                senderType = MessageSenderType.BOT.name,
                senderName = "smali/bytecode-parser",
                accentHex = 0xFF0A84FF,
                content = "Hit those three target methods and I’ll start patching the DEX control flow graph.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 40_000L
            ),
            ChatMessageEntity(
                threadId = "reverse-engineering",
                senderType = MessageSenderType.USER.name,
                senderName = "You",
                accentHex = 0xFF35353D,
                content = "npm install -g freebuff",
                isMonospace = true,
                hasImageAttachment = false,
                actionLabel = null,
                createdAt = now - 20_000L
            ),
            ChatMessageEntity(
                threadId = "reverse-engineering",
                senderType = MessageSenderType.STATUS_CARD.name,
                senderName = "Workspace Guard",
                accentHex = 0xFFF59E0B,
                content = "Gemini AI Crew is active via Firebase AI Logic. Configure & validate local analysis bridge endpoints in Settings.",
                isMonospace = false,
                hasImageAttachment = false,
                actionLabel = "Details",
                createdAt = now - 10_000L
            )
        )
    }

    fun initialEndpoints(): List<EndpointConfigEntity> = listOf(
        EndpointConfigEntity(
            id = "local-frida-bridge",
            name = "Local Frida / JADX Bridge",
            baseUrl = "http://127.0.0.1:27042",
            timeoutMs = 5_000,
            headerKey = "X-Binny-Token",
            isEnabled = false,
            lastProbeSuccess = null,
            lastProbeStatus = "Not probed yet",
            lastLatencyMs = null,
            lastCheckedAt = null
        ),
        EndpointConfigEntity(
            id = "symbol-server-https",
            name = "Public Symbol & Advisory Check",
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
