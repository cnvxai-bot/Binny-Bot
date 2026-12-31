package com.example.domain.model

import java.util.Locale

data class MentionRouteMatch(
    val targetBot: BotThread,
    val messageBody: String
)

enum class SlashCommandAction {
    INSERT_TEMPLATE,
    RUN_TRIAGE,
    OPEN_DESKTOP,
    CLEAR_THREAD
}

data class CustomSlashTemplate(
    val id: String,
    val command: String,
    val title: String,
    val description: String,
    val promptTemplate: String
)

data class SlashCommandItem(
    val command: String,
    val title: String,
    val description: String,
    val action: SlashCommandAction = SlashCommandAction.INSERT_TEMPLATE,
    val templatePrompt: String = "",
    val isCustom: Boolean = false,
    val isSkill: Boolean = false
)

object ChatCollaborationHelper {

    val BUILTIN_SLASH_COMMANDS: List<SlashCommandItem> = listOf(
        SlashCommandItem(
            command = "/review",
            title = "Structured Review",
            description = "Run AI summary, key findings, and specialist routing review",
            action = SlashCommandAction.RUN_TRIAGE
        ),
        SlashCommandItem(
            command = "/explain",
            title = "Explain Code",
            description = "Break down code clearly step by step with examples",
            templatePrompt = "Explain the following code step by step, including data flow, edge cases, and key design choices:\n\n"
        ),
        SlashCommandItem(
            command = "/refactor",
            title = "Refactor & Clean Up",
            description = "Simplify code, improve naming, and remove duplication",
            templatePrompt = "Refactor the code below for clarity, modularity, and maintainability while preserving its exact behavior:\n\n"
        ),
        SlashCommandItem(
            command = "/build",
            title = "Plan App Feature",
            description = "Turn an idea into a screen flow, data model, and build plan",
            templatePrompt = "Create a practical app-building plan for this feature covering UI screens, state/data model, edge cases, and implementation milestones:\n\nFeature: "
        ),
        SlashCommandItem(
            command = "/ui",
            title = "Jetpack Compose UI",
            description = "Draft a polished Material 3 Compose screen or component",
            templatePrompt = "Design and write a clean Material 3 Jetpack Compose component with accessible touch targets, light/dark theming, and smooth states for:\n\n"
        ),
        SlashCommandItem(
            command = "/debug",
            title = "Debug Issue",
            description = "Find the root cause of a bug, error log, or build failure",
            templatePrompt = "Diagnose the root cause and propose the minimal verified fix for this error or unexpected behavior:\n\n"
        ),
        SlashCommandItem(
            command = "/tests",
            title = "Write Unit Tests",
            description = "Generate focused unit tests covering happy path and edge cases",
            templatePrompt = "Write clean unit tests (covering happy path, boundary conditions, and error cases) for the following code:\n\n"
        ),
        SlashCommandItem(
            command = "/summarize",
            title = "Summarize Thread",
            description = "Condense the thread into a concise action checklist",
            templatePrompt = "Summarize the key points in this thread into a structured brief with: Summary, Decisions, Open Questions, and Recommended Next Steps."
        ),
        SlashCommandItem(
            command = "/desktop",
            title = "Open Bot Desktop",
            description = "Jump straight to terminal, scripts, files, and browser",
            action = SlashCommandAction.OPEN_DESKTOP
        ),
        SlashCommandItem(
            command = "/clear",
            title = "Clear Thread",
            description = "Clear all messages in the current chat thread",
            action = SlashCommandAction.CLEAR_THREAD
        )
    )

