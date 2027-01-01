package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.RemoteComputerConfig
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.ToolApprovalPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.workspacePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "binnylab_prefs"
)

data class WorkspacePreferences(
    val activeThreadId: String = "app-studio",
    val isFocusMode: Boolean = false,
    val preferredModelTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    val activeOpenAiEndpointId: String? = null,
    val mutedBotIds: Set<String> = emptySet(),
    val flatBotIds: Set<String> = emptySet(),
    val customSections: Set<String> = emptySet(),
    val expandedSections: Set<String> = emptySet(),
    val botSectionAssignments: Map<String, String> = emptyMap(),
    val botEndpointAssignments: Map<String, String> = emptyMap(),
    val sectionWorkflows: Map<String, SectionWorkflow> = emptyMap(),
    val customSlashTemplates: List<CustomSlashTemplate> = emptyList(),
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val autoScrollStreaming: Boolean = true,
    val botAgentKinds: Map<String, CodingAgentKind> = emptyMap(),
    val botWorkspaceFolders: Map<String, String> = emptyMap(),
    val botApprovalPolicies: Map<String, ToolApprovalPolicy> = emptyMap(),
    val groupMemberIdsByThread: Map<String, List<String>> = emptyMap(),
    val remoteComputerConfig: RemoteComputerConfig = RemoteComputerConfig(),
    val agentProfiles: Map<CodingAgentKind, AgentProfileConfig> = emptyMap(),
    val botCustomAvatarPaths: Map<String, String> = emptyMap(),
    val sandboxEnvVars: Map<String, String> = emptyMap()
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ACTIVE_THREAD_ID = stringPreferencesKey("active_thread_id")
        val IS_FOCUS_MODE = booleanPreferencesKey("is_focus_mode")
        val MODEL_TIER = stringPreferencesKey("preferred_model_tier")
        val ACTIVE_OPENAI_ENDPOINT_ID = stringPreferencesKey("active_openai_endpoint_id")
        val MUTED_BOT_IDS = stringSetPreferencesKey("muted_bot_ids")
        val FLAT_BOT_IDS = stringSetPreferencesKey("flat_bot_ids")
        val CUSTOM_SECTIONS = stringSetPreferencesKey("custom_sidebar_sections")
        val EXPANDED_SECTIONS = stringSetPreferencesKey("expanded_sidebar_sections")
        val BOT_SECTION_ASSIGNMENTS = stringPreferencesKey("bot_section_assignments")
        val BOT_ENDPOINT_ASSIGNMENTS = stringPreferencesKey("bot_endpoint_assignments")
        val SECTION_WORKFLOWS = stringPreferencesKey("section_workflows")
        val CUSTOM_SLASH_TEMPLATES = stringPreferencesKey("custom_slash_templates")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val AUTO_SCROLL_STREAMING = booleanPreferencesKey("auto_scroll_streaming")
        val BOT_AGENT_KINDS = stringPreferencesKey("bot_agent_kinds")
        val BOT_WORKSPACE_FOLDERS = stringPreferencesKey("bot_workspace_folders")
        val BOT_APPROVAL_POLICIES = stringPreferencesKey("bot_approval_policies")
        val GROUP_MEMBER_IDS = stringPreferencesKey("group_member_ids_by_thread")
        val REMOTE_HOST_URL = stringPreferencesKey("remote_host_url")
        val REMOTE_HOST_LABEL = stringPreferencesKey("remote_host_label")
        val REMOTE_ALLOW_LAN = booleanPreferencesKey("remote_allow_lan")
        val REMOTE_POLL_MS = stringPreferencesKey("remote_poll_ms")
        val AGENT_PROFILES = stringPreferencesKey("coding_agent_profiles")
        val BOT_CUSTOM_AVATAR_PATHS = stringPreferencesKey("bot_custom_avatar_paths")
        val SANDBOX_ENV_VARS = stringPreferencesKey("sandbox_env_vars")
    }

    val preferences: Flow<WorkspacePreferences> = context.workspacePrefsDataStore.data.map { prefs ->
        val tierName = prefs[Keys.MODEL_TIER] ?: GeminiModelTier.HYDROGEN_BALANCED.name
        val tier = runCatching { GeminiModelTier.valueOf(tierName) }
            .getOrDefault(GeminiModelTier.HYDROGEN_BALANCED)
        val rawGroupMembers = decodeStringLists(prefs[Keys.GROUP_MEMBER_IDS])
        val seededGroups = if ("app-studio" !in rawGroupMembers) {
            rawGroupMembers + ("app-studio" to listOf("assistant", "chief", "code-architect", "prompt-builder"))
        } else {
            rawGroupMembers
        }
        WorkspacePreferences(
            activeThreadId = prefs[Keys.ACTIVE_THREAD_ID] ?: "app-studio",
            isFocusMode = prefs[Keys.IS_FOCUS_MODE] ?: false,
            preferredModelTier = tier,
            activeOpenAiEndpointId = prefs[Keys.ACTIVE_OPENAI_ENDPOINT_ID]?.takeIf { it.isNotBlank() },
            mutedBotIds = prefs[Keys.MUTED_BOT_IDS] ?: emptySet(),
            flatBotIds = prefs[Keys.FLAT_BOT_IDS] ?: emptySet(),
            customSections = prefs[Keys.CUSTOM_SECTIONS] ?: emptySet(),
            expandedSections = prefs[Keys.EXPANDED_SECTIONS] ?: emptySet(),
            botSectionAssignments = decodeAssignments(prefs[Keys.BOT_SECTION_ASSIGNMENTS]),
            botEndpointAssignments = decodeAssignments(prefs[Keys.BOT_ENDPOINT_ASSIGNMENTS]),
            sectionWorkflows = decodeWorkflows(prefs[Keys.SECTION_WORKFLOWS]),
            customSlashTemplates = decodeCustomTemplates(prefs[Keys.CUSTOM_SLASH_TEMPLATES]),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            autoScrollStreaming = prefs[Keys.AUTO_SCROLL_STREAMING] ?: true,
            botAgentKinds = decodeEnumAssignments(prefs[Keys.BOT_AGENT_KINDS], CodingAgentKind::class.java),
            botWorkspaceFolders = decodeAssignments(prefs[Keys.BOT_WORKSPACE_FOLDERS]),
            botApprovalPolicies = decodeEnumAssignments(prefs[Keys.BOT_APPROVAL_POLICIES], ToolApprovalPolicy::class.java),
            groupMemberIdsByThread = seededGroups,
            remoteComputerConfig = RemoteComputerConfig(
                hostUrl = prefs[Keys.REMOTE_HOST_URL].orEmpty(),
                label = prefs[Keys.REMOTE_HOST_LABEL].orEmpty().ifBlank { "My Workstation" },
                allowInsecureLan = prefs[Keys.REMOTE_ALLOW_LAN] ?: false,
                pollIntervalMs = prefs[Keys.REMOTE_POLL_MS]?.toIntOrNull()?.coerceIn(400, 10_000) ?: 1200
            ),
            agentProfiles = decodeAgentProfiles(prefs[Keys.AGENT_PROFILES]),
            botCustomAvatarPaths = decodeAssignments(prefs[Keys.BOT_CUSTOM_AVATAR_PATHS]),
            sandboxEnvVars = decodeAssignments(prefs[Keys.SANDBOX_ENV_VARS])
        )
    }

    suspend fun setActiveThreadId(threadId: String) {
        context.workspacePrefsDataStore.edit { it[Keys.ACTIVE_THREAD_ID] = threadId }
    }

    suspend fun setFocusMode(enabled: Boolean) {
        context.workspacePrefsDataStore.edit { it[Keys.IS_FOCUS_MODE] = enabled }
    }

    suspend fun setPreferredModelTier(tier: GeminiModelTier) {
        context.workspacePrefsDataStore.edit {
            it[Keys.MODEL_TIER] = tier.name
            it.remove(Keys.ACTIVE_OPENAI_ENDPOINT_ID)
        }
    }

    suspend fun setActiveOpenAiEndpointId(endpointId: String?) {
        context.workspacePrefsDataStore.edit {
            if (endpointId.isNullOrBlank()) {
                it.remove(Keys.ACTIVE_OPENAI_ENDPOINT_ID)
            } else {
                it[Keys.ACTIVE_OPENAI_ENDPOINT_ID] = endpointId
            }
        }
    }

    suspend fun setBotNotificationsEnabled(threadId: String, enabled: Boolean) {
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.MUTED_BOT_IDS]?.toMutableSet() ?: mutableSetOf()
            if (enabled) {
                current.remove(threadId)
            } else {
                current.add(threadId)
            }
            prefs[Keys.MUTED_BOT_IDS] = current
        }
    }

    suspend fun setBotAvatarStyle(threadId: String, style: BotAvatarStyle) {
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.FLAT_BOT_IDS]?.toMutableSet() ?: mutableSetOf()
            if (style == BotAvatarStyle.FLAT) {
                current.add(threadId)
            } else {
                current.remove(threadId)
            }
            prefs[Keys.FLAT_BOT_IDS] = current
        }
    }

    suspend fun setBotSectionAssignment(threadId: String, sectionName: String?) {
        val cleaned = sectionName?.trim()?.takeIf { it.isNotEmpty() }
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_SECTION_ASSIGNMENTS]).toMutableMap()
            if (cleaned == null) {
                map.remove(threadId)
            } else {
                map[threadId] = cleaned
            }
            prefs[Keys.BOT_SECTION_ASSIGNMENTS] = encodeAssignments(map)
        }
    }

    suspend fun addCustomSection(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            current.add(cleaned)
            prefs[Keys.CUSTOM_SECTIONS] = current
        }
    }

    suspend fun deleteCustomSection(name: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            current.remove(name)
            prefs[Keys.CUSTOM_SECTIONS] = current

            val expanded = prefs[Keys.EXPANDED_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            expanded.remove(name)
            prefs[Keys.EXPANDED_SECTIONS] = expanded

            val map = decodeAssignments(prefs[Keys.BOT_SECTION_ASSIGNMENTS]).toMutableMap()
            val updated = map.filterValues { it != name }
            prefs[Keys.BOT_SECTION_ASSIGNMENTS] = encodeAssignments(updated)
        }
    }

    suspend fun setBotEndpointAssignment(threadId: String, endpointId: String?) {
        val cleaned = endpointId?.trim()?.takeIf { it.isNotEmpty() }
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_ENDPOINT_ASSIGNMENTS]).toMutableMap()
            if (cleaned == null) {
                map.remove(threadId)
            } else {
                map[threadId] = cleaned
            }
            prefs[Keys.BOT_ENDPOINT_ASSIGNMENTS] = encodeAssignments(map)
        }
    }

    suspend fun clearEndpointReferences(endpointId: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val botMap = decodeAssignments(prefs[Keys.BOT_ENDPOINT_ASSIGNMENTS])
                .filterValues { it != endpointId }
            prefs[Keys.BOT_ENDPOINT_ASSIGNMENTS] = encodeAssignments(botMap)

            val wfMap = decodeWorkflows(prefs[Keys.SECTION_WORKFLOWS]).mapValues { (_, wf) ->
                if (wf.defaultEndpointId == endpointId) wf.copy(defaultEndpointId = null) else wf
            }
            prefs[Keys.SECTION_WORKFLOWS] = encodeWorkflows(wfMap)
        }
    }

    suspend fun upsertSectionWorkflow(workflow: SectionWorkflow) {
        val cleanedName = workflow.sectionName.trim()
        if (cleanedName.isEmpty()) return
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeWorkflows(prefs[Keys.SECTION_WORKFLOWS]).toMutableMap()
            map[cleanedName] = workflow.copy(
                sectionName = cleanedName,
                description = workflow.description.trim(),
                workflowInstruction = workflow.workflowInstruction.trim(),
                defaultEndpointId = workflow.defaultEndpointId?.trim()?.takeIf { it.isNotEmpty() },
                pipelineBotIds = workflow.pipelineBotIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                handoffPromptTemplate = workflow.handoffPromptTemplate.trim()
            )
            prefs[Keys.SECTION_WORKFLOWS] = encodeWorkflows(map)
        }
    }

    suspend fun deleteSectionWorkflow(sectionName: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeWorkflows(prefs[Keys.SECTION_WORKFLOWS]).toMutableMap()
            map.remove(sectionName)
            prefs[Keys.SECTION_WORKFLOWS] = encodeWorkflows(map)
        }
    }

    suspend fun renameCustomSection(oldName: String, newName: String) {
        val cleanedOld = oldName.trim()
        val cleanedNew = newName.trim()
        if (cleanedOld.isEmpty() || cleanedNew.isEmpty() || cleanedOld == cleanedNew) return
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            if (current.remove(cleanedOld)) {
                current.add(cleanedNew)
                prefs[Keys.CUSTOM_SECTIONS] = current
            }

            val expanded = prefs[Keys.EXPANDED_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            if (expanded.remove(cleanedOld)) {
                expanded.add(cleanedNew)
                prefs[Keys.EXPANDED_SECTIONS] = expanded
            }

            val assignments = decodeAssignments(prefs[Keys.BOT_SECTION_ASSIGNMENTS]).mapValues { (_, v) ->
                if (v == cleanedOld) cleanedNew else v
            }
            prefs[Keys.BOT_SECTION_ASSIGNMENTS] = encodeAssignments(assignments)

            val workflows = decodeWorkflows(prefs[Keys.SECTION_WORKFLOWS]).toMutableMap()
            val moved = workflows.remove(cleanedOld)
            if (moved != null) {
                workflows[cleanedNew] = moved.copy(sectionName = cleanedNew)
            }
            prefs[Keys.SECTION_WORKFLOWS] = encodeWorkflows(workflows)
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.workspacePrefsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.workspacePrefsDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setAutoScrollStreaming(enabled: Boolean) {
        context.workspacePrefsDataStore.edit { it[Keys.AUTO_SCROLL_STREAMING] = enabled }
    }

    suspend fun toggleSectionExpanded(name: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.EXPANDED_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(name)) {
                current.remove(name)
            }
            prefs[Keys.EXPANDED_SECTIONS] = current
        }
    }

    suspend fun upsertCustomSlashTemplate(template: CustomSlashTemplate) {
        val cleaned = template.copy(
            command = ChatCollaborationHelper.normalizeSlashCommand(template.command),
            title = template.title.trim(),
            description = template.description.trim(),
            promptTemplate = template.promptTemplate.trim()
        )
        if (cleaned.promptTemplate.isEmpty()) return
        context.workspacePrefsDataStore.edit { prefs ->
            val current = decodeCustomTemplates(prefs[Keys.CUSTOM_SLASH_TEMPLATES]).toMutableList()
            val idx = current.indexOfFirst { it.id == cleaned.id }
            if (idx >= 0) {
                current[idx] = cleaned
            } else {
                current.add(0, cleaned)
            }
            prefs[Keys.CUSTOM_SLASH_TEMPLATES] = encodeCustomTemplates(current)
        }
    }

    suspend fun deleteCustomSlashTemplate(templateId: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val updated = decodeCustomTemplates(prefs[Keys.CUSTOM_SLASH_TEMPLATES])
                .filterNot { it.id == templateId }
            prefs[Keys.CUSTOM_SLASH_TEMPLATES] = encodeCustomTemplates(updated)
        }
    }

    suspend fun setBotAgentKind(threadId: String, kind: CodingAgentKind) {
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_AGENT_KINDS]).toMutableMap()
            map[threadId] = kind.name
            prefs[Keys.BOT_AGENT_KINDS] = encodeAssignments(map)
        }
    }

    suspend fun setBotWorkspaceFolder(threadId: String, folderSlug: String?) {
        val cleaned = folderSlug?.trim()
            ?.lowercase()
            ?.replace(Regex("[^a-z0-9_-]+"), "-")
            ?.trim('-')
            ?.takeIf { it.isNotEmpty() }
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_WORKSPACE_FOLDERS]).toMutableMap()
            if (cleaned == null) {
                map.remove(threadId)
            } else {
                map[threadId] = cleaned
            }
            prefs[Keys.BOT_WORKSPACE_FOLDERS] = encodeAssignments(map)
        }
    }

    suspend fun setBotApprovalPolicy(threadId: String, policy: ToolApprovalPolicy) {
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_APPROVAL_POLICIES]).toMutableMap()
            map[threadId] = policy.name
            prefs[Keys.BOT_APPROVAL_POLICIES] = encodeAssignments(map)
        }
    }

    suspend fun setGroupMemberIds(groupThreadId: String, memberIds: List<String>) {
        val cleaned = memberIds.map { it.trim() }.filter { it.isNotEmpty() && it != groupThreadId }.distinct()
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeStringLists(prefs[Keys.GROUP_MEMBER_IDS]).toMutableMap()
            map[groupThreadId] = cleaned
            prefs[Keys.GROUP_MEMBER_IDS] = encodeStringLists(map)
        }
    }

    suspend fun saveRemoteComputerConfig(
        hostUrl: String,
        label: String,
        allowInsecureLan: Boolean,
        pollIntervalMs: Int = 1200
    ) {
        context.workspacePrefsDataStore.edit { prefs ->
            prefs[Keys.REMOTE_HOST_URL] = hostUrl.trim()
            prefs[Keys.REMOTE_HOST_LABEL] = label.trim().ifBlank { "My Workstation" }
            prefs[Keys.REMOTE_ALLOW_LAN] = allowInsecureLan
            prefs[Keys.REMOTE_POLL_MS] = pollIntervalMs.coerceIn(400, 10_000).toString()
        }
    }

    suspend fun saveAgentProfile(profile: AgentProfileConfig) {
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAgentProfiles(prefs[Keys.AGENT_PROFILES]).toMutableMap()
            map[profile.kind] = profile.copy(
                displayName = profile.displayName.trim().ifBlank { profile.kind.displayName },
                roleLabel = profile.roleLabel.trim().ifBlank { profile.kind.defaultProfile().roleLabel },
                systemPrompt = profile.systemPrompt.trim(),
                defaultModel = profile.defaultModel.trim().ifBlank { profile.kind.suggestedModel },
                defaultBaseUrl = profile.defaultBaseUrl.trim().ifBlank { profile.kind.suggestedBaseUrl },
                customAvatarPath = profile.customAvatarPath?.trim()?.takeIf { it.isNotEmpty() }
            )
            prefs[Keys.AGENT_PROFILES] = encodeAgentProfiles(map)
        }
    }

    suspend fun resetAgentProfile(kind: CodingAgentKind) {
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAgentProfiles(prefs[Keys.AGENT_PROFILES]).toMutableMap()
            map.remove(kind)
            prefs[Keys.AGENT_PROFILES] = encodeAgentProfiles(map)
        }
    }

    suspend fun setBotCustomAvatarPath(threadId: String, path: String?) {
        val cleaned = path?.trim()?.takeIf { it.isNotEmpty() }
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.BOT_CUSTOM_AVATAR_PATHS]).toMutableMap()
            if (cleaned == null) {
                map.remove(threadId)
            } else {
                map[threadId] = cleaned
            }
            prefs[Keys.BOT_CUSTOM_AVATAR_PATHS] = encodeAssignments(map)
        }
    }

    suspend fun setSandboxEnvVar(key: String, value: String) {
        val cleanedKey = key.trim()
        if (cleanedKey.isEmpty()) return
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.SANDBOX_ENV_VARS]).toMutableMap()
            map[cleanedKey] = value
            prefs[Keys.SANDBOX_ENV_VARS] = encodeAssignments(map)
        }
    }

    suspend fun removeSandboxEnvVar(key: String) {
        val cleanedKey = key.trim()
        if (cleanedKey.isEmpty()) return
        context.workspacePrefsDataStore.edit { prefs ->
            val map = decodeAssignments(prefs[Keys.SANDBOX_ENV_VARS]).toMutableMap()
            map.remove(cleanedKey)
            prefs[Keys.SANDBOX_ENV_VARS] = encodeAssignments(map)
        }
    }

    suspend fun setSandboxEnvVars(vars: Map<String, String>) {
        val cleaned = linkedMapOf<String, String>()
        vars.forEach { (k, v) ->
            val trimmedKey = k.trim()
            if (trimmedKey.isNotEmpty()) {
                cleaned[trimmedKey] = v
            }
        }
        context.workspacePrefsDataStore.edit { prefs ->
            prefs[Keys.SANDBOX_ENV_VARS] = encodeAssignments(cleaned)
        }
    }

    companion object {
        fun decodeAssignments(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                val map = linkedMapOf<String, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key).trim()
                    if (key.isNotBlank() && value.isNotBlank()) {
                        map[key] = value
                    }
                }
                map.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeAssignments(map: Map<String, String>): String {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            return obj.toString()
        }

        fun <E : Enum<E>> decodeEnumAssignments(raw: String?, enumClass: Class<E>): Map<String, E> {
            val strMap = decodeAssignments(raw)
            if (strMap.isEmpty()) return emptyMap()
            val out = linkedMapOf<String, E>()
            val constants = enumClass.enumConstants ?: return emptyMap()
            for ((k, v) in strMap) {
                constants.firstOrNull { it.name == v }?.let { out[k] = it }
            }
            return out.toMap()
        }

        fun decodeStringLists(raw: String?): Map<String, List<String>> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                val map = linkedMapOf<String, List<String>>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = obj.optJSONArray(key) ?: continue
                    val items = buildList {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                    if (key.isNotBlank()) {
                        map[key] = items
                    }
                }
                map.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeStringLists(map: Map<String, List<String>>): String {
            val obj = JSONObject()
            map.forEach { (key, list) ->
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                obj.put(key, arr)
            }
            return obj.toString()
        }

        fun decodeWorkflows(raw: String?): Map<String, SectionWorkflow> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val root = JSONObject(raw)
                val map = linkedMapOf<String, SectionWorkflow>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = root.optJSONObject(key) ?: continue
                    val sectionName = item.optString("sectionName").ifBlank { key }.trim()
                    if (sectionName.isEmpty()) continue
                    val pipelineArr = item.optJSONArray("pipelineBotIds")
                    val pipelineIds = buildList {
                        if (pipelineArr != null) {
                            for (i in 0 until pipelineArr.length()) {
                                val id = pipelineArr.optString(i).trim()
                                if (id.isNotEmpty()) add(id)
                            }
                        }
                    }.distinct()
                    map[sectionName] = SectionWorkflow(
                        sectionName = sectionName,
                        description = item.optString("description").trim(),
                        workflowInstruction = item.optString("workflowInstruction").trim(),
                        defaultEndpointId = item.optString("defaultEndpointId").trim().takeIf { it.isNotEmpty() },
                        pipelineBotIds = pipelineIds,
                        handoffPromptTemplate = item.optString("handoffPromptTemplate").trim()
                    )
                }
                map.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeWorkflows(map: Map<String, SectionWorkflow>): String {
            val root = JSONObject()
            map.forEach { (key, wf) ->
                val obj = JSONObject()
                obj.put("sectionName", wf.sectionName)
                obj.put("description", wf.description)
                obj.put("workflowInstruction", wf.workflowInstruction)
                if (!wf.defaultEndpointId.isNullOrBlank()) {
                    obj.put("defaultEndpointId", wf.defaultEndpointId)
                }
                if (wf.pipelineBotIds.isNotEmpty()) {
                    val arr = JSONArray()
                    wf.pipelineBotIds.forEach { arr.put(it) }
                    obj.put("pipelineBotIds", arr)
                }
                if (wf.handoffPromptTemplate.isNotBlank()) {
                    obj.put("handoffPromptTemplate", wf.handoffPromptTemplate)
                }
                root.put(key, obj)
            }
            return root.toString()
        }

        fun decodeCustomTemplates(raw: String?): List<CustomSlashTemplate> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val command = obj.optString("command").trim()
                        val prompt = obj.optString("promptTemplate").trim()
                        if (id.isEmpty() || command.isEmpty() || prompt.isEmpty()) continue
                        add(
                            CustomSlashTemplate(
                                id = id,
                                command = ChatCollaborationHelper.normalizeSlashCommand(command),
                                title = obj.optString("title").trim(),
                                description = obj.optString("description").trim(),
                                promptTemplate = prompt
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun encodeCustomTemplates(list: List<CustomSlashTemplate>): String {
            val arr = JSONArray()
            list.forEach { tpl ->
                val obj = JSONObject()
                obj.put("id", tpl.id)
                obj.put("command", ChatCollaborationHelper.normalizeSlashCommand(tpl.command))
                obj.put("title", tpl.title)
                obj.put("description", tpl.description)
                obj.put("promptTemplate", tpl.promptTemplate)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeAgentProfiles(raw: String?): Map<CodingAgentKind, AgentProfileConfig> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val root = JSONObject(raw)
                val out = linkedMapOf<CodingAgentKind, AgentProfileConfig>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val kind = runCatching { CodingAgentKind.valueOf(key) }.getOrNull() ?: continue
                    val fallback = kind.defaultProfile()
                    val obj = root.optJSONObject(key) ?: continue
                    val shapeName = obj.optString("avatarShape")
                    val shape = runCatching { BotAvatarShape.valueOf(shapeName) }
                        .getOrDefault(fallback.avatarShape)
                    val styleName = obj.optString("avatarStyle")
                    val style = runCatching { BotAvatarStyle.valueOf(styleName) }
                        .getOrDefault(fallback.avatarStyle)
                    val accent = if (obj.has("accentHex")) obj.optLong("accentHex", fallback.accentHex) else fallback.accentHex
                    val photoPath = obj.optString("customAvatarPath").trim().takeIf { it.isNotEmpty() }
                    out[kind] = AgentProfileConfig(
                        kind = kind,
                        displayName = obj.optString("displayName").trim().ifBlank { fallback.displayName },
                        roleLabel = obj.optString("roleLabel").trim().ifBlank { fallback.roleLabel },
                        systemPrompt = obj.optString("systemPrompt").trim().ifBlank { fallback.systemPrompt },
                        avatarShape = shape,
                        avatarStyle = style,
                        accentHex = accent,
                        customAvatarPath = photoPath,
                        defaultModel = obj.optString("defaultModel").trim().ifBlank { fallback.defaultModel },
                        defaultBaseUrl = obj.optString("defaultBaseUrl").trim().ifBlank { fallback.defaultBaseUrl }
                    )
                }
                out.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeAgentProfiles(map: Map<CodingAgentKind, AgentProfileConfig>): String {
            val root = JSONObject()
            map.forEach { (kind, profile) ->
                val obj = JSONObject()
                obj.put("displayName", profile.displayName)
                obj.put("roleLabel", profile.roleLabel)
                obj.put("systemPrompt", profile.systemPrompt)
                obj.put("avatarShape", profile.avatarShape.name)
                obj.put("avatarStyle", profile.avatarStyle.name)
                obj.put("accentHex", profile.accentHex)
                if (!profile.customAvatarPath.isNullOrBlank()) {
                    obj.put("customAvatarPath", profile.customAvatarPath)
                }
                obj.put("defaultModel", profile.defaultModel)
                obj.put("defaultBaseUrl", profile.defaultBaseUrl)
                root.put(kind.name, obj)
            }
            return root.toString()
        }
    }
}
