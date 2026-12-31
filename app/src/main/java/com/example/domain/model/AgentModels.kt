package com.example.domain.model

data class BotMemory(
    val id: Long = 0L,
    val threadId: String,
    val key: String,
    val value: String,
    val category: String = "fact",
    val updatedAt: Long = System.currentTimeMillis()
)

data class ToolExecutionLog(
    val id: Long = 0L,
    val threadId: String,
    val toolName: String,
    val summary: String,
    val outputPreview: String,
    val isSuccess: Boolean,
    val durationMs: Long,
    val helperBotName: String? = null,
    val spawnedThreadId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class WorkspaceFileEntry(
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val scope: FileScope = FileScope.BOT
)

enum class FileScope(val label: String) {
    BOT("Bot"),
    SHARED("Shared")
}

data class BrowseResult(
    val requestedUrl: String,
    val finalUrl: String,
    val statusCode: Int,
    val title: String,
    val textContent: String,
    val links: List<Pair<String, String>>,
    val elapsedMs: Long
)

data class ShellCommandResult(
    val command: String,
    val output: String,
    val isSuccess: Boolean,
    val workingDir: String,
    val durationMs: Long,
    val exitCode: Int = if (isSuccess) 0 else 1,
    val isRealShell: Boolean = false
)

data class ToolCallRequest(
    val tool: String,
    val args: Map<String, String>
)

data class ToolExecutionResult(
    val tool: String,
    val summary: String,
    val output: String,
    val isSuccess: Boolean,
    val durationMs: Long,
    val helperBotName: String? = null,
    val spawnedThreadId: String? = null
)