    fun toMentionHandle(title: String): String {
        val cleaned = title.trim()
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^A-Za-z0-9_\\-]"), "")
        return cleaned.ifBlank { "bot" }
    }

    /**
     * Returns the query after the trailing '@' token when actively typing a mention,
     * or null when no mention autocomplete should be shown.
     */
    fun findActiveMentionQuery(input: String): String? {
        if (input.isEmpty()) return null
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return null
        // Must be at start of string or preceded by whitespace
        if (lastAt > 0 && !input[lastAt - 1].isWhitespace()) return null
        val afterAt = input.substring(lastAt + 1)
        // Close popup once user types a space/newline after handle
        if (afterAt.any { it.isWhitespace() }) return null
        return afterAt
    }

    fun replaceActiveMentionToken(input: String, botTitle: String): String {
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return input
        val handle = toMentionHandle(botTitle)
        val prefix = input.substring(0, lastAt)
        return "$prefix@$handle "
    }

    fun filterMentionCandidates(
        query: String,
        threads: List<BotThread>,
        currentThreadId: String?
    ): List<BotThread> {
        val q = query.trim().lowercase(Locale.ROOT)
        return threads
            .filter { it.id != currentThreadId }
            .filter { bot ->
                if (q.isEmpty()) return@filter true
                val handle = toMentionHandle(bot.title).lowercase(Locale.ROOT)
                val compact = bot.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
                val qCompact = q.replace(Regex("[^a-z0-9]"), "")
                bot.title.lowercase(Locale.ROOT).contains(q) ||
                    handle.contains(q) ||
                    bot.roleLabel.lowercase(Locale.ROOT).contains(q) ||
                    (qCompact.isNotEmpty() && compact.contains(qCompact))
            }
            .take(6)
    }

    /**
     * Detects a leading '@BotName message...' route to another bot.
     * Supports exact title, underscore handle, or compacted alphanumeric handle.
     */
    fun parseLeadingMention(
        rawText: String,
        threads: List<BotThread>,
        currentThreadId: String?
    ): MentionRouteMatch? {
        val trimmed = rawText.trim()
        if (!trimmed.startsWith("@") || trimmed.length < 2) return null

        val withoutAt = trimmed.substring(1)
        val candidates = threads
            .filter { it.id != currentThreadId }
            .sortedByDescending { it.title.length }

        // 1. Exact full title prefix match (handles titles with spaces)
        for (bot in candidates) {
            val title = bot.title.trim()
            if (title.isNotEmpty() && withoutAt.startsWith(title, ignoreCase = true)) {
                val remainder = withoutAt.substring(title.length)
                if (remainder.isEmpty() || remainder.first().isWhitespace() || remainder.first() == ':' || remainder.first() == ',') {
                    val cleanedBody = remainder.trimStart(' ', '\t', ':', ',', '\n').trim()
                    if (cleanedBody.isNotEmpty()) {
                        return MentionRouteMatch(bot, cleanedBody)
                    }
                }
            }
        }

        // 2. First token match against handle / compacted title
        val splitIndex = withoutAt.indexOfFirst { it.isWhitespace() || it == ':' || it == ',' }
        if (splitIndex <= 0) return null
        val token = withoutAt.substring(0, splitIndex).trim()
        val body = withoutAt.substring(splitIndex).trimStart(' ', '\t', ':', ',', '\n').trim()
        if (token.isEmpty() || body.isEmpty()) return null

        val tokenLower = token.lowercase(Locale.ROOT)
        val tokenCompact = tokenLower.replace(Regex("[^a-z0-9]"), "")

        val matched = candidates.firstOrNull { bot ->
            val handle = toMentionHandle(bot.title).lowercase(Locale.ROOT)
            val compact = bot.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            handle == tokenLower || (tokenCompact.isNotEmpty() && compact == tokenCompact)
        } ?: candidates.firstOrNull { bot ->
            val handle = toMentionHandle(bot.title).lowercase(Locale.ROOT)
            tokenLower.length >= 3 && handle.startsWith(tokenLower)
        }

        return matched?.let { MentionRouteMatch(it, body) }
    }

    /**
     * Returns the query after a leading '/' while typing a slash command,
     * or null when the slash command picker should stay hidden.
     */
    fun findActiveSlashQuery(input: String): String? {
        if (!input.startsWith("/")) return null
        val afterSlash = input.substring(1)
        if (afterSlash.any { it.isWhitespace() }) return null
        return afterSlash
    }

    fun normalizeSlashCommand(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("/")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_:-]+"), "-")
            .trim('-')
        return "/" + cleaned.ifBlank { "custom" }
    }

    fun buildAllSlashCommands(
        customTemplates: List<CustomSlashTemplate> = emptyList(),
        botSkills: List<BotMemory> = emptyList()
    ): List<SlashCommandItem> {
        val customItems = customTemplates.map { tpl ->
            SlashCommandItem(
                command = normalizeSlashCommand(tpl.command),
                title = tpl.title.ifBlank { tpl.command.removePrefix("/") },
                description = tpl.description.ifBlank { "Custom prompt template" },
                action = SlashCommandAction.INSERT_TEMPLATE,
                templatePrompt = tpl.promptTemplate,
                isCustom = true
            )
        }
        val skillItems = botSkills
            .filter { it.category.equals("skill", ignoreCase = true) }
            .map { skill ->
                val slug = MarkdownParser.toSkillSlug(skill.key)
                SlashCommandItem(
                    command = "/skill:$slug",
                    title = skill.key,
                    description = skill.value.take(96),
                    action = SlashCommandAction.INSERT_TEMPLATE,
                    templatePrompt = "Apply saved skill \"${skill.key}\" (${skill.value}):\n\n",
                    isSkill = true
                )
            }
        return (customItems + skillItems + BUILTIN_SLASH_COMMANDS)
            .distinctBy { it.command.lowercase(Locale.ROOT) }
    }

    fun matchSlashCommands(
        query: String,
        customTemplates: List<CustomSlashTemplate> = emptyList(),
        botSkills: List<BotMemory> = emptyList()
    ): List<SlashCommandItem> {
        val all = buildAllSlashCommands(customTemplates, botSkills)
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return all
        return all.filter { item ->
            item.command.removePrefix("/").contains(q) ||
                item.title.lowercase(Locale.ROOT).contains(q) ||
                item.description.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun findExactSlashCommand(
        rawInput: String,
        customTemplates: List<CustomSlashTemplate> = emptyList(),
        botSkills: List<BotMemory> = emptyList()
    ): SlashCommandItem? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("/")) return null
        val firstToken = trimmed.substringBefore(' ').substringBefore('\n').lowercase(Locale.ROOT)
        return buildAllSlashCommands(customTemplates, botSkills)
            .firstOrNull { it.command.equals(firstToken, ignoreCase = true) }
    }

    fun buildForwardPrompt(
        sourceBotName: String,
        originalContent: String,
        note: String
    ): String = buildString {
        appendLine("Forwarded reply from $sourceBotName:")
        appendLine("---")
        appendLine(originalContent.trim())
        appendLine("---")
        if (note.isNotBlank()) {
            appendLine()
            append(note.trim())
        } else {
            append("Please review this forwarded output and continue from your specialty.")
        }
    }.trim()
}
