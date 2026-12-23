package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.GeminiModelTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.workspacePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "binnylab_prefs"
)

data class WorkspacePreferences(
    val activeThreadId: String = "reverse-engineering",
    val isFocusMode: Boolean = false,
    val preferredModelTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    val activeOpenAiEndpointId: String? = null,
    val mutedBotIds: Set<String> = emptySet(),
    val flatBotIds: Set<String> = emptySet(),
    val customSections: Set<String> = emptySet(),
    val expandedSections: Set<String> = emptySet(),
    val botSectionAssignments: Map<String, String> = emptyMap()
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
    }

    val preferences: Flow<WorkspacePreferences> = context.workspacePrefsDataStore.data.map { prefs ->
        val tierName = prefs[Keys.MODEL_TIER] ?: GeminiModelTier.HYDROGEN_BALANCED.name
        val tier = runCatching { GeminiModelTier.valueOf(tierName) }
            .getOrDefault(GeminiModelTier.HYDROGEN_BALANCED)
        WorkspacePreferences(
            activeThreadId = prefs[Keys.ACTIVE_THREAD_ID] ?: "reverse-engineering",
            isFocusMode = prefs[Keys.IS_FOCUS_MODE] ?: false,
            preferredModelTier = tier,
            activeOpenAiEndpointId = prefs[Keys.ACTIVE_OPENAI_ENDPOINT_ID]?.takeIf { it.isNotBlank() },
            mutedBotIds = prefs[Keys.MUTED_BOT_IDS] ?: emptySet(),
            flatBotIds = prefs[Keys.FLAT_BOT_IDS] ?: emptySet(),
            customSections = prefs[Keys.CUSTOM_SECTIONS] ?: emptySet(),
            expandedSections = prefs[Keys.EXPANDED_SECTIONS] ?: emptySet(),
            botSectionAssignments = decodeAssignments(prefs[Keys.BOT_SECTION_ASSIGNMENTS])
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

    suspend fun toggleSectionExpanded(name: String) {
        context.workspacePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.EXPANDED_SECTIONS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(name)) {
                current.remove(name)
            }
            prefs[Keys.EXPANDED_SECTIONS] = current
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
    }
}
