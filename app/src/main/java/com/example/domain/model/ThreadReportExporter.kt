package com.example.domain.model

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportFormat(val extension: String, val mimeType: String, val label: String) {
    MARKDOWN("md", "text/markdown", "Markdown"),
    JSON("json", "application/json", "JSON")
}

data class ExportedReport(
    val relativeSharedPath: String,
    val title: String,
    val content: String,
    val format: ReportFormat
)

object ThreadReportExporter {

    fun buildFileName(botTitle: String, format: ReportFormat, nowMillis: Long = System.currentTimeMillis()): String {
        val slug = botTitle.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(28)
            .ifBlank { "session" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(nowMillis))
        return "reports/$slug-$stamp.${format.extension}"
    }

    fun formatMarkdown(
        thread: BotThread,
        engineLabel: String,
        messages: List<ChatMessage>,
        memories: List<BotMemory>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String = buildString {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(exportedAtMillis))
        appendLine("# OpenCode Bot Session Report — ${thread.title}")
        appendLine()
        appendLine("- **Role:** ${thread.roleLabel}")
        appendLine("- **Engine:** $engineLabel")
        appendLine("- **Exported:** $dateStr")
        appendLine("- **Messages:** ${messages.size}")
        appendLine()

        if (memories.isNotEmpty()) {
            appendLine("## Saved Memories & Skills")
            memories.forEach { mem ->
                appendLine("- **[${mem.category}] ${mem.key}:** ${mem.value}")
            }
            appendLine()
        }

        appendLine("## Transcript")
        appendLine()
        if (messages.isEmpty()) {
            appendLine("_(No messages recorded)_")
        } else {
            messages.forEach { msg ->
                appendLine("### ${msg.senderName} (${msg.senderType.name})")
                appendLine()
                appendLine(msg.content.trim())
                val thinking = MessageThinkingHelper.decodeThinkingAction(msg.actionLabel)
                if (!thinking.isNullOrBlank()) {
                    appendLine()
                    appendLine("<details><summary>Model Thinking</summary>")
                    appendLine()
                    appendLine(thinking)
                    appendLine()
                    appendLine("</details>")
                }
                appendLine()
                appendLine("---")
                appendLine()
            }
        }
    }.trim()

    fun formatJson(
        thread: BotThread,
        engineLabel: String,
        messages: List<ChatMessage>,
        memories: List<BotMemory>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", "OpenCode Bot")
            put("exportedAtMillis", exportedAtMillis)
            put("bot", JSONObject().apply {
                put("id", thread.id)
                put("title", thread.title)
                put("role", thread.roleLabel)
                put("engine", engineLabel)
            })
            put("memories", JSONArray().apply {
                memories.forEach { m ->
                    put(JSONObject().apply {
                        put("category", m.category)
                        put("key", m.key)
                        put("value", m.value)
                    })
                }
            })
            put("messages", JSONArray().apply {
                messages.forEach { msg ->
                    put(JSONObject().apply {
                        put("id", msg.id)
                        put("sender", msg.senderName)
                        put("type", msg.senderType.name)
                        put("content", msg.content)
                        val thinking = MessageThinkingHelper.decodeThinkingAction(msg.actionLabel)
                        if (!thinking.isNullOrBlank()) put("thinking", thinking)
                        put("createdAt", msg.createdAt)
                    })
                }
            })
        }
        return root.toString(2)
    }
}
