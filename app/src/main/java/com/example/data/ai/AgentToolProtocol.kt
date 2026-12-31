package com.example.data.ai

import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.ToolApprovalPolicy
import com.example.domain.model.ToolCallRequest
import com.example.domain.model.ToolExecutionResult
import com.example.domain.model.resolveBotSection
import org.json.JSONObject

object AgentToolProtocol {

    private val TOOL_CALL_REGEX = Regex(
        "<tool_call>\\s*(\\{.*?\\})\\s*</tool_call>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun buildAugmentedSystemInstruction(
        baseInstruction: String,
        botTitle: String,
        memories: List<BotMemory>,
        workspaceListing: String,
        existingBots: List<BotThread>,
        allowSpawningAndHelpers: Boolean = true,
        customSections: Set<String> = emptySet(),
        sectionWorkflow: SectionWorkflow? = null,
        agentKind: CodingAgentKind = CodingAgentKind.GEMINI_NATIVE,
        workspaceFolder: String = "",
        approvalPolicy: ToolApprovalPolicy = ToolApprovalPolicy.ASK_SENSITIVE,
        groupMemberNames: List<String> = emptyList()
    ): String = buildString {
        appendLine(baseInstruction.trim())
        if (sectionWorkflow != null &&
            (sectionWorkflow.description.isNotBlank() || sectionWorkflow.workflowInstruction.isNotBlank())
        ) {
            appendLine()
            appendLine("## Assigned Workspace Section Workflow (${sectionWorkflow.sectionName})")
            if (sectionWorkflow.description.isNotBlank()) {
                appendLine("Purpose: ${sectionWorkflow.description}")
            }
            if (sectionWorkflow.workflowInstruction.isNotBlank()) {
                appendLine("Workflow directive: ${sectionWorkflow.workflowInstruction}")
            }
        }
        appendLine()
        appendLine("## Coding Agent Runtime & Dedicated Workspace ($botTitle)")
        val folderDisplay = workspaceFolder.trim().ifBlank { botTitle.lowercase().replace(Regex("[^a-z0-9_-]+"), "-") }
        appendLine(agentKind.buildAgentRuntimeBanner(folderDisplay))
        appendLine("Tool permission mode: ${approvalPolicy.displayLabel}")
        if (groupMemberNames.isNotEmpty()) {
            appendLine("Active group chat participants: ${groupMemberNames.joinToString(", ")}")
        }
        appendLine("You operate in ONE ongoing thread with persistent memory, history, and a live sandboxed workspace.")
        if (memories.isEmpty()) {
            appendLine("Saved memories: (none yet)")
        } else {
            appendLine("Saved memories:")
            memories.take(30).forEach { m ->
                appendLine("- [${m.category}] ${m.key}: ${m.value}")
            }
        }
        appendLine()
        appendLine("## Live Sandboxed Workspace Files")
        appendLine(workspaceListing.ifBlank { "(empty)" })
        if (existingBots.isNotEmpty() && allowSpawningAndHelpers) {
            appendLine()
            appendLine("## Existing Team Bots")
            existingBots.take(15).forEach { b ->
                val section = resolveBotSection(b, customSections)
                appendLine("- ${b.title} (id=${b.id}, role=${b.roleLabel}, section=$section)")
            }
        }
        appendLine()
        appendLine("## Available Tools")
        appendLine("To use a tool, reply with EXACTLY ONE XML-wrapped JSON block and stop:")
        appendLine("""<tool_call>{"tool":"TOOL_NAME","args":{...}}</tool_call>""")
        appendLine("After you receive <tool_result>, inspect the real output and either call another tool or give your final concise answer.")
        appendLine("Never invent or fake tool outputs. Only use tools when actually needed.")
        appendLine("Tools:")
        appendLine("- run_command: args {command}. Runs a safe sandbox command in your workspace + /shared (ls, cat, grep, head, tail, wc, find, tree, mkdir, touch, rm, cp, mv, echo, sort, uniq, base64, sha256, md5, bash, python3, date, env, help; supports |, >, >>).")
        appendLine("- run_script: args {language: \"bash\"|\"python\", path?, code?, save?}. Autonomously writes and executes a sandboxed Bash or Python-subset script (base64, hashlib, re, json, math, file open/read/write, loops) in your workspace to solve coding and automation tasks. When code is provided, saves to scripts/<name>.sh|.py unless save=\"false\".")
        appendLine("- browse_url: args {url}. Fetches a live public http/https webpage and returns clean text + links.")
        appendLine("- list_files: args {path?, scope?} where scope is \"bot\" or \"shared\".")
        appendLine("- read_file: args {path, scope?}.")
        appendLine("- write_file: args {path, content, scope?, append?}.")
        appendLine("- delete_file: args {path, scope?}.")
        appendLine("- search_files: args {query, scope?}.")
        appendLine("- save_memory: args {key, value, category?}. Persists important facts across turns.")
        appendLine("- delete_memory: args {key}.")
        if (allowSpawningAndHelpers) {
            appendLine("- delegate_to_bot: args {bot, task, sharedFile?}. Delegates a focused sub-task to an existing specialist bot from Existing Team Bots (using its own memories, workspace, and /shared files), logs the handoff in its thread, and returns its answer.")
            appendLine("- spawn_bot: args {name, role?, section?, instruction, initialMessage?}. Permanently creates a new specialist bot with its own ongoing thread, memory, files, and optional sidebar section.")
            appendLine("- run_helper: args {name, instruction, task}. Runs a short-lived ephemeral helper sub-agent INSIDE the current turn (no new thread) and returns its result.")
        }
    }.trim()

