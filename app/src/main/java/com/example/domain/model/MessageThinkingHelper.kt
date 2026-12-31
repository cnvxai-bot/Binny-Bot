package com.example.domain.model

const val THINK_ACTION_PREFIX = "THINK:"

enum class BotReplyTransformMode(val statusLabel: String) {
    ENHANCE("Enhancing reply…"),
    PLAN("Generating step-by-step plan…"),
    REGENERATE("Regenerating reply…"),
    REFINE("Refining reply…"),
    REPHRASE("Rephrasing reply…"),
    EXPLAIN_REASONING("Analyzing reasoning…")
}

data class ParsedModelReply(
    val visibleContent: String,
    val thinkingText: String?,
    val isInsideUnclosedThink: Boolean = false
)

/**
 * Single-pass index-based extractor for <think>...</think> reasoning blocks.
 * Fast-paths straight to a single indexOf when no think tag is present.
 */
object MessageThinkingHelper {
    private const val OPEN_TAG = "<think>"
    private const val CLOSE_TAG = "</think>"

    fun extractThinkingFromRaw(raw: String): ParsedModelReply {
        if (raw.isEmpty()) {
            return ParsedModelReply(visibleContent = "", thinkingText = null)
        }
        val firstOpen = raw.indexOf(OPEN_TAG, ignoreCase = true)
        if (firstOpen < 0) {
            return ParsedModelReply(visibleContent = raw.trim(), thinkingText = null)
        }

        val visible = StringBuilder(raw.length)
        var thoughts: MutableList<String>? = null
        var insideUnclosed = false
        var cursor = 0
        var openIdx = firstOpen

        while (openIdx >= 0) {
            if (openIdx > cursor) {
                visible.append(raw, cursor, openIdx)
            }
            val contentStart = openIdx + OPEN_TAG.length
            val closeIdx = raw.indexOf(CLOSE_TAG, contentStart, ignoreCase = true)
            if (closeIdx < 0) {
                insideUnclosed = true
                val partialThought = raw.substring(contentStart).trim()
                if (partialThought.isNotEmpty()) {
                    val list = thoughts ?: ArrayList<String>(1).also { thoughts = it }
                    list.add(partialThought)
                }
                cursor = raw.length
                break
            }
            val block = raw.substring(contentStart, closeIdx).trim()
            if (block.isNotEmpty()) {
                val list = thoughts ?: ArrayList<String>(1).also { thoughts = it }
                list.add(block)
            }
            cursor = closeIdx + CLOSE_TAG.length
            openIdx = raw.indexOf(OPEN_TAG, cursor, ignoreCase = true)
        }

        if (cursor < raw.length) {
            visible.append(raw, cursor, raw.length)
        }

        val combinedThinking = thoughts?.joinToString("\n\n")?.trim()?.takeIf { it.isNotEmpty() }
        return ParsedModelReply(
            visibleContent = visible.toString().trim(),
            thinkingText = combinedThinking,
            isInsideUnclosedThink = insideUnclosed
        )
    }

    fun encodeThinkingAction(thinking: String?): String? {
        val cleaned = thinking?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return "$THINK_ACTION_PREFIX$cleaned"
    }

    fun decodeThinkingAction(actionLabel: String?): String? {
        if (actionLabel.isNullOrBlank()) return null
        if (!actionLabel.startsWith(THINK_ACTION_PREFIX)) return null
        return actionLabel.removePrefix(THINK_ACTION_PREFIX).trim().takeIf { it.isNotEmpty() }
    }
}
