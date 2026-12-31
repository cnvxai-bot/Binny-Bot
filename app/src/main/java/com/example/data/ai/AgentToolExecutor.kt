package com.example.data.ai

import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.SafeWebBrowserService
import com.example.data.computer.SandboxedScriptRunner
import com.example.data.computer.SandboxedShellRunner
import com.example.data.local.WorkspaceDao
import com.example.data.local.toEntity
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.FileScope
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.ToolCallRequest
import com.example.domain.model.ToolExecutionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AgentToolExecutor(
    private val dao: WorkspaceDao,
    private val fileWorkspace: BotFileWorkspace,
    private val shellRunner: SandboxedShellRunner,
    private val webBrowser: SafeWebBrowserService,
    private val onSpawnBot: suspend (
        name: String,
        role: String,
        instruction: String,
        initialMessage: String?,
        shape: BotAvatarShape,
        accentHex: Long,
        section: String?
    ) -> BotThread,
    private val onDelegateToBot: suspend (
        botQuery: String,
        task: String,
        sharedFile: String?
    ) -> Pair<BotThread, String>,
    private val onRunHelper: suspend (
        helperName: String,
        helperInstruction: String,
        task: String
    ) -> String,
    private val scriptRunner: SandboxedScriptRunner = SandboxedScriptRunner(fileWorkspace, shellRunner)
) {
    suspend fun execute(
        threadId: String,
        request: ToolCallRequest,
        allowSpawningAndHelpers: Boolean = true,
        requestApproval: (suspend (ToolCallRequest) -> Boolean)? = null
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        if (requestApproval != null) {
            val approved = requestApproval(request)
            if (!approved) {
                return@withContext ToolExecutionResult(
                    tool = request.tool,
                    summary = "Denied ${request.tool}",
                    output = "Permission denied by user for tool '${request.tool}'. Do not run this action without explicit approval; tell the user what permission you needed.",
                    isSuccess = false,
                    durationMs = elapsedMs(startNs)
                )
            }
        }
        try {
            when (request.tool) {
                "run_command" -> {
                    val cmd = request.args["command"].orEmpty()
                    val res = shellRunner.execute(threadId, cmd)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "$ $cmd".take(90),
                        output = res.output.ifBlank { "(no output)" },
                        isSuccess = res.isSuccess,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "run_script" -> {
                    val rawLang = request.args["language"].orEmpty().trim().lowercase()
                    val requestedPath = request.args["path"]?.trim()?.takeIf { it.isNotEmpty() }
                    val inlineCode = request.args["code"]?.takeIf { it.isNotBlank() }
                    val shouldSave = !request.args["save"].equals("false", ignoreCase = true)
                    val scope = parseScope(request.args["scope"])
                    val isPython = rawLang in setOf("py", "python", "python3") ||
                        (rawLang.isEmpty() && requestedPath?.endsWith(".py", ignoreCase = true) == true)
                    val resolvedLang = if (isPython) "python" else "bash"
                    val ext = if (isPython) "py" else "sh"

                    val (scriptCode, savedPath) = if (inlineCode != null) {
                        if (shouldSave) {
                            val targetPath = requestedPath
                                ?: "scripts/agent_${System.currentTimeMillis() % 100_000}.$ext"
                            val normalizedPath = if (targetPath.contains('/')) targetPath else "scripts/$targetPath"
                            val entry = fileWorkspace.writeFile(
                                threadId = threadId,
                                relativePath = normalizedPath,
                                content = inlineCode,
                                scope = scope,
                                append = false
                            )
                            inlineCode to entry.relativePath
                        } else {
                            inlineCode to requestedPath
                        }
                    } else if (requestedPath != null) {
                        val existingCode = fileWorkspace.readFileText(threadId, requestedPath, scope)
                        existingCode to requestedPath
                    } else {
                        throw IllegalArgumentException("run_script requires either 'code' or an existing 'path'.")
                    }

                    val res = scriptRunner.runScript(
                        threadId = threadId,
                        language = resolvedLang,
                        code = scriptCode,
                        scriptPath = savedPath
                    )
                    val prefix = savedPath?.let { "Script: $it\n" }.orEmpty()
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "${res.language}: ${savedPath ?: "inline"}".take(90),
                        output = (prefix + res.output).trim(),
                        isSuccess = res.isSuccess,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "browse_url" -> {
                    val url = request.args["url"].orEmpty()
                    val res = webBrowser.browse(url)
                    val formatted = buildString {
                        appendLine("Title: ${res.title}")
                        appendLine("URL: ${res.finalUrl} (HTTP ${res.statusCode}, ${res.elapsedMs}ms)")
                        appendLine()
                        appendLine(res.textContent)
                        if (res.links.isNotEmpty()) {
                            appendLine()
                            appendLine("Links:")
                            res.links.take(12).forEach { (label, href) ->
                                appendLine("- $label: $href")
                            }
                        }
                    }.trim()
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Browsed ${res.title.take(52)} (${res.statusCode})",
                        output = formatted,
                        isSuccess = res.statusCode in 200..399,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "list_files" -> {
                    val path = request.args["path"].orEmpty().ifBlank { "." }
                    val scope = parseScope(request.args["scope"])
                    val entries = fileWorkspace.listFiles(threadId, path, scope, recursive = true)
                    val text = if (entries.isEmpty()) {
                        "(directory empty)"
                    } else {
                        entries.joinToString("\n") { e ->
                            val meta = if (e.isDirectory) "dir" else "${e.sizeBytes} bytes"
                            "${e.relativePath} ($meta)"
                        }
                    }
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Listed ${entries.size} item${if (entries.size == 1) "" else "s"} in ${scope.label.lowercase()}/$path",
                        output = text,
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "read_file" -> {
                    val path = request.args["path"].orEmpty()
                    val scope = parseScope(request.args["scope"])
                    val content = fileWorkspace.readFileText(threadId, path, scope)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Read ${scope.label.lowercase()}/$path (${content.length} chars)",
                        output = content,
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "write_file" -> {
                    val path = request.args["path"].orEmpty()
                    val content = request.args["content"].orEmpty()
                    val scope = parseScope(request.args["scope"])
                    val append = request.args["append"].equals("true", ignoreCase = true)
                    val entry = fileWorkspace.writeFile(threadId, path, content, scope, append = append)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "${if (append) "Appended" else "Wrote"} ${entry.relativePath} (${entry.sizeBytes} B)",
                        output = "Saved ${entry.relativePath} (${entry.sizeBytes} bytes) in ${scope.label} workspace.",
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "delete_file" -> {
                    val path = request.args["path"].orEmpty()
                    val scope = parseScope(request.args["scope"])
                    val removed = fileWorkspace.deletePath(threadId, path, scope)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = if (removed) "Deleted $path" else "File not found: $path",
                        output = if (removed) "Deleted $path" else "Nothing deleted; $path not found.",
                        isSuccess = removed,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "search_files" -> {
                    val query = request.args["query"].orEmpty()
                    val scope = parseScope(request.args["scope"])
                    val matches = fileWorkspace.searchFiles(threadId, query, scope)
                    val text = if (matches.isEmpty()) "(no matches)" else matches.joinToString("\n")
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Found ${matches.size} match${if (matches.size == 1) "" else "es"} for \"$query\"",
                        output = text,
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "save_memory" -> {
                    val key = request.args["key"].orEmpty().trim()
                    val value = request.args["value"].orEmpty().trim()
                    val category = request.args["category"].orEmpty().trim().ifBlank { "fact" }
                    if (key.isEmpty() || value.isEmpty()) {
                        throw IllegalArgumentException("save_memory requires non-empty key and value.")
                    }
                    dao.upsertMemory(
                        BotMemory(
                            threadId = threadId,
                            key = key.take(80),
                            value = value.take(600),
                            category = category.take(32),
                            updatedAt = System.currentTimeMillis()
                        ).toEntity()
                    )
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Saved memory: $key",
                        output = "Stored [$category] $key = $value",
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "delete_memory" -> {
                    val key = request.args["key"].orEmpty().trim()
                    if (key.isEmpty()) throw IllegalArgumentException("delete_memory requires key.")
                    dao.deleteMemoryByKey(threadId, key)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Deleted memory: $key",
                        output = "Removed memory key '$key'.",
                        isSuccess = true,
                        durationMs = elapsedMs(startNs)
                    )
                }

                "delegate_to_bot" -> {
                    if (!allowSpawningAndHelpers) {
                        throw SecurityException("Delegated specialists cannot nest further team delegations.")
                    }
                    val targetBot = request.args["bot"].orEmpty().trim()
                    val task = request.args["task"].orEmpty().trim()
                    val sharedFile = request.args["sharedFile"]?.trim()?.takeIf { it.isNotEmpty() }
                    if (targetBot.isEmpty() || task.isEmpty()) {
                        throw IllegalArgumentException("delegate_to_bot requires non-empty bot and task.")
                    }
                    val (resolvedBot, specialistReply) = onDelegateToBot(targetBot, task, sharedFile)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Delegated to ${resolvedBot.title}",
                        output = specialistReply,
                        isSuccess = true,
                        durationMs = elapsedMs(startNs),
                        helperBotName = resolvedBot.title,
                        spawnedThreadId = resolvedBot.id
                    )
                }

                "spawn_bot" -> {
                    if (!allowSpawningAndHelpers) {
                        throw SecurityException("Short-lived helpers cannot spawn new bots.")
                    }
                    val name = request.args["name"].orEmpty().trim()
                    if (name.isEmpty()) throw IllegalArgumentException("spawn_bot requires name.")
                    val role = request.args["role"].orEmpty().trim().ifBlank { "Spawned Specialist" }
                    val instruction = request.args["instruction"].orEmpty().trim()
                        .ifBlank { "You are $name, a specialist bot spawned in OpenCode Bot." }
                    val initialMessage = request.args["initialMessage"]?.trim()?.takeIf { it.isNotEmpty() }
                    val section = request.args["section"]?.trim()?.takeIf { it.isNotEmpty() }
                    val shape = SELECTABLE_BOT_SHAPES.find {
                        it.name.equals(request.args["shape"], ignoreCase = true)
                    } ?: SELECTABLE_BOT_SHAPES.random()
                    val accent = BOT_COLOR_PALETTE.drop(1).random()

                    val spawned = onSpawnBot(name, role, instruction, initialMessage, shape, accent, section)
                    val sectionNote = section?.let { ", section=$it" }.orEmpty()
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Spawned bot: ${spawned.title}",
                        output = "Created new bot '${spawned.title}' (id=${spawned.id}, role=${spawned.roleLabel}$sectionNote)." +
                            if (initialMessage != null) " Seeded with initial task." else "",
                        isSuccess = true,
                        durationMs = elapsedMs(startNs),
                        spawnedThreadId = spawned.id
                    )
                }

                "run_helper" -> {
                    if (!allowSpawningAndHelpers) {
                        throw SecurityException("Helpers cannot nest additional helper calls.")
                    }
                    val helperName = request.args["name"].orEmpty().trim().ifBlank { "helper" }
                    val helperInstruction = request.args["instruction"].orEmpty().trim()
                        .ifBlank { "You are $helperName, a concise short-lived helper sub-agent." }
                    val task = request.args["task"].orEmpty().trim()
                    if (task.isEmpty()) throw IllegalArgumentException("run_helper requires task.")

                    val helperOutput = onRunHelper(helperName, helperInstruction, task)
                    ToolExecutionResult(
                        tool = request.tool,
                        summary = "Helper $helperName completed",
                        output = helperOutput,
                        isSuccess = true,
                        durationMs = elapsedMs(startNs),
                        helperBotName = helperName
                    )
                }

                else -> ToolExecutionResult(
                    tool = request.tool,
                    summary = "Unknown tool: ${request.tool}",
                    output = "Error: Unknown tool '${request.tool}'.",
                    isSuccess = false,
                    durationMs = elapsedMs(startNs)
                )
            }
        } catch (e: Exception) {
            ToolExecutionResult(
                tool = request.tool,
                summary = "${request.tool} failed: ${e.message ?: "error"}".take(90),
                output = "Error: ${e.message ?: e::class.simpleName}",
                isSuccess = false,
                durationMs = elapsedMs(startNs)
            )
        }
    }

    private fun parseScope(raw: String?): FileScope =
        if (raw.equals("shared", ignoreCase = true)) FileScope.SHARED else FileScope.BOT

    private fun elapsedMs(startNs: Long): Long = (System.nanoTime() - startNs) / 1_000_000L

    companion object {
        fun describeApprovalDetails(request: ToolCallRequest): Pair<String, String> = when (request.tool) {
            "run_command" -> {
                val cmd = request.args["command"].orEmpty()
                "Execute sandbox command" to "$ $cmd".take(360)
            }
            "run_script" -> {
                val lang = request.args["language"].orEmpty().ifBlank { "script" }
                val path = request.args["path"].orEmpty().ifBlank { "(inline $lang)" }
                val preview = request.args["code"].orEmpty().lineSequence().take(6).joinToString("\n")
                "Run $lang script ($path)" to preview.ifBlank { path }.take(360)
            }
            "write_file" -> {
                val path = request.args["path"].orEmpty()
                val scope = request.args["scope"].orEmpty().ifBlank { "bot" }
                val content = request.args["content"].orEmpty()
                "Write ${content.length} chars to $scope/$path" to content.take(320)
            }
            "delete_file" -> {
                val path = request.args["path"].orEmpty()
                val scope = request.args["scope"].orEmpty().ifBlank { "bot" }
                "Delete $scope/$path" to "Target: $scope/$path"
            }
            else -> {
                val argsPreview = request.args.entries.joinToString(", ") { "${it.key}=${it.value.take(40)}" }
                "Run ${request.tool}" to argsPreview.take(320)
            }
        }
    }
}
