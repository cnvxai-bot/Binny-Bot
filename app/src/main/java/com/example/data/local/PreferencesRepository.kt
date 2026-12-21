package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.GeminiModelTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workspacePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "binnylab_prefs"
)

data class WorkspacePreferences(
    val activeThreadId: String = "reverse-engineering",
    val isFocusMode: Boolean = false,
    val preferredModelTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    val activeOpenAiEndpointId: String? = null
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ACTIVE_THREAD_ID = stringPreferencesKey("active_thread_id")
        val IS_FOCUS_MODE = booleanPreferencesKey("is_focus_mode")
        val MODEL_TIER = stringPreferencesKey("preferred_model_tier")
        val ACTIVE_OPENAI_ENDPOINT_ID = stringPreferencesKey("active_openai_endpoint_id")
    }

    val preferences: Flow<WorkspacePreferences> = context.workspacePrefsDataStore.data.map { prefs ->
        val tierName = prefs[Keys.MODEL_TIER] ?: GeminiModelTier.HYDROGEN_BALANCED.name
        val tier = runCatching { GeminiModelTier.valueOf(tierName) }
            .getOrDefault(GeminiModelTier.HYDROGEN_BALANCED)
        WorkspacePreferences(
            activeThreadId = prefs[Keys.ACTIVE_THREAD_ID] ?: "reverse-engineering",
            isFocusMode = prefs[Keys.IS_FOCUS_MODE] ?: false,
            preferredModelTier = tier,
            activeOpenAiEndpointId = prefs[Keys.ACTIVE_OPENAI_ENDPOINT_ID]?.takeIf { it.isNotBlank() }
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
}
