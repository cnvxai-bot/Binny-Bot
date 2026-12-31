package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.R
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.BotThread
import com.example.domain.model.CodingAgentKind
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
    onExportWorkspace: ((callback: (String) -> Unit) -> Unit)? = null,
    onImportWorkspace: ((json: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onBack: () -> Unit,
    agentProfiles: Map<CodingAgentKind, AgentProfileConfig> = emptyMap(),
    onSaveAgentProfile: (AgentProfileConfig, Boolean) -> Unit = { _, _ -> },
    onResetAgentProfile: (CodingAgentKind) -> Unit = {},
    onApplyAgentProfileToBots: (CodingAgentKind) -> Unit = {},
    onImportAgentAvatarPhoto: (CodingAgentKind, Uri, (String) -> Unit) -> Unit = { _, _, _ -> }
) {
    var selectedTab by remember { mutableStateOf(SettingsTab.ENGINES) }
    var isEditorExpanded by remember { mutableStateOf(endpointForm.editingId != null) }
    var showRoutingInfo by remember { mutableStateOf(false) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var globalSearchQuery by remember { mutableStateOf("") }
    var promptJustSaved by remember { mutableStateOf(false) }
    var profileSearchQuery by remember { mutableStateOf("") }
    var moveTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var endpointTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var assignBotsSection by remember { mutableStateOf<String?>(null) }
    var editingWorkflow by remember { mutableStateOf<SectionWorkflow?>(null) }
    var assignBotsProfile by remember { mutableStateOf<EndpointConfig?>(null) }
    var showAgentProfilesSheet by remember { mutableStateOf(false) }
    var initialEditAgentKind by remember { mutableStateOf<CodingAgentKind?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    fun notifyUpdated(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    var instructionDraft by remember(activeThread?.id, activeThread?.systemInstruction) {
        mutableStateOf(activeThread?.systemInstruction.orEmpty())
    }
    val hasUnsavedPrompt = activeThread != null && instructionDraft != activeThread.systemInstruction

    LaunchedEffect(promptJustSaved) {
        if (promptJustSaved) {
            delay(1800L)
            promptJustSaved = false
        }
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
    val normalizedQuery = remember(globalSearchQuery) { globalSearchQuery.trim().lowercase() }

    val haptics = rememberWorkspaceHaptics()
    val useReducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        SettingsAmbientGlow(modifier = Modifier.fillMaxSize())

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            },
            topBar = {
                LargeTopAppBar(
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.largeTopAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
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
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.selectionTick()
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) {
                                    globalSearchQuery = ""
                                }
                            },
                            modifier = Modifier.testTag("settings_search_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isSearchVisible) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = if (isSearchVisible) "Close search" else "Search settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (endpoints.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    onProbeAllEndpoints()
                                    notifyUpdated("Probing all ${endpoints.size} endpoints…")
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
            },
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Expandable Quick Search Bar
                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessLow
                        )
                    ) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    WithSafeTextToolbar {
                        OutlinedTextField(
                            value = globalSearchQuery,
                            onValueChange = { globalSearchQuery = it },
                            placeholder = { Text("Search engines, profiles, bots, or toggles…") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (globalSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { globalSearchQuery = "" }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("settings_global_search_input")
                        )
                    }
                }

                // Atmospheric Hero Status Summary Card
                Box(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    SettingsAuroraHeroCard(
                        activeThread = activeThread,
                        activeEngineLabel = activeEngineLabel,
                        engineSource = activeEngineSource,
                        savedProfilesCount = openAiEndpoints.size,
                        routedBotsCount = botEndpointAssignments.size,
                        sectionsCount = customSections.size,
                        onSelectTab = { target ->
                            globalSearchQuery = ""
                            if (selectedTab != target) {
                                haptics.selectionTick()
                                selectedTab = target
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Material 3 SingleChoiceSegmentedButtonRow Navigation Strip
                if (normalizedQuery.isEmpty()) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        SettingsTab.entries.forEachIndexed { index, tab ->
                            val isSelected = selectedTab == tab
                            SegmentedButton(
                                selected = isSelected,
                                onClick = {
                                    if (selectedTab != tab) {
                                        haptics.selectionTick()
                                        selectedTab = tab
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = SettingsTab.entries.size
                                ),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = isSelected) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (normalizedQuery.isNotEmpty()) {
                    // Unified Instant Search Results across Settings
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val matchedTiers = GeminiModelTier.entries.filter {
                            it.displayName.lowercase().contains(normalizedQuery) ||
                                it.description.lowercase().contains(normalizedQuery)
                        }
                        val matchedEndpoints = endpoints.filter {
                            it.name.lowercase().contains(normalizedQuery) ||
                                it.baseUrl.lowercase().contains(normalizedQuery) ||
                                it.modelName.lowercase().contains(normalizedQuery)
                        }
                        val matchHaptics = "haptic feedback vibration pulse".contains(normalizedQuery)
                        val matchMotion = "reduced motion animation speed glow".contains(normalizedQuery)
                        val matchScroll = "auto scroll streaming tokens".contains(normalizedQuery)
                        val matchedBots = threads.filter {
                            it.title.lowercase().contains(normalizedQuery) ||
                                it.roleLabel.lowercase().contains(normalizedQuery)
                        }
                        val nothingFound = matchedTiers.isEmpty() &&
                            matchedEndpoints.isEmpty() &&
                            !matchHaptics && !matchMotion && !matchScroll &&
                            matchedBots.isEmpty()

                        if (nothingFound) {
                            item(key = "search_empty") {
                                SectionCard(
                                    title = "No matching settings",
                                    subtitle = "Try searching for \"Gemini\", \"Ollama\", \"haptics\", or a bot name."
                                ) {
                                    TextButton(onClick = { globalSearchQuery = "" }) {
                                        Text("Clear filter")
                                    }
                                }
                            }
                        } else {
                            if (matchedTiers.isNotEmpty()) {
                                item(key = "search_tiers") {
                                    SectionCard(
                                        title = "AI Engines",
                                        subtitle = "${matchedTiers.size} match(es)"
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            matchedTiers.forEach { tier ->
                                                val selected = activeOpenAiEndpointId == null && tier == preferredModelTier
                                                EngineRadioRow(
                                                    title = tier.displayName,
                                                    subtitle = tier.description,
                                                    icon = Icons.Outlined.AutoAwesome,
                                                    selected = selected,
                                                    onClick = {
                                                        haptics.selectionTick()
                                                        onSelectModelTier(tier)
                                                        notifyUpdated("Default engine set to ${tier.displayName}")
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (matchedEndpoints.isNotEmpty()) {
                                items(matchedEndpoints, key = { "search_ep_${it.id}" }) { ep ->
                                    SavedEndpointCard(
                                        endpoint = ep,
                                        isActiveEngine = ep.id == activeOpenAiEndpointId,
                                        assignedBotCount = botEndpointAssignments.values.count { it == ep.id },
                                        onUseAsEngine = {
                                            haptics.selectionTick()
                                            onSelectOpenAiEndpoint(ep)
                                            notifyUpdated("Default profile set to ${ep.name}")
                                        },
                                        onAssignToBots = { assignBotsProfile = ep },
                                        onDuplicate = {
                                            onDuplicateEndpoint(ep)
                                            notifyUpdated("Duplicated ${ep.name}")
                                        },
                                        onProbe = {
                                            onProbeSavedEndpoint(ep)
                                            notifyUpdated("Probing ${ep.name}…")
                                        },
                                        onEdit = {
                                            onEditEndpoint(ep)
                                            isEditorExpanded = true
                                            globalSearchQuery = ""
                                            selectedTab = SettingsTab.PROFILES
                                        },
                                        onDelete = {
                                            onDeleteEndpoint(ep.id)
                                            notifyUpdated("Deleted ${ep.name}")
                                        }
                                    )
                                }
                            }

                            if (matchHaptics || matchMotion || matchScroll) {
                                item(key = "search_system") {
                                    SectionCard(
                                        title = "Preferences",
                                        subtitle = "Matching experience settings"
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (matchHaptics) {
                                                SettingsToggleRow(
                                                    icon = Icons.Outlined.Vibration,
                                                    title = "Haptic Feedback",
                                                    subtitle = "Crisp pulse on avatar hold, tabs, and actions",
                                                    checked = hapticsEnabled,
                                                    onCheckedChange = {
                                                        onSetHapticsEnabled(it)
                                                        notifyUpdated(if (it) "Haptics enabled" else "Haptics muted")
                                                    },
                                                    testTag = "search_haptics_switch"
                                                )
                                            }
                                            if (matchMotion) {
                                                SettingsToggleRow(
                                                    icon = Icons.Outlined.Speed,
                                                    title = "Reduced Motion",
                                                    subtitle = "Pause ambient glow and idle animations for max speed",
                                                    checked = reducedMotion,
                                                    onCheckedChange = {
                                                        onSetReducedMotion(it)
                                                        notifyUpdated(if (it) "Reduced motion on" else "Animations enabled")
                                                    },
                                                    testTag = "search_reduced_motion_switch"
                                                )
                                            }
                                            if (matchScroll) {
                                                SettingsToggleRow(
                                                    icon = Icons.Outlined.Bolt,
                                                    title = "Auto-Scroll Streaming",
                                                    subtitle = "Follow incoming tokens automatically while reading",
                                                    checked = autoScrollStreaming,
                                                    onCheckedChange = {
                                                        onSetAutoScrollStreaming(it)
                                                        notifyUpdated(if (it) "Auto-scroll enabled" else "Auto-scroll paused")
                                                    },
                                                    testTag = "search_autoscroll_switch"
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (matchedBots.isNotEmpty()) {
                                item(key = "search_bots") {
                                    SectionCard(
                                        title = "Bot Routing",
                                        subtitle = "Tap a bot to adjust its section or endpoint"
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            matchedBots.forEach { bot ->
                                                Surface(
                                                    onClick = { endpointTargetBot = bot },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = bot.title,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = resolveBotSection(bot, customSections),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Text(
                                                            text = "Route",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary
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
                } else {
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
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                    when (tab) {
                        SettingsTab.ENGINES -> {
                            item(key = "global_engine_section") {
                                AnimatedStaggerCard(index = 0) {
                                    SectionCard(
                                        title = "Default AI Engine",
                                        subtitle = "Choose the model used when a bot has no custom override"
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GeminiModelTier.entries.forEach { tier ->
                                                val selected = activeOpenAiEndpointId == null && tier == preferredModelTier
                                                EngineRadioRow(
                                                    title = tier.displayName,
                                                    subtitle = tier.description,
                                                    icon = Icons.Outlined.AutoAwesome,
                                                    selected = selected,
                                                    onClick = {
                                                        haptics.selectionTick()
                                                        onSelectModelTier(tier)
                                                        notifyUpdated("Default engine set to ${tier.displayName}")
                                                    },
                                                    modifier = Modifier.testTag("model_tier_${tier.name}")
                                                )
                                            }

                                            if (openAiEndpoints.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Custom Profiles",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                openAiEndpoints.forEach { ep ->
                                                    val selected = ep.id == activeOpenAiEndpointId
                                                    EngineRadioRow(
                                                        title = ep.name,
                                                        subtitle = "${ep.modelName} • ${ep.baseUrl}",
                                                        icon = Icons.Outlined.Dns,
                                                        selected = selected,
                                                        onClick = {
                                                            haptics.selectionTick()
                                                            onSelectOpenAiEndpoint(ep)
                                                            notifyUpdated("Default profile set to ${ep.name}")
                                                        },
                                                        modifier = Modifier.testTag("engine_openai_${ep.id}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "engine_quick_actions") {
                                AnimatedStaggerCard(index = 1) {
                                    Row(
                                        modifier = Modifier
                                            .widthIn(max = 760.dp)
                                            .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                haptics.tap()
                                                isEditorExpanded = true
                                                selectedTab = SettingsTab.PROFILES
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .padding(end = 6.dp)
                                                    .size(18.dp)
                                            )
                                            Text("Add Profile")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                haptics.tap()
                                                selectedTab = SettingsTab.ROUTING
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AccountTree,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .padding(end = 6.dp)
                                                    .size(18.dp)
                                            )
                                            Text("Bot Routing")
                                        }
                                    }
                                }
                            }

                            item(key = "routing_hierarchy_hint") {
                                AnimatedStaggerCard(index = 2) {
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (showRoutingInfo) 180f else 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        label = "routing_info_chevron"
                                    )
                                    ElevatedCard(
                                        shape = RoundedCornerShape(22.dp),
                                        colors = CardDefaults.elevatedCardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                        ),
                                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                                        modifier = Modifier
                                            .widthIn(max = 760.dp)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(22.dp))
                                            .animateContentSize(
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                                    stiffness = Spring.StiffnessLow
                                                )
                                            )
                                            .clickable {
                                                haptics.selectionTick()
                                                showRoutingInfo = !showRoutingInfo
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "How routing priority works",
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "Bot Override → Section Route → Global Default",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Outlined.ExpandMore,
                                                    contentDescription = if (showRoutingInfo) "Collapse" else "Expand",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                                                )
                                            }

                                            AnimatedVisibility(
                                                visible = showRoutingInfo,
                                                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                                                exit = shrinkVertically() + fadeOut()
                                            ) {
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.padding(top = 4.dp)
                                                ) {
                                                    PriorityRow("1", "Bot Profile", "Per-bot override set in Bot Profile or Routing")
                                                    PriorityRow("2", "Section Route", "Default endpoint assigned to the bot's section")
                                                    PriorityRow("3", "Global Default", "Fallback selected above")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsTab.PROFILES -> {
                            item(key = "coding_agent_avatars_card") {
                                CodingAgentAvatarsCard(
                                    agentProfiles = agentProfiles,
                                    onOpenAgentProfile = { kind ->
                                        haptics.tap()
                                        initialEditAgentKind = kind
                                        showAgentProfilesSheet = true
                                    },
                                    onManageAll = {
                                        haptics.tap()
                                        initialEditAgentKind = null
                                        showAgentProfilesSheet = true
                                    },
                                    modifier = Modifier.widthIn(max = 760.dp)
                                )
                            }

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
                                AnimatedVisibility(
                                    visible = isEditorExpanded || endpointForm.editingId != null,
                                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
                                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(tween(150))
                                ) {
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
                                    AnimatedStaggerCard(index = 1) {
                                        SectionCard(
                                            title = "No saved profiles yet",
                                            subtitle = "Connect OpenAI, OpenRouter, Groq, or a local Ollama server in seconds."
                                        ) {
                                            FilledTonalButton(
                                                onClick = {
                                                    haptics.tap()
                                                    isEditorExpanded = true
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .padding(end = 6.dp)
                                                        .size(18.dp)
                                                )
                                                Text("Create your first profile")
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(filteredProfiles, key = { it.id }, contentType = { "endpoint_card" }) { endpoint ->
                                    val assignedCount = botEndpointAssignments.values.count { it == endpoint.id }
                                    AnimatedStaggerCard(index = 1) {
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
                        }

                        SettingsTab.ROUTING -> {
                            item(key = "routing_tab_body") {
                                AnimatedStaggerCard(index = 0) {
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
                        }

                        SettingsTab.SYSTEM -> {
                            item(key = "experience_preferences") {
                                AnimatedStaggerCard(index = 0) {
                                    SectionCard(
                                        title = "Experience & Performance",
                                        subtitle = "Tune haptics, animation speed, and streaming feel"
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SettingsToggleRow(
                                                icon = Icons.Outlined.Vibration,
                                                title = "Haptic Feedback",
                                                subtitle = "Crisp pulse on avatar hold, tabs, and actions",
                                                checked = hapticsEnabled,
                                                onCheckedChange = {
                                                    onSetHapticsEnabled(it)
                                                    notifyUpdated(if (it) "Haptic feedback enabled" else "Haptic feedback off")
                                                },
                                                testTag = "settings_haptics_switch"
                                            )
                                            SettingsToggleRow(
                                                icon = Icons.Outlined.Speed,
                                                title = "Reduced Motion",
                                                subtitle = "Pause ambient glow and idle animations for max speed",
                                                checked = reducedMotion,
                                                onCheckedChange = {
                                                    haptics.selectionTick()
                                                    onSetReducedMotion(it)
                                                    notifyUpdated(if (it) "Reduced motion enabled" else "Full animations enabled")
                                                },
                                                testTag = "settings_reduced_motion_switch"
                                            )
                                            SettingsToggleRow(
                                                icon = Icons.Outlined.Bolt,
                                                title = "Auto-Scroll Streaming",
                                                subtitle = "Follow incoming tokens automatically while reading",
                                                checked = autoScrollStreaming,
                                                onCheckedChange = {
                                                    haptics.selectionTick()
                                                    onSetAutoScrollStreaming(it)
                                                    notifyUpdated(if (it) "Auto-scroll enabled" else "Auto-scroll paused")
                                                },
                                                testTag = "settings_autoscroll_switch"
                                            )
                                        }
                                    }
                                }
                            }

                             item(key = "workspace_backup_card") {
                                 AnimatedStaggerCard(index = 1) {
                                     SectionCard(
                                         title = "Workspace Backup & JSON",
                                         subtitle = "Export or import your complete bot workspace configuration"
                                     ) {
                                         var exportOutputJson by remember { mutableStateOf("") }
                                         var showExportDialog by remember { mutableStateOf(false) }
                                         var importInputJson by remember { mutableStateOf("") }
                                         var showImportDialog by remember { mutableStateOf(false) }

                                         Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                             Row(
                                                 modifier = Modifier.fillMaxWidth(),
                                                 horizontalArrangement = Arrangement.spacedBy(8.dp)
                                             ) {
                                                 OutlinedButton(
                                                     onClick = {
                                                         haptics.tap()
                                                         onExportWorkspace?.invoke { json ->
                                                             exportOutputJson = json
                                                             showExportDialog = true
                                                         }
                                                     },
                                                     modifier = Modifier.weight(1f).testTag("export_workspace_button")
                                                 ) {
                                                     Icon(
                                                         imageVector = Icons.Outlined.Download,
                                                         contentDescription = null,
                                                         modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                                     )
                                                     Text("Export JSON")
                                                 }
                                                 OutlinedButton(
                                                     onClick = {
                                                         haptics.tap()
                                                         showImportDialog = true
                                                     },
                                                     modifier = Modifier.weight(1f).testTag("import_workspace_button")
                                                 ) {
                                                     Icon(
                                                         imageVector = Icons.Outlined.FolderOpen,
                                                         contentDescription = null,
                                                         modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                                     )
                                                     Text("Import JSON")
                                                 }
                                             }
                                         }

                                         if (showExportDialog) {
                                             androidx.compose.material3.AlertDialog(
                                                 onDismissRequest = { showExportDialog = false },
                                                 title = { Text("Exported Workspace JSON") },
                                                 text = {
                                                     OutlinedTextField(
                                                         value = exportOutputJson,
                                                         onValueChange = {},
                                                         readOnly = true,
                                                         modifier = Modifier.fillMaxWidth().height(200.dp),
                                                         textStyle = MonoSmallStyle
                                                     )
                                                 },
                                                 confirmButton = {
                                                     TextButton(onClick = { showExportDialog = false }) {
                                                         Text("Close")
                                                     }
                                                 }
                                             )
                                         }

                                         if (showImportDialog) {
                                             androidx.compose.material3.AlertDialog(
                                                 onDismissRequest = { showImportDialog = false },
                                                 title = { Text("Import Workspace JSON") },
                                                 text = {
                                                     Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                         Text("Paste your exported JSON workspace data below:")
                                                         OutlinedTextField(
                                                             value = importInputJson,
                                                             onValueChange = { importInputJson = it },
                                                             modifier = Modifier.fillMaxWidth().height(160.dp),
                                                             textStyle = MonoSmallStyle,
                                                             placeholder = { Text("{\"version\":1, ...}") }
                                                         )
                                                     }
                                                 },
                                                 confirmButton = {
                                                     TextButton(
                                                         onClick = {
                                                             if (importInputJson.isNotBlank()) {
                                                                 onImportWorkspace?.invoke(
                                                                     importInputJson,
                                                                     {
                                                                         showImportDialog = false
                                                                         importInputJson = ""
                                                                         notifyUpdated("Workspace imported successfully!")
                                                                     },
                                                                     { err -> notifyUpdated("Import error: $err") }
                                                                 )
                                                             }
                                                         },
                                                         enabled = importInputJson.isNotBlank()
                                                     ) {
                                                         Text("Import")
                                                     }
                                                 },
                                                 dismissButton = {
                                                     TextButton(onClick = { showImportDialog = false }) {
                                                         Text("Cancel")
                                                     }
                                                 }
                                             )
                                         }
                                     }
                                 }
                             }

                            if (activeThread != null) {
                                item(key = "active_thread_settings") {
                                    AnimatedStaggerCard(index = 1) {
                                        WithSafeTextToolbar {
                                            SectionCard(
                                                title = "${activeThread.title} Prompt",
                                                subtitle = "Customize how this bot responds"
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    AnimatedVisibility(visible = hasUnsavedPrompt) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                                        ) {
                                                            Text(
                                                                text = "Unsaved changes",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }

                                                    OutlinedTextField(
                                                        value = instructionDraft,
                                                        onValueChange = {
                                                            instructionDraft = it
                                                            promptJustSaved = false
                                                        },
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
                                                                promptJustSaved = true
                                                                notifyUpdated("${activeThread.title} prompt saved")
                                                            },
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("save_instruction_button")
                                                        ) {
                                                            AnimatedContent(
                                                                targetState = promptJustSaved,
                                                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                                                label = "save_prompt_label"
                                                            ) { saved ->
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                                ) {
                                                                    if (saved) {
                                                                        Icon(
                                                                            imageVector = Icons.Outlined.Check,
                                                                            contentDescription = null,
                                                                            tint = LocalWorkspaceColors.current.success,
                                                                            modifier = Modifier.size(16.dp)
                                                                        )
                                                                    }
                                                                    Text(if (saved) "Saved!" else "Save Prompt")
                                                                }
                                                            }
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
                            }

                            item(key = "security_summary_card") {
                                AnimatedStaggerCard(index = 2) {
                                    val successColor = LocalWorkspaceColors.current.success
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                                        border = BorderStroke(1.dp, successColor.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .widthIn(max = 760.dp)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .drawBehind {
                                                drawCircle(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(successColor.copy(alpha = 0.12f), Color.Transparent),
                                                        center = Offset(42f, size.height / 2f),
                                                        radius = size.width * 0.42f
                                                    ),
                                                    radius = size.width * 0.42f,
                                                    center = Offset(42f, size.height / 2f)
                                                )
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = successColor.copy(alpha = 0.15f),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Lock,
                                                        contentDescription = null,
                                                        tint = successColor,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "On-Device Encrypted Storage",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "AES-256-GCM · ${threads.size} bots · ${openAiEndpoints.size} profiles · ${customSections.size} sections",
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
        }
            }
        }
    }

    // Dialogs for Routing & Profile Multi-Assign
    if (showAgentProfilesSheet) {
        CodingAgentProfilesSheet(
            agentProfiles = agentProfiles,
            threads = threads,
            initialEditKind = initialEditAgentKind,
            onSaveProfile = onSaveAgentProfile,
            onResetProfile = onResetAgentProfile,
            onApplyProfileToBots = onApplyAgentProfileToBots,
            onImportAvatarPhoto = onImportAgentAvatarPhoto,
            onDismiss = {
                showAgentProfilesSheet = false
                initialEditAgentKind = null
            }
        )
    }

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
    val reducedMotion = LocalReducedMotion.current
    val iconBg by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(220),
        label = "toggle_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "toggle_icon_tint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (checked && !reducedMotion) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 450f),
        label = "toggle_icon_scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = iconBg,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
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
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
        animationSpec = tween(220),
        label = "engine_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        animationSpec = tween(220),
        label = "engine_border"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(220),
        label = "engine_icon_bg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "engine_icon_fg"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "engine_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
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
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 480f)) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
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
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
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
