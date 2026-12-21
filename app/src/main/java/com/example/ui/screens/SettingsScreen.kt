package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.GeminiModelTier
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.viewmodel.EndpointFormState
import com.example.ui.viewmodel.OpenAiPreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activeThread: BotThread?,
    preferredModelTier: GeminiModelTier,
    activeOpenAiEndpointId: String?,
    endpoints: List<EndpointConfig>,
    endpointForm: EndpointFormState,
    onSelectModelTier: (GeminiModelTier) -> Unit,
    onSelectOpenAiEndpoint: (EndpointConfig) -> Unit,
    onApplyPreset: (OpenAiPreset) -> Unit,
    onEndpointTypeChange: (EndpointType) -> Unit,
    onEndpointFormChange: (
        name: String?,
        url: String?,
        modelName: String?,
        apiKeyInput: String?,
        clearStoredApiKey: Boolean?,
        timeout: String?,
        header: String?
    ) -> Unit,
    onFetchModels: () -> Unit,
    onValidateAndSaveEndpoint: () -> Unit,
    onProbeFormEndpoint: () -> Unit,
    onProbeSavedEndpoint: (EndpointConfig) -> Unit,
    onEditEndpoint: (EndpointConfig) -> Unit,
    onDeleteEndpoint: (String) -> Unit,
    onResetForm: () -> Unit,
    onUpdateInstruction: (String, String) -> Unit,
    onClearThread: () -> Unit,
    onBack: () -> Unit
) {
    var instructionDraft by remember(activeThread?.id, activeThread?.systemInstruction) {
        mutableStateOf(activeThread?.systemInstruction.orEmpty())
    }
    val openAiEndpoints = endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            dismissWithTextCleanup(focusManager, keyboardController, textToolbar, onBack)
                        },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Active AI Engine Selection (Gemini + OpenAI-Compatible Endpoints)
            item(key = "active_engine_section") {
                SectionCard(
                    title = stringResource(R.string.settings_model_section),
                    subtitle = "Choose Firebase AI Logic Gemini or any saved OpenAI-compatible endpoint"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GeminiModelTier.entries.forEach { tier ->
                            val selected = activeOpenAiEndpointId == null && tier == preferredModelTier
                            EngineRadioRow(
                                title = tier.displayName,
                                subtitle = tier.description,
                                selected = selected,
                                onClick = { onSelectModelTier(tier) },
                                modifier = Modifier.testTag("model_tier_${tier.name}")
                            )
                        }

                        if (openAiEndpoints.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "OpenAI-Compatible Endpoints",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            openAiEndpoints.forEach { ep ->
                                val selected = ep.id == activeOpenAiEndpointId
                                EngineRadioRow(
                                    title = ep.name,
                                    subtitle = "${ep.modelName} • ${ep.baseUrl}",
                                    selected = selected,
                                    onClick = { onSelectOpenAiEndpoint(ep) },
                                    modifier = Modifier.testTag("engine_openai_${ep.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Endpoint Configuration & Validation Form
            item(key = "endpoint_validation_form") {
                SectionCard(
                    title = stringResource(R.string.settings_endpoint_section),
                    subtitle = "Add any OpenAI-compatible API (OpenAI, OpenRouter, Groq, Ollama, LM Studio, vLLM) or bridge"
                ) {
                    EndpointConfigFormContent(
                        endpointForm = endpointForm,
                        onApplyPreset = onApplyPreset,
                        onEndpointTypeChange = onEndpointTypeChange,
                        onNameChange = { onEndpointFormChange(it, null, null, null, null, null, null) },
                        onUrlChange = { onEndpointFormChange(null, it, null, null, null, null, null) },
                        onModelNameChange = { onEndpointFormChange(null, null, it, null, null, null, null) },
                        onApiKeyChange = { onEndpointFormChange(null, null, null, it, null, null, null) },
                        onToggleClearStoredApiKey = {
                            onEndpointFormChange(null, null, null, null, it, null, null)
                        },
                        onTimeoutChange = { onEndpointFormChange(null, null, null, null, null, it, null) },
                        onHeaderKeyChange = { onEndpointFormChange(null, null, null, null, null, null, it) },
                        onFetchModels = onFetchModels,
                        onValidateAndSave = onValidateAndSaveEndpoint,
                        onProbeForm = onProbeFormEndpoint,
                        onResetForm = onResetForm
                    )
                }
            }

            // Saved Endpoints List
            items(endpoints, key = { it.id }) { endpoint ->
                SavedEndpointCard(
                    endpoint = endpoint,
                    isActiveEngine = endpoint.id == activeOpenAiEndpointId,
                    onUseAsEngine = { onSelectOpenAiEndpoint(endpoint) },
                    onProbe = { onProbeSavedEndpoint(endpoint) },
                    onEdit = { onEditEndpoint(endpoint) },
                    onDelete = { onDeleteEndpoint(endpoint.id) }
                )
            }

            // Section 3: Active Bot Instruction & History Management
            if (activeThread != null) {
                item(key = "active_thread_settings") {
                    SectionCard(
                        title = "${stringResource(R.string.settings_thread_section)} (${activeThread.title})",
                        subtitle = "Customize system prompt and thread state"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = instructionDraft,
                                onValueChange = { instructionDraft = it },
                                label = { Text("System Instruction") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("system_instruction_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onUpdateInstruction(activeThread.id, instructionDraft) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("save_instruction_button")
                                ) {
                                    Text("Save Prompt")
                                }

                                OutlinedButton(
                                    onClick = onClearThread,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clear_thread_button")
                                ) {
                                    Text(stringResource(R.string.btn_clear_chat))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}
