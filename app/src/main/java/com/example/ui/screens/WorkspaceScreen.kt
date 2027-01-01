package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.ChatMessage
import com.example.domain.model.CodeSnippetPayload
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.FileScope
import com.example.domain.model.ToolApprovalPolicy
import com.example.ui.components.CodeSnippetInspectorSheet
import com.example.ui.viewmodel.WorkspaceUiState
import kotlinx.coroutines.launch

@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    onSelectThread: (String) -> Unit,
    onSetFocusMode: (Boolean) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenCrewOverview: () -> Unit,
    onOpenSettings: () -> Unit,
    onAttachImageUri: (android.net.Uri) -> Unit,
    onClearAttachment: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRunTriage: (String?) -> Unit,
    onDismissError: () -> Unit,
    onCreateBot: (
        String,
        String,
        BotAvatarShape,
        Long,
        String,
        BotAvatarStyle,
        String?,
        String?,
        CodingAgentKind,
        String?,
        ToolApprovalPolicy
    ) -> Unit,
    onRunTerminalCommand: (String) -> Unit,
    onClearTerminalHistory: () -> Unit,
    onSelectFileScope: (FileScope) -> Unit,
    onRefreshWorkspaceFiles: () -> Unit,
    onOpenWorkspaceFile: (String) -> Unit,
    onCloseWorkspaceFile: () -> Unit,
    onSaveWorkspaceFile: (String, String) -> Unit,
    onDeleteWorkspaceFile: (String) -> Unit,
    onBrowseLiveUrl: (String) -> Unit,
    onAddBotMemory: (String, String, String) -> Unit,
    onDeleteBotMemory: (Long) -> Unit,
    onClearBotToolLogs: () -> Unit,
    onUpdateBotProfile: (
        String,
        String,
        String,
        BotAvatarShape,
        Long,
        String,
        BotAvatarStyle,
        CodingAgentKind?,
        String?,
        ToolApprovalPolicy?,
        List<String>?
    ) -> Unit,
    onSetBotNotificationsEnabled: (String, Boolean) -> Unit,
    onClearActiveThread: () -> Unit,
    onToggleSectionExpanded: (String) -> Unit,
    onAddCustomSection: (String) -> Unit,
    onDeleteCustomSection: (String) -> Unit,
    onMoveBotToSection: (String, String) -> Unit,
    onAssignEndpointToBot: (String, String?) -> Unit = { _, _ -> },
    onUpsertSectionWorkflow: (com.example.domain.model.SectionWorkflow) -> Unit = {},
    onRenameCustomSection: (String, String) -> Unit = { _, _ -> },
    onEditBotMessage: (Long, String) -> Unit = { _, _ -> },
    onEnhanceBotMessage: (ChatMessage) -> Unit = {},
    onPlanBotMessage: (ChatMessage) -> Unit = {},
    onRegenerateBotMessage: (ChatMessage) -> Unit = {},
    onSaveWorkflowAsSkill: (ChatMessage, String, String) -> Unit = { _, _, _ -> },
    onExplainBotReasoning: (ChatMessage) -> Unit = {},
    onForwardBotMessage: (ChatMessage, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onStopGenerating: () -> Unit = {},
    onSaveCustomTemplate: (com.example.domain.model.CustomSlashTemplate) -> Unit = {},
    onDeleteCustomTemplate: (String) -> Unit = {},
    onExportReport: (com.example.domain.model.ReportFormat) -> Unit = {},
    onRunScript: (language: String, code: String, scriptPath: String?, saveFirst: Boolean, envOverride: Map<String, String>) -> Unit = { _, _, _, _, _ -> },
    onClearScriptHistory: () -> Unit = {},
    onLoadScriptFile: (path: String, onLoaded: (String) -> Unit) -> Unit = { _, _ -> },
    onCreateGroupChat: (String, String, List<String>, Long, String, String?) -> Unit = { _, _, _, _, _, _ -> },
    onResolveToolApproval: (String, String, ApprovalResolution) -> Unit = { _, _, _ -> },
    onAskBotToReviewOrHelp: (String, ChatMessage?, String, Boolean) -> Unit = { _, _, _, _ -> },
    onStopGeneratingForThread: (String) -> Unit = {},
    onConnectRemoteComputer: (String, String, Boolean, String?, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDisconnectRemoteComputer: () -> Unit = {},
    onRefreshRemoteScreen: () -> Unit = {},
    onSendRemotePointer: (String, Float, Float) -> Unit = { _, _, _ -> },
    onSendRemoteKeyOrText: (String?, String?) -> Unit = { _, _ -> },
    onRunRemoteShell: (String) -> Unit = {},
    onRunCommandAndPostToChat: (String, Boolean) -> Unit = { _, _ -> },
    onSwitchBotAgentKind: (String, CodingAgentKind) -> Unit = { _, _ -> },
    onQuickConnectCodingAgent: (
        threadId: String,
        kind: CodingAgentKind,
        endpointName: String,
        rawUrl: String,
        modelName: String,
        apiKey: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetRealLinuxShellMode: (Boolean) -> Unit = {},
    onStopTerminalCommand: () -> Unit = {},
    onSaveAgentProfile: (com.example.domain.model.AgentProfileConfig, Boolean) -> Unit = { _, _ -> },
    onResetAgentProfile: (CodingAgentKind) -> Unit = {},
    onApplyAgentProfileToBots: (CodingAgentKind) -> Unit = {},
    onImportAgentAvatarPhoto: (CodingAgentKind, Uri, (String) -> Unit) -> Unit = { _, _, _ -> },
    onImportBotAvatarPhoto: (String, Uri) -> Unit = { _, _ -> },
    onRemoveBotAvatarPhoto: (String) -> Unit = {},
    onSetSandboxEnvVar: (String, String) -> Unit = { _, _ -> },
    onRemoveSandboxEnvVar: (String) -> Unit = {},
    onApplySandboxEnvVars: (Map<String, String>) -> Unit = {},
    onUnifiedSearchQueryChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var showNotifications by remember { mutableStateOf(false) }
    var showCreateBotDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showRunningBotsDialog by remember { mutableStateOf(false) }
    var reviewTargetState by remember { mutableStateOf<Pair<Boolean, ChatMessage?>>(false to null) }
    var pendingCreateSection by remember { mutableStateOf<String?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showBotProfileSheet by remember { mutableStateOf(false) }
    var showAgentHubSheet by remember { mutableStateOf(false) }
    var showAgentProfilesSheet by remember { mutableStateOf(false) }
    var initialEditAgentKind by remember { mutableStateOf<CodingAgentKind?>(null) }
    var showQuickCommandSheet by remember { mutableStateOf(false) }
    var showQuickReviewSheet by remember { mutableStateOf(false) }
    var quickInspectedSnippet by remember { mutableStateOf<CodeSnippetPayload?>(null) }
    var showDesktopScreen by remember { mutableStateOf(false) }
    var desktopInitialApp by remember { mutableStateOf(DesktopApp.TERMINAL) }
    var desktopPlayIntro by remember { mutableStateOf(true) }
    var desktopScriptSource by remember { mutableStateOf("") }
    var desktopScriptLanguage by remember { mutableStateOf("python") }
    var desktopScriptTrigger by remember { mutableStateOf(0) }
    var showUnifiedSearch by remember { mutableStateOf(false) }
    var askedNotificationOnce by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val ensureNotificationPermissionIfNeeded: () -> Unit = {
        if (!askedNotificationOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationOnce = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val pendingApprovalThreadIds = remember(uiState.pendingApprovals) {
        uiState.pendingApprovals.map { it.threadId }.toSet()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImageUri(uri)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        val isSplitLayout = maxWidth >= 680.dp

        if (isSplitLayout) {
            BackHandler(enabled = uiState.isFocusMode) {
                onSetFocusMode(false)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = !uiState.isFocusMode) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        val thinkingThreadId = when (val ai = uiState.aiState) {
                            is com.example.ui.viewmodel.AiStreamState.Streaming -> ai.threadId
                            is com.example.ui.viewmodel.AiStreamState.Loading -> uiState.activeThread?.id
                            else -> null
                        }
                        WorkspaceSidebar(
                            threads = uiState.filteredThreads,
                            activeThreadId = uiState.activeThread?.id,
                            isSearchVisible = uiState.isSearchVisible,
                            searchQuery = uiState.searchQuery,
                            customSections = uiState.customSections,
                            expandedSections = uiState.expandedSections,
                            onSelectThread = onSelectThread,
                            onOpenCrewOverview = onOpenCrewOverview,
                            onOpenNotifications = { showNotifications = true },
                            onOpenComputerTerminal = {
                                desktopInitialApp = DesktopApp.TERMINAL
                                desktopPlayIntro = false
                                showDesktopScreen = true
                            },
                            onOpenSettings = onOpenSettings,
                            onToggleSearch = onToggleSearch,
                            onSearchQueryChange = onSearchQueryChange,
                            onOpenCreateBot = { section ->
                                pendingCreateSection = section
                                showCreateBotDialog = true
                            },
                            onToggleSectionExpanded = onToggleSectionExpanded,
                            onAddCustomSection = onAddCustomSection,
                            onDeleteCustomSection = onDeleteCustomSection,
                            onMoveBotToSection = onMoveBotToSection,
                            endpoints = uiState.endpoints,
                            sectionWorkflows = uiState.sectionWorkflows,
                            globalActiveOpenAiId = uiState.activeOpenAiEndpointId,
                            globalGeminiTier = uiState.preferredModelTier,
                            onAssignEndpointToBot = onAssignEndpointToBot,
                            onUpsertSectionWorkflow = onUpsertSectionWorkflow,
                            onRenameCustomSection = onRenameCustomSection,
                            modifier = Modifier.width(320.dp),
                            thinkingThreadId = thinkingThreadId,
                            runningThreadIds = uiState.runningThreadIds,
                            pendingApprovalThreadIds = pendingApprovalThreadIds,
                            onOpenCreateGroupChat = { showCreateGroupDialog = true },
                            onOpenUnifiedSearch = {
                                if (uiState.searchQuery.isNotBlank() && uiState.unifiedSearchState.query.isBlank()) {
                                    onUnifiedSearchQueryChange(uiState.searchQuery)
                                }
                                showUnifiedSearch = true
                            }
                        )
                        VerticalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    ChatThreadPane(
                        activeThread = uiState.activeThread,
                        activeEngineLabel = uiState.activeEngineLabel,
                        activeEndpointDisplayUrl = uiState.activeEndpointDisplayUrl,
                        activeEndpointIsCustom = uiState.activeEndpointIsCustom,
                        messages = uiState.messages,
                        aiState = uiState.aiState,
                        isTriageRunning = uiState.isTriageRunning,
                        attachedBitmap = uiState.attachedImageBitmap,
                        isFocusMode = uiState.isFocusMode,
                        isSplitLayout = true,
                        onToggleFocusMode = onSetFocusMode,
                        onOpenMobileMenu = {},
                        onOpenBotProfile = { showBotProfileSheet = true },
                        onOpenCrewOverview = onOpenCrewOverview,
                        onOpenComputer = {
                            desktopInitialApp = DesktopApp.TERMINAL
                            desktopPlayIntro = true
                            showDesktopScreen = true
                        },
                        onOpenSpawnedBot = onSelectThread,
                        onOpenSettings = onOpenSettings,
                        onOpenAttachmentSheet = { showAttachSheet = true },
                        onClearAttachment = onClearAttachment,
                        onRunTriage = { onRunTriage(null) },
                        onClearThread = onClearActiveThread,
                        onSendMessage = { text ->
                            ensureNotificationPermissionIfNeeded()
                            onSendMessage(text)
                        },
                        onDismissError = onDismissError,
                        autoScrollStreaming = uiState.autoScrollStreaming,
                        messageTransformState = uiState.messageTransformState,
                        onEditBotMessage = onEditBotMessage,
                        onEnhanceBotMessage = onEnhanceBotMessage,
                        onPlanBotMessage = onPlanBotMessage,
                        onRegenerateBotMessage = onRegenerateBotMessage,
                        onSaveWorkflowAsSkill = onSaveWorkflowAsSkill,
                        onExplainBotReasoning = onExplainBotReasoning,
                        availableBots = uiState.threads,
                        onForwardBotMessage = onForwardBotMessage,
                        onStopGenerating = onStopGenerating,
                        onRunCodeInConsole = { lang, code ->
                            desktopScriptLanguage = lang
                            desktopScriptSource = code
                            desktopScriptTrigger++
                            desktopInitialApp = DesktopApp.SCRIPT_CONSOLE
                            desktopPlayIntro = false
                            showDesktopScreen = true
                        },
                        onSaveSnippetToWorkspace = onSaveWorkspaceFile,
                        customSlashTemplates = uiState.customSlashTemplates,
                        botSkills = uiState.activeMemories.filter { it.category.equals("skill", ignoreCase = true) },
                        onSaveCustomTemplate = onSaveCustomTemplate,
                        onDeleteCustomTemplate = onDeleteCustomTemplate,
                        onDeleteBotSkill = onDeleteBotMemory,
                        onExportReport = onExportReport,
                        runningThreadIds = uiState.runningThreadIds,
                        pendingApprovals = uiState.pendingApprovals,
                        onResolveToolApproval = onResolveToolApproval,
                        onOpenRunningBots = { showRunningBotsDialog = true },
                        onAskReviewHelp = { replyMsg ->
                            reviewTargetState = true to replyMsg
                        },
                        onOpenAgentHub = { showAgentHubSheet = true },
                        onOpenQuickCommand = { showQuickCommandSheet = true },
                        onOpenQuickReview = { showQuickReviewSheet = true }
                    )
                }
            }
        } else {
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            BackHandler(enabled = drawerState.isOpen || uiState.isFocusMode) {
                if (drawerState.isOpen) {
                    scope.launch { drawerState.close() }
                } else if (uiState.isFocusMode) {
                    onSetFocusMode(false)
                }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !uiState.isFocusMode,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(310.dp)
                    ) {
                        val drawerThinkingThreadId = when (val ai = uiState.aiState) {
                            is com.example.ui.viewmodel.AiStreamState.Streaming -> ai.threadId
                            is com.example.ui.viewmodel.AiStreamState.Loading -> uiState.activeThread?.id
                            else -> null
                        }
                        WorkspaceSidebar(
                            threads = uiState.filteredThreads,
                            activeThreadId = uiState.activeThread?.id,
                            isSearchVisible = uiState.isSearchVisible,
                            searchQuery = uiState.searchQuery,
                            customSections = uiState.customSections,
                            expandedSections = uiState.expandedSections,
                            onSelectThread = { id ->
                                onSelectThread(id)
                                scope.launch { drawerState.close() }
                            },
                            onOpenCrewOverview = {
                                scope.launch { drawerState.close() }
                                onOpenCrewOverview()
                            },
                            onOpenNotifications = { showNotifications = true },
                            onOpenComputerTerminal = {
                                scope.launch { drawerState.close() }
                                desktopInitialApp = DesktopApp.TERMINAL
                                desktopPlayIntro = false
                                showDesktopScreen = true
                            },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            },
                            onToggleSearch = onToggleSearch,
                            onSearchQueryChange = onSearchQueryChange,
                            onOpenCreateBot = { section ->
                                pendingCreateSection = section
                                showCreateBotDialog = true
                            },
                            onToggleSectionExpanded = onToggleSectionExpanded,
                            onAddCustomSection = onAddCustomSection,
                            onDeleteCustomSection = onDeleteCustomSection,
                            onMoveBotToSection = onMoveBotToSection,
                            endpoints = uiState.endpoints,
                            sectionWorkflows = uiState.sectionWorkflows,
                            globalActiveOpenAiId = uiState.activeOpenAiEndpointId,
                            globalGeminiTier = uiState.preferredModelTier,
                            onAssignEndpointToBot = onAssignEndpointToBot,
                            onUpsertSectionWorkflow = onUpsertSectionWorkflow,
                            onRenameCustomSection = onRenameCustomSection,
                            thinkingThreadId = drawerThinkingThreadId,
                            runningThreadIds = uiState.runningThreadIds,
                            pendingApprovalThreadIds = pendingApprovalThreadIds,
                            onOpenCreateGroupChat = {
                                scope.launch { drawerState.close() }
                                showCreateGroupDialog = true
                            },
                            onOpenUnifiedSearch = {
                                scope.launch { drawerState.close() }
                                if (uiState.searchQuery.isNotBlank() && uiState.unifiedSearchState.query.isBlank()) {
                                    onUnifiedSearchQueryChange(uiState.searchQuery)
                                }
                                showUnifiedSearch = true
                            }
                        )
                    }
                }
            ) {
                ChatThreadPane(
                    activeThread = uiState.activeThread,
                    activeEngineLabel = uiState.activeEngineLabel,
                    activeEndpointDisplayUrl = uiState.activeEndpointDisplayUrl,
                    activeEndpointIsCustom = uiState.activeEndpointIsCustom,
                    messages = uiState.messages,
                    aiState = uiState.aiState,
                    isTriageRunning = uiState.isTriageRunning,
                    attachedBitmap = uiState.attachedImageBitmap,
                    isFocusMode = uiState.isFocusMode,
                    isSplitLayout = false,
                    onToggleFocusMode = onSetFocusMode,
                    onOpenMobileMenu = { scope.launch { drawerState.open() } },
                    onOpenBotProfile = { showBotProfileSheet = true },
                    onOpenCrewOverview = onOpenCrewOverview,
                    onOpenComputer = {
                        desktopInitialApp = DesktopApp.TERMINAL
                        desktopPlayIntro = true
                        showDesktopScreen = true
                    },
                    onOpenSpawnedBot = onSelectThread,
                    onOpenSettings = onOpenSettings,
                    onOpenAttachmentSheet = { showAttachSheet = true },
                    onClearAttachment = onClearAttachment,
                    onRunTriage = { onRunTriage(null) },
                    onClearThread = onClearActiveThread,
                    onSendMessage = { text ->
                        ensureNotificationPermissionIfNeeded()
                        onSendMessage(text)
                    },
                    onDismissError = onDismissError,
                    autoScrollStreaming = uiState.autoScrollStreaming,
                    messageTransformState = uiState.messageTransformState,
                    onEditBotMessage = onEditBotMessage,
                    onEnhanceBotMessage = onEnhanceBotMessage,
                    onPlanBotMessage = onPlanBotMessage,
                    onRegenerateBotMessage = onRegenerateBotMessage,
                    onSaveWorkflowAsSkill = onSaveWorkflowAsSkill,
                    onExplainBotReasoning = onExplainBotReasoning,
                    availableBots = uiState.threads,
                    onForwardBotMessage = onForwardBotMessage,
                    onStopGenerating = onStopGenerating,
                    onRunCodeInConsole = { lang, code ->
                        desktopScriptLanguage = lang
                        desktopScriptSource = code
                        desktopScriptTrigger++
                        desktopInitialApp = DesktopApp.SCRIPT_CONSOLE
                        desktopPlayIntro = false
                        showDesktopScreen = true
                    },
                    onSaveSnippetToWorkspace = onSaveWorkspaceFile,
                    customSlashTemplates = uiState.customSlashTemplates,
                    botSkills = uiState.activeMemories.filter { it.category.equals("skill", ignoreCase = true) },
                    onSaveCustomTemplate = onSaveCustomTemplate,
                    onDeleteCustomTemplate = onDeleteCustomTemplate,
                    onDeleteBotSkill = onDeleteBotMemory,
                    onExportReport = onExportReport,
                    runningThreadIds = uiState.runningThreadIds,
                    pendingApprovals = uiState.pendingApprovals,
                    onResolveToolApproval = onResolveToolApproval,
                    onOpenRunningBots = { showRunningBotsDialog = true },
                    onAskReviewHelp = { replyMsg ->
                        reviewTargetState = true to replyMsg
                    },
                    onOpenAgentHub = { showAgentHubSheet = true },
                    onOpenQuickCommand = { showQuickCommandSheet = true },
                    onOpenQuickReview = { showQuickReviewSheet = true }
                )
            }
        }
    }

    if (showNotifications) {
        NotificationsSheet(
            events = uiState.activityFeed,
            onDismiss = { showNotifications = false }
        )
    }

    if (showAttachSheet) {
        AttachContextSheet(
            onPickImage = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onInsertSnippet = { snippet ->
                onSendMessage(snippet)
            },
            onRunTriage = { onRunTriage(null) },
            onOpenAgentHub = { showAgentHubSheet = true },
            onOpenQuickCommand = { showQuickCommandSheet = true },
            onOpenQuickReview = { showQuickReviewSheet = true },
            onDismiss = { showAttachSheet = false }
        )
    }

    if (showCreateBotDialog) {
        CreateSpecialistBotDialog(
            customSections = uiState.customSections,
            initialSection = pendingCreateSection,
            onConfirm = { title, role, shape, accent, instruction, style, section, agentKind, workspaceFolder, approvalPolicy ->
                onCreateBot(
                    title,
                    role,
                    shape,
                    accent,
                    instruction,
                    style,
                    section,
                    null,
                    agentKind,
                    workspaceFolder,
                    approvalPolicy
                )
            },
            onDismiss = {
                showCreateBotDialog = false
                pendingCreateSection = null
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupChatDialog(
            availableBots = uiState.threads,
            onConfirm = { title, subtitle, memberIds, accentHex, instructions, workspaceFolder ->
                onCreateGroupChat(title, subtitle, memberIds, accentHex, instructions, workspaceFolder)
                showCreateGroupDialog = false
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    if (showRunningBotsDialog) {
        RunningBotsDialog(
            threads = uiState.threads,
            runningThreadIds = uiState.runningThreadIds,
            threadAiStates = uiState.threadStreamStates,
            onSelectThread = onSelectThread,
            onStopThread = onStopGeneratingForThread,
            onDismiss = { showRunningBotsDialog = false }
        )
    }

    val activeThread = uiState.activeThread
    if (reviewTargetState.first && activeThread != null) {
        val helperCandidates = uiState.threads.filter { it.id != activeThread.id && !it.isGroup }
        AskBotReviewHelpDialog(
            activeThreadTitle = activeThread.title,
            availableBots = helperCandidates,
            excerpt = reviewTargetState.second?.content,
            onConfirm = { helperBotId, modeLabel, customNote, _ ->
                ensureNotificationPermissionIfNeeded()
                val note = if (customNote.isBlank()) modeLabel else "$modeLabel: $customNote"
                onAskBotToReviewOrHelp(helperBotId, reviewTargetState.second, note, false)
                reviewTargetState = false to null
            },
            onDismiss = { reviewTargetState = false to null }
        )
    }

    val isBotActive = (activeThread?.id in uiState.runningThreadIds) ||
        uiState.computerState.isRunningCommand ||
        uiState.computerState.isBrowsing

    if (showBotProfileSheet && activeThread != null) {
        BotProfileSheet(
            thread = activeThread,
            memories = uiState.activeMemories,
            availableBots = uiState.threads,
            customSections = uiState.customSections,
            computerStatusLabel = if (isBotActive) {
                stringResource(R.string.computer_status_active)
            } else {
                stringResource(R.string.computer_status_idle)
            },
            isComputerActive = isBotActive,
            notificationsEnabled = activeThread.id !in uiState.mutedBotIds,
            onOpenComputer = { app, playIntro ->
                desktopInitialApp = app
                desktopPlayIntro = playIntro
                showDesktopScreen = true
            },
            onToggleNotifications = { enabled ->
                if (enabled) ensureNotificationPermissionIfNeeded()
                onSetBotNotificationsEnabled(activeThread.id, enabled)
            },
            onMoveToSection = { targetSection ->
                onMoveBotToSection(activeThread.id, targetSection)
            },
            endpoints = uiState.endpoints,
            activeEngineLabel = uiState.activeEngineLabel,
            inheritedEndpointLabel = if (uiState.activeOpenAiEndpointId != null) {
                uiState.endpoints.find { it.id == uiState.activeOpenAiEndpointId }?.name ?: uiState.preferredModelTier.displayName
            } else {
                uiState.preferredModelTier.displayName
            },
            onAssignEndpoint = { epId ->
                onAssignEndpointToBot(activeThread.id, epId)
            },
            onUpdateProfile = { title, role, shape, accent, instruction, style, agentKind, workspaceFolder, approvalPolicy, groupMembers ->
                onUpdateBotProfile(
                    activeThread.id,
                    title,
                    role,
                    shape,
                    accent,
                    instruction,
                    style,
                    agentKind,
                    workspaceFolder,
                    approvalPolicy,
                    groupMembers
                )
            },
            onOpenCrewOverview = onOpenCrewOverview,
            onOpenSettings = onOpenSettings,
            onClearThread = onClearActiveThread,
            onDismiss = { showBotProfileSheet = false },
            agentProfiles = uiState.agentProfiles,
            onUploadAvatarPhoto = { uri -> onImportBotAvatarPhoto(activeThread.id, uri) },
            onRemoveAvatarPhoto = { onRemoveBotAvatarPhoto(activeThread.id) },
            onOpenAgentProfiles = { kind ->
                initialEditAgentKind = kind
                showAgentProfilesSheet = true
            }
        )
    }

    if (showDesktopScreen && activeThread != null) {
        BotDesktopScreen(
            thread = activeThread,
            initialApp = desktopInitialApp,
            playConnectionIntro = desktopPlayIntro,
            computerState = uiState.computerState,
            memories = uiState.activeMemories,
            toolLogs = uiState.toolLogs,
            isBotStreaming = isBotActive,
            onRunCommand = onRunTerminalCommand,
            onClearTerminal = onClearTerminalHistory,
            onSelectFileScope = onSelectFileScope,
            onRefreshFiles = onRefreshWorkspaceFiles,
            onOpenFile = onOpenWorkspaceFile,
            onCloseFile = onCloseWorkspaceFile,
            onSaveFile = onSaveWorkspaceFile,
            onDeleteFile = onDeleteWorkspaceFile,
            onAskBotAboutSnippet = onSendMessage,
            onBrowseUrl = onBrowseLiveUrl,
            onAddMemory = onAddBotMemory,
            onDeleteMemory = onDeleteBotMemory,
            onClearToolLogs = onClearBotToolLogs,
            onSelectSpawnedBot = { id ->
                onSelectThread(id)
                showDesktopScreen = false
            },
            onDismiss = { showDesktopScreen = false },
            onRunScript = onRunScript,
            onClearScriptHistory = onClearScriptHistory,
            onLoadScriptFile = onLoadScriptFile,
            initialScriptSource = desktopScriptSource,
            initialScriptLanguage = desktopScriptLanguage,
            initialScriptTrigger = desktopScriptTrigger,
            remoteDesktopState = uiState.remoteDesktopState,
            onConnectRemoteComputer = onConnectRemoteComputer,
            onDisconnectRemoteComputer = onDisconnectRemoteComputer,
            onRefreshRemoteScreen = onRefreshRemoteScreen,
            onSendRemotePointer = onSendRemotePointer,
            onSendRemoteKeyOrText = onSendRemoteKeyOrText,
            onRunRemoteShell = onRunRemoteShell,
            onSetRealLinuxShellMode = onSetRealLinuxShellMode,
            onStopTerminalCommand = onStopTerminalCommand,
            onSetSandboxEnvVar = onSetSandboxEnvVar,
            onRemoveSandboxEnvVar = onRemoveSandboxEnvVar,
            onApplySandboxEnvVars = onApplySandboxEnvVars
        )
    }

    if (showAgentHubSheet && activeThread != null) {
        QuickCodingAgentSheet(
            activeThread = activeThread,
            activeEngineLabel = uiState.activeEngineLabel,
            endpoints = uiState.endpoints,
            onSwitchAgentKind = { kind -> onSwitchBotAgentKind(activeThread.id, kind) },
            onAssignExistingEndpoint = { epId -> onAssignEndpointToBot(activeThread.id, epId) },
            onQuickConnectEndpoint = { kind, name, url, model, apiKey, onError, onSuccess ->
                onQuickConnectCodingAgent(activeThread.id, kind, name, url, model, apiKey, onError, onSuccess)
            },
            onOpenSettings = onOpenSettings,
            onDismiss = { showAgentHubSheet = false },
            agentProfiles = uiState.agentProfiles,
            onOpenProfilesSheet = { kind ->
                initialEditAgentKind = kind
                showAgentProfilesSheet = true
            }
        )
    }

    if (showAgentProfilesSheet) {
        CodingAgentProfilesSheet(
            agentProfiles = uiState.agentProfiles,
            threads = uiState.threads,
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

    if (showQuickCommandSheet && activeThread != null) {
        QuickCommandSheet(
            botTitle = activeThread.title,
            isRunning = uiState.computerState.isRunningCommand,
            lastResult = uiState.computerState.terminalHistory.lastOrNull(),
            onRunCommand = { cmd, postToChat ->
                onRunCommandAndPostToChat(cmd, postToChat)
            },
            onOpenFullTerminal = {
                desktopInitialApp = DesktopApp.TERMINAL
                desktopPlayIntro = false
                showDesktopScreen = true
            },
            onDismiss = { showQuickCommandSheet = false }
        )
    }

    if (showQuickReviewSheet && activeThread != null) {
        QuickCodeReviewSheet(
            botTitle = activeThread.title,
            onInspectSnippet = { lang, code ->
                quickInspectedSnippet = CodeSnippetPayload(languageTag = lang, code = code)
            },
            onAskBotReview = { prompt ->
                ensureNotificationPermissionIfNeeded()
                onSendMessage(prompt)
            },
            onDismiss = { showQuickReviewSheet = false }
        )
    }

    quickInspectedSnippet?.let { snippet ->
        CodeSnippetInspectorSheet(
            snippet = snippet,
            onDismiss = { quickInspectedSnippet = null },
            onSaveToWorkspace = onSaveWorkspaceFile,
            onRunInConsole = { lang, code ->
                desktopScriptLanguage = lang
                desktopScriptSource = code
                desktopScriptTrigger++
                desktopInitialApp = DesktopApp.SCRIPT_CONSOLE
                desktopPlayIntro = false
                showDesktopScreen = true
            },
            onAskBotReverseEngineer = { prompt ->
                ensureNotificationPermissionIfNeeded()
                onSendMessage(prompt)
            }
        )
    }

    if (showUnifiedSearch) {
        UnifiedSearchSheet(
            searchState = uiState.unifiedSearchState,
            onQueryChange = onUnifiedSearchQueryChange,
            onSelectBot = { botId ->
                onSelectThread(botId)
            },
            onSelectMessageHit = { hit ->
                onSelectThread(hit.threadId)
            },
            onSelectFileHit = { hit ->
                if (hit.scope == FileScope.BOT) {
                    onSelectThread(hit.threadId)
                }
                onSelectFileScope(hit.scope)
                onOpenWorkspaceFile(hit.relativePath)
                desktopInitialApp = DesktopApp.FILES
                desktopPlayIntro = false
                showDesktopScreen = true
            },
            onSelectToolLogHit = { hit ->
                onSelectThread(hit.threadId)
                desktopInitialApp = DesktopApp.TERMINAL
                desktopPlayIntro = false
                showDesktopScreen = true
            },
            onDismiss = { showUnifiedSearch = false }
        )
    }
}
