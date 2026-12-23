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

object MessageThinkingHelper {
    private val CLOSED_THINK_REGEX = Regex(
        pattern = "<think>(.*?)</think>",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val OPEN_THINK_REGEX = Regex(
        pattern = "<think>(.*)$",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun extractThinkingFromRaw(raw: String): ParsedModelReply {
        if (raw.isEmpty()) {
            return ParsedModelReply(visibleContent = "", thinkingText = null)
        }
        val thoughts = mutableListOf<String>()
        var withoutClosed = CLOSED_THINK_REGEX.replace(raw) { match ->
            val block = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (block.isNotEmpty()) {
                thoughts.add(block)
            }
            ""
        }

        var insideUnclosed = false
        val openMatch = OPEN_THINK_REGEX.find(withoutClosed)
        if (openMatch != null) {
            insideUnclosed = true
            val partialThought = openMatch.groupValues.getOrNull(1)?.trim().orEmpty()
            if (partialThought.isNotEmpty()) {
                thoughts.add(partialThought)
            }
            withoutClosed = withoutClosed.removeRange(openMatch.range)
        }

        val visible = withoutClosed.trim()
        val combinedThinking = thoughts.joinToString("\n\n").trim().takeIf { it.isNotEmpty() }
        return ParsedModelReply(
            visibleContent = visible,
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
