package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.GEMINI_OVERRIDE_PREFIX
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.resolveBotSection
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.viewmodel.EndpointFormState
import com.example.ui.viewmodel.OpenAiPreset

enum class SettingsTab(
    val label: String,
    val icon: ImageVector
) {
    ENGINES("Engines", Icons.Outlined.AutoAwesome),
    PROFILES("Profiles", Icons.Outlined.Dns),
    ROUTING("Routing", Icons.Outlined.AccountTree),
    SYSTEM("System", Icons.Outlined.Tune)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activeThread: BotThread?,
    threads: List<BotThread>,
    preferredModelTier: GeminiModelTier,
    activeOpenAiEndpointId: String?,
    activeEngineLabel: String,
    activeEngineSource: EngineSource,
    endpoints: List<EndpointConfig>,
    customSections: Set<String>,
    sectionWorkflows: Map<String, SectionWorkflow>,
    botEndpointAssignments: Map<String, String>,
    hapticsEnabled: Boolean,
    reducedMotion: Boolean,
    autoScrollStreaming: Boolean,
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
    onProbeAllEndpoints: () -> Unit,
    onDuplicateEndpoint: (EndpointConfig) -> Unit,
    onAssignProfileToBots: (String, Set<String>) -> Unit,
    onAssignEndpointToBot: (String, String?) -> Unit,
    onMoveBotToSection: (String, String) -> Unit,
    onAddCustomSection: (String) -> Unit,
    onDeleteCustomSection: (String) -> Unit,
    onUpsertSectionWorkflow: (SectionWorkflow) -> Unit,
    onRenameCustomSection: (String, String) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetAutoScrollStreaming: (Boolean) -> Unit,
    onEditEndpoint: (EndpointConfig) -> Unit,
    onDeleteEndpoint: (String) -> Unit,
    onResetForm: () -> Unit,
    onUpdateInstruction: (String, String) -> Unit,
    onClearThread: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(SettingsTab.ENGINES) }
    var isEditorExpanded by remember { mutableStateOf(endpointForm.editingId != null) }
    var profileSearchQuery by remember { mutableStateOf("") }
    var moveTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var endpointTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var assignBotsSection by remember { mutableStateOf<String?>(null) }
    var editingWorkflow by remember { mutableStateOf<SectionWorkflow?>(null) }
    var assignBotsProfile by remember { mutableStateOf<EndpointConfig?>(null) }

    var instructionDraft by remember(activeThread?.id, activeThread?.systemInstruction) {
        mutableStateOf(activeThread?.systemInstruction.orEmpty())
    }

    val openAiEndpoints = remember(endpoints) {
        endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    }
    val filteredProfiles = remember(endpoints, profileSearchQuery) {
        val q = profileSearchQuery.trim().lowercase()
        if (q.isEmpty()) endpoints else endpoints.filter {
            it.name.lowercase().contains(q) ||
                it.baseUrl.lowercase().contains(q) ||
                it.modelName.lowercase().contains(q)
        }
    }

    val haptics = rememberWorkspaceHaptics()
    val useReducedMotion = LocalReducedMotion.current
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
                            haptics.tap()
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
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                actions = {
                    if (endpoints.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onProbeAllEndpoints()
                            },
                            modifier = Modifier.testTag("settings_probe_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NetworkCheck,
                                contentDescription = "Probe all endpoints",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Status Summary Card
            Box(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                SettingsHeroSummaryCard(
                    activeBotName = activeThread?.title ?: "Workspace",
                    activeEngineLabel = activeEngineLabel,
                    engineSource = activeEngineSource,
                    savedProfilesCount = openAiEndpoints.size,
                    routedBotsCount = botEndpointAssignments.size,
                    sectionsCount = customSections.size
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Animated 4-Tab Segmented Navigation Strip
            Row(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Surface(
                        onClick = {
                            if (selectedTab != tab) {
                                haptics.selectionTick()
                                selectedTab = tab
                            }
                        },
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (useReducedMotion) {
                        fadeIn() togetherWith fadeOut()
                    } else {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val offset = if (forward) 48 else -48
                        (fadeIn() + slideInHorizontally { offset }) togetherWith
                            (fadeOut() + slideOutHorizontally { -offset })
                    }
                },
                label = "settings_tab_content",
                modifier = Modifier.weight(1f)
            ) { tab ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        SettingsTab.ENGINES -> {
                            item(key = "global_engine_section") {
                                SectionCard(
                                    title = "Global Default Engine",
                                    subtitle = "Fallback engine for bots without a personal profile or section route"
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GeminiModelTier.entries.forEach { tier ->
                                            val selected = activeOpenAiEndpointId == null && tier == preferredModelTier
                                            EngineRadioRow(
                                                title = tier.displayName,
                                                subtitle = tier.description,
                                                selected = selected,
                                                onClick = {
                                                    haptics.selectionTick()
                                                    onSelectModelTier(tier)
                                                },
                                                modifier = Modifier.testTag("model_tier_${tier.name}")
                                            )
                                        }

                                        if (openAiEndpoints.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Saved OpenAI-Compatible Profiles",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            openAiEndpoints.forEach { ep ->
                                                val selected = ep.id == activeOpenAiEndpointId
                                                EngineRadioRow(
                                                    title = ep.name,
                                                    subtitle = "${ep.modelName} • ${ep.baseUrl}",
                                                    selected = selected,
                                                    onClick = {
                                                        haptics.selectionTick()
                                                        onSelectOpenAiEndpoint(ep)
                                                    },
                                                    modifier = Modifier.testTag("engine_openai_${ep.id}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "routing_hierarchy_hint") {
                                SectionCard(
                                    title = "Routing Priority",
                                    subtitle = "Each message resolves its AI endpoint in this order"
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PriorityRow("1", "Bot Profile", "Per-bot endpoint override set in Bot Profile or Routing tab")
                                        PriorityRow("2", "Section Route", "Default endpoint configured on the bot's sidebar section")
                                        PriorityRow("3", "Global Default", "Selected above (Gemini or OpenAI-compatible profile)")
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilledTonalButton(
                                                onClick = {
                                                    haptics.tap()
                                                    isEditorExpanded = true
                                                    selectedTab = SettingsTab.PROFILES
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Manage Profiles")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    haptics.tap()
                                                    selectedTab = SettingsTab.ROUTING
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Bot Routing")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsTab.PROFILES -> {
                            item(key = "profiles_header_actions") {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.tap()
                                            if (isEditorExpanded && endpointForm.editingId != null) {
                                                onResetForm()
                                            }
                                            isEditorExpanded = !isEditorExpanded
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("toggle_endpoint_editor_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isEditorExpanded) Icons.Outlined.Close else Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(18.dp)
                                        )
                                        Text(
                                            if (isEditorExpanded) "Hide Editor" else "Add Endpoint Profile"
                                        )
                                    }
                                    if (endpoints.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                haptics.tap()
                                                onProbeAllEndpoints()
                                            },
                                            modifier = Modifier.testTag("profiles_probe_all_button")
                                        ) {
                                            Text("Test All")
                                        }
                                    }
                                }
                            }

                            item(key = "endpoint_validation_form") {
                                AnimatedVisibility(visible = isEditorExpanded || endpointForm.editingId != null) {
                                    WithSafeTextToolbar {
                                        SectionCard(
                                            title = if (endpointForm.editingId != null) {
                                                "Edit Saved Profile"
                                            } else {
                                                stringResource(R.string.settings_endpoint_section)
                                            },
                                            subtitle = "Save any OpenAI-compatible API (OpenAI, OpenRouter, Groq, Ollama, LM Studio, DeepSeek, Together, Mistral, vLLM)"
                                        ) {
                                            EndpointConfigFormContent(
                                                endpointForm = endpointForm,
                                                onApplyPreset = {
                                                    haptics.selectionTick()
                                                    onApplyPreset(it)
                                                },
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
                                                onValidateAndSave = {
                                                    haptics.success()
                                                    onValidateAndSaveEndpoint()
                                                },
                                                onProbeForm = onProbeFormEndpoint,
                                                onResetForm = {
                                                    onResetForm()
                                                    isEditorExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (endpoints.size >= 3) {
                                item(key = "profiles_search") {
                                    OutlinedTextField(
                                        value = profileSearchQuery,
                                        onValueChange = { profileSearchQuery = it },
                                        placeholder = { Text("Filter saved profiles or models…") },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Search, contentDescription = null)
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .widthIn(max = 760.dp)
                                            .fillMaxWidth()
                                            .testTag("settings_profile_search")
                                    )
                                }
                            }

                            if (filteredProfiles.isEmpty()) {
                                item(key = "profiles_empty") {
                                    SectionCard(
                                        title = "No saved profiles yet",
                                        subtitle = "Tap \"Add Endpoint Profile\" to connect any OpenAI-compatible server or local model."
                                    ) {
                                        TextButton(
                                            onClick = {
                                                haptics.tap()
                                                isEditorExpanded = true
                                            }
                                        ) {
                                            Text("Create your first profile")
                                        }
                                    }
                                }
                            } else {
                                items(filteredProfiles, key = { it.id }, contentType = { "endpoint_card" }) { endpoint ->
                                    val assignedCount = botEndpointAssignments.values.count { it == endpoint.id }
                                    SavedEndpointCard(
                                        endpoint = endpoint,
                                        isActiveEngine = endpoint.id == activeOpenAiEndpointId,
                                        assignedBotCount = assignedCount,
                                        onUseAsEngine = {
                                            haptics.selectionTick()
                                            onSelectOpenAiEndpoint(endpoint)
                                        },
                                        onAssignToBots = {
                                            haptics.selectionTick()
                                            assignBotsProfile = endpoint
                                        },
                                        onDuplicate = {
                                            haptics.tap()
                                            onDuplicateEndpoint(endpoint)
                                        },
                                        onProbe = {
                                            haptics.tap()
                                            onProbeSavedEndpoint(endpoint)
                                        },
                                        onEdit = {
                                            haptics.selectionTick()
                                            onEditEndpoint(endpoint)
                                            isEditorExpanded = true
                                        },
                                        onDelete = {
                                            haptics.tap()
                                            onDeleteEndpoint(endpoint.id)
                                        }
                                    )
                                }
                            }
                        }

                        SettingsTab.ROUTING -> {
                            item(key = "routing_tab_body") {
                                BotRoutingSectionCard(
                                    threads = threads,
                                    endpoints = endpoints,
                                    customSections = customSections,
                                    sectionWorkflows = sectionWorkflows,
                                    globalActiveOpenAiId = activeOpenAiEndpointId,
                                    globalGeminiTier = preferredModelTier,
                                    onAddCustomSection = onAddCustomSection,
                                    onEditSectionWorkflow = { editingWorkflow = it },
                                    onDeleteCustomSection = onDeleteCustomSection,
                                    onAssignBotsToSection = { assignBotsSection = it },
                                    onMoveBotClick = { moveTargetBot = it },
                                    onAssignBotEndpointClick = { endpointTargetBot = it }
                                )
                            }
                        }

                        SettingsTab.SYSTEM -> {
                            item(key = "experience_preferences") {
                                SectionCard(
                                    title = "Experience & Performance",
                                    subtitle = "Tune tactile haptics, animation speed, and streaming feel"
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        SettingsToggleRow(
                                            icon = Icons.Outlined.Vibration,
                                            title = "Haptic Feedback",
                                            subtitle = "Crisp pulse on avatar hold-down, tab switches, and actions",
                                            checked = hapticsEnabled,
                                            onCheckedChange = {
                                                onSetHapticsEnabled(it)
                                            },
                                            testTag = "settings_haptics_switch"
                                        )
                                        SettingsToggleRow(
                                            icon = Icons.Outlined.Speed,
                                            title = "Reduced Motion (Faster UI)",
                                            subtitle = "Minimize idle avatar loops and transitions for max speed",
                                            checked = reducedMotion,
                                            onCheckedChange = {
                                                haptics.selectionTick()
                                                onSetReducedMotion(it)
                                            },
                                            testTag = "settings_reduced_motion_switch"
                                        )
                                        SettingsToggleRow(
                                            icon = Icons.Outlined.Bolt,
                                            title = "Auto-Scroll Streaming",
                                            subtitle = "Follow incoming tokens automatically when near the bottom",
                                            checked = autoScrollStreaming,
                                            onCheckedChange = {
                                                haptics.selectionTick()
                                                onSetAutoScrollStreaming(it)
                                            },
                                            testTag = "settings_autoscroll_switch"
                                        )
                                    }
                                }
                            }

                            if (activeThread != null) {
                                item(key = "active_thread_settings") {
                                    WithSafeTextToolbar {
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
                                                        onClick = {
                                                            haptics.success()
                                                            onUpdateInstruction(activeThread.id, instructionDraft)
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("save_instruction_button")
                                                    ) {
                                                        Text("Save Prompt")
                                                    }

                                                    OutlinedButton(
                                                        onClick = {
                                                            haptics.tap()
                                                            onClearThread()
                                                        },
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

                            item(key = "security_summary_card") {
                                SectionCard(
                                    title = "Security & Storage",
                                    subtitle = "All endpoint API keys and routing profiles stay local on this device"
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = LocalWorkspaceColors.current.success,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "AES-256-GCM encrypted via Android Keystore · ${threads.size} bots · ${openAiEndpoints.size} saved profiles · ${customSections.size} custom sections",
                                            style = MonoSmallStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs for Routing & Profile Multi-Assign
    moveTargetBot?.let { bot ->
        MoveBotSectionDialog(
            botTitle = bot.title,
            currentSection = resolveBotSection(bot, customSections),
            customSections = customSections,
            onSelectSection = { targetSection ->
                onMoveBotToSection(bot.id, targetSection)
            },
            onDismiss = { moveTargetBot = null }
        )
    }

    endpointTargetBot?.let { bot ->
        val sectionName = resolveBotSection(bot, customSections)
        val sectionDefaultId = sectionWorkflows[sectionName]?.defaultEndpointId
        val inheritedLabel = when {
            !sectionDefaultId.isNullOrBlank() -> {
                if (sectionDefaultId.startsWith(GEMINI_OVERRIDE_PREFIX)) {
                    runCatching {
                        GeminiModelTier.valueOf(sectionDefaultId.removePrefix(GEMINI_OVERRIDE_PREFIX)).displayName
                    }.getOrDefault("Gemini")
                } else {
                    openAiEndpoints.find { it.id == sectionDefaultId }?.name ?: "Section Route"
                }
            }
            activeOpenAiEndpointId != null ->
                openAiEndpoints.find { it.id == activeOpenAiEndpointId }?.name ?: "Global Default"
            else -> preferredModelTier.displayName
        }

        AssignBotEndpointDialog(
            botTitle = bot.title,
            currentEndpointId = bot.assignedEndpointId,
            inheritedLabel = inheritedLabel,
            endpoints = endpoints,
            onSelectEndpoint = { epId ->
                onAssignEndpointToBot(bot.id, epId)
            },
            onDismiss = { endpointTargetBot = null }
        )
    }

    assignBotsSection?.let { secName ->
        AssignBotsToSectionDialog(
            sectionName = secName,
            threads = threads,
            customSections = customSections,
            onMoveBotToSection = onMoveBotToSection,
            onDismiss = { assignBotsSection = null }
        )
    }

    editingWorkflow?.let { wf ->
        EditSectionWorkflowDialog(
            workflow = wf,
            isCustomSection = wf.sectionName in customSections,
            endpoints = endpoints,
            onSave = { updated, renamedTo ->
                if (renamedTo != null) {
                    onRenameCustomSection(wf.sectionName, renamedTo)
                }
                onUpsertSectionWorkflow(updated)
            },
            onDismiss = { editingWorkflow = null }
        )
    }

    assignBotsProfile?.let { profile ->
        AssignProfileToBotsDialog(
            endpoint = profile,
            threads = threads,
            botEndpointAssignments = botEndpointAssignments,
            onConfirm = { ids -> onAssignProfileToBots(profile.id, ids) },
            onDismiss = { assignBotsProfile = null }
        )
    }
}

@Composable
private fun SettingsHeroSummaryCard(
    activeBotName: String,
    activeEngineLabel: String,
    engineSource: EngineSource,
    savedProfilesCount: Int,
    routedBotsCount: Int,
    sectionsCount: Int
) {
    val workspaceColors = LocalWorkspaceColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(workspaceColors.success)
                        )
                        Text(
                            text = "Active for $activeBotName",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = activeEngineLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = engineSource.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatPill(label = "Profiles", value = savedProfilesCount.toString(), modifier = Modifier.weight(1f))
                SummaryStatPill(label = "Overrides", value = routedBotsCount.toString(), modifier = Modifier.weight(1f))
                SummaryStatPill(label = "Sections", value = sectionsCount.toString(), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PriorityRow(step: String, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
        shape = RoundedCornerShape(18.dp),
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
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}