    fun extractToolCall(rawText: String): ToolCallRequest? {
        if (rawText.indexOf("<tool_call>", ignoreCase = true) < 0) return null
        val match = TOOL_CALL_REGEX.find(rawText) ?: return null
        val jsonText = match.groupValues.getOrNull(1)?.trim() ?: return null
        return runCatching {
            val root = JSONObject(jsonText)
            val toolName = root.optString("tool").trim().lowercase()
            if (toolName.isEmpty()) return@runCatching null
            val argsObj = root.optJSONObject("args")
            val argsMap = linkedMapOf<String, String>()
            if (argsObj != null) {
                val keys = argsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    argsMap[key] = argsObj.opt(key)?.toString().orEmpty()
                }
            }
            ToolCallRequest(tool = toolName, args = argsMap)
        }.getOrNull()
    }

    fun stripToolCallTags(rawText: String): String {
        val openIdx = rawText.indexOf("<tool_call>", ignoreCase = true)
        if (openIdx < 0) return rawText
        val sb = StringBuilder(rawText.length)
        var cursor = 0
        var nextOpen = openIdx
        while (nextOpen >= 0) {
            val closeIdx = rawText.indexOf("</tool_call>", nextOpen + 11, ignoreCase = true)
            if (closeIdx < 0) break
            if (nextOpen > cursor) {
                sb.append(rawText, cursor, nextOpen)
            }
            cursor = closeIdx + 12
            nextOpen = rawText.indexOf("<tool_call>", cursor, ignoreCase = true)
        }
        if (cursor == 0) return rawText
        if (cursor < rawText.length) {
            sb.append(rawText, cursor, rawText.length)
        }
        return sb.toString().trim()
    }

    fun formatToolResultForModel(result: ToolExecutionResult): String {
        val status = if (result.isSuccess) "ok" else "error"
        val header = buildString {
            append("<tool_result tool=\"${result.tool}\" status=\"$status\"")
            if (!result.helperBotName.isNullOrBlank()) append(" helper=\"${result.helperBotName}\"")
            append(">")
        }
        return "$header\n${result.output.take(10_000)}\n</tool_result>"
    }

    fun describeToolStart(request: ToolCallRequest): String = when (request.tool) {
        "run_command" -> "Running: ${request.args["command"].orEmpty().take(48)}"
        "run_script" -> "Running ${request.args["language"].orEmpty().ifBlank { "script" }} script…"
        "browse_url" -> "Browsing: ${request.args["url"].orEmpty().take(48)}"
        "read_file" -> "Reading ${request.args["path"].orEmpty()}"
        "write_file" -> "Writing ${request.args["path"].orEmpty()}"
        "delete_file" -> "Deleting ${request.args["path"].orEmpty()}"
        "list_files" -> "Listing files…"
        "search_files" -> "Searching files for \"${request.args["query"].orEmpty().take(32)}\""
        "save_memory" -> "Saving memory: ${request.args["key"].orEmpty()}"
        "delete_memory" -> "Removing memory: ${request.args["key"].orEmpty()}"
        "delegate_to_bot" -> "Delegating to ${request.args["bot"].orEmpty()}…"
        "spawn_bot" -> "Spawning bot: ${request.args["name"].orEmpty()}"
        "run_helper" -> "Running helper: ${request.args["name"].orEmpty()}"
        else -> "Running tool: ${request.tool}"
    }
}
