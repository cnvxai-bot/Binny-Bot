package com.example.ui.screens

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.GeminiModelTier
import com.example.ui.theme.BinnyLabTheme
import com.example.ui.viewmodel.EndpointFormState

private val previewBot = BotThread(
    id = "preview-architect",
    title = "Code Architect",
    roleLabel = "Kotlin Specialist",
    avatarShape = BotAvatarShape.CIRCLE,
    accentHex = 0xFF3B82F6,
    isFeatured = true,
    isGroup = false,
    systemInstruction = "Design clean Kotlin and Jetpack Compose architectures concisely.",
    timestampLabel = "12:00",
    lastPreview = "Ready",
    sortOrder = 0
)

private val previewEndpoints = listOf(
    EndpointConfig(
        id = "ep-local",
        name = "Local Ollama",
        type = EndpointType.OPENAI_COMPATIBLE,
        baseUrl = "http://127.0.0.1:11434/v1",
        modelName = "llama3.2",
        timeoutMs = 30000,
        headerKey = "Authorization",
        isEnabled = true,
        lastProbeSuccess = true,
        lastProbeStatus = "HTTP 200",
        lastLatencyMs = 42L
    )
)

@Preview(name = "Settings - Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Settings - Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun SettingsScreenPreview() {
    BinnyLabTheme {
        SettingsScreen(
            activeThread = previewBot,
            threads = listOf(previewBot),
            preferredModelTier = GeminiModelTier.HYDROGEN_BALANCED,
            activeOpenAiEndpointId = null,
            activeEngineLabel = GeminiModelTier.HYDROGEN_BALANCED.displayName,
            activeEngineSource = EngineSource.GLOBAL_DEFAULT,
            endpoints = previewEndpoints,
            customSections = setOf("Design Studio"),
            sectionWorkflows = emptyMap(),
            botEndpointAssignments = emptyMap(),
            hapticsEnabled = true,
            reducedMotion = false,
            autoScrollStreaming = true,
            endpointForm = EndpointFormState(),
            onSelectModelTier = {},
            onSelectOpenAiEndpoint = {},
            onApplyPreset = {},
            onEndpointTypeChange = {},
            onEndpointFormChange = { _, _, _, _, _, _, _ -> },
            onFetchModels = {},
            onValidateAndSaveEndpoint = {},
            onProbeFormEndpoint = {},
            onProbeSavedEndpoint = {},
            onProbeAllEndpoints = {},
            onDuplicateEndpoint = {},
            onAssignProfileToBots = { _, _ -> },
            onAssignEndpointToBot = { _, _ -> },
            onMoveBotToSection = { _, _ -> },
            onAddCustomSection = {},
            onDeleteCustomSection = {},
            onUpsertSectionWorkflow = {},
            onRenameCustomSection = { _, _ -> },
            onSetHapticsEnabled = {},
            onSetReducedMotion = {},
            onSetAutoScrollStreaming = {},
            onEditEndpoint = {},
            onDeleteEndpoint = {},
            onResetForm = {},
            onUpdateInstruction = { _, _ -> },
            onClearThread = {},
            onBack = {}
        )
    }
}
