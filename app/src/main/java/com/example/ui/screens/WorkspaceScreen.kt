package com.example.ui.screens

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.FileScope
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
    onAttachApkUri: (android.net.Uri) -> Unit,
    onClearAttachment: () -> Unit,
    onClearAttachedApk: () -> Unit,
    onLoadInstalledApps: (Boolean) -> Unit,
    onAttachInstalledApp: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onRunTriage: (String?) -> Unit,
    onDismissError: () -> Unit,
    onCreateBot: (String, String, BotAvatarShape, Long, String, BotAvatarStyle, String?) -> Unit,
    onRunTerminalCommand: (String) -> Unit,
    onClearTerminalHistory: () -> Unit,
    onSelectFileScope: (FileScope) -> Unit,
    onRefreshWorkspaceFiles: () -> Unit,
    onOpenWorkspaceFile: (String) -> Unit,
    onCloseWorkspaceFile: () -> Unit,
    onSaveWorkspaceFile: (String, String) -> Unit,
    onDeleteWorkspaceFile: (String) -> Unit,
    onOpenHexFile: (String, FileScope) -> Unit,
    onImportBinaryUri: (android.net.Uri) -> Unit,
    onCreateEmptyHexBuffer: (String) -> Unit,
    onSaveHexBytes: (String, ByteArray, FileScope) -> Unit,
    onCloseHexFile: () -> Unit,
    onBrowseLiveUrl: (String) -> Unit,
    onAddBotMemory: (String, String, String) -> Unit,
    onDeleteBotMemory: (Long) -> Unit,
    onClearBotToolLogs: () -> Unit,
    onUpdateBotProfile: (String, String, String, BotAvatarShape, Long, String, BotAvatarStyle) -> Unit,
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
    onEnhanceBotMessage: (com.example.domain.model.ChatMessage) -> Unit = {},
    onPlanBotMessage: (com.example.domain.model.ChatMessage) -> Unit = {},
    onRegenerateBotMessage: (com.example.domain.model.ChatMessage) -> Unit = {},
    onSaveWorkflowAsSkill: (com.example.domain.model.ChatMessage, String, String) -> Unit = { _, _, _ -> },
    onExplainBotReasoning: (com.example.domain.model.ChatMessage) -> Unit = {},
    onForwardBotMessage: (com.example.domain.model.ChatMessage, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onStopGenerating: () -> Unit = {},
    onSaveCustomTemplate: (com.example.domain.model.CustomSlashTemplate) -> Unit = {},
    onDeleteCustomTemplate: (String) -> Unit = {},
    onExportReport: (com.example.domain.model.ReportFormat) -> Unit = {},
    onRunScript: (language: String, code: String, scriptPath: String?, saveFirst: Boolean) -> Unit = { _, _, _, _ -> },
    onClearScriptHistory: () -> Unit = {},
    onLoadScriptFile: (path: String, onLoaded: (String) -> Unit) -> Unit = { _, _ -> }
) {
    var showNotifications by remember { mutableStateOf(false) }
    var showCreateBotDialog by remember { mutableStateOf(false) }
    var pendingCreateSection by remember { mutableStateOf<String?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showInstalledAppsSheet by remember { mutableStateOf(false) }
    var showBotProfileSheet by remember { mutableStateOf(false) }
    var showDesktopScreen by remember { mutableStateOf(false) }
    var desktopInitialApp by remember { mutableStateOf(DesktopApp.TERMINAL) }
    var desktopPlayIntro by remember { mutableStateOf(true) }
    var desktopDecompilerSource by remember { mutableStateOf("") }
    var desktopDecompilerTrigger by remember { mutableStateOf(0) }
    var desktopScriptSource by remember { mutableStateOf("") }
    var desktopScriptLanguage by remember { mutableStateOf("python") }
    var desktopScriptTrigger by remember { mutableStateOf(0) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImageUri(uri)
        }
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachApkUri(uri)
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
                            thinkingThreadId = thinkingThreadId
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
                        attachedApk = uiState.attachedApk,
                        isInspectingApk = uiState.isInspectingApk,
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
                        onClearAttachedApk = onClearAttachedApk,
                        onOpenExtractedBinary = { bin ->
                            onOpenHexFile(bin.workspacePath, FileScope.BOT)
                            desktopInitialApp = DesktopApp.HEX_EDITOR
                            desktopPlayIntro = false
                            showDesktopScreen = true
                        },
                        onRunTriage = { onRunTriage(null) },
                        onClearThread = onClearActiveThread,
                        onSendMessage = onSendMessage,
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
                        onOpenCodeInDecompiler = { snippet ->
                            desktopDecompilerSource = snippet
                            desktopDecompilerTrigger++
                            desktopInitialApp = DesktopApp.DECOMPILER
                            desktopPlayIntro = false
                            showDesktopScreen = true
                        },
                        onRunCodeInConsole = { lang, code ->
                            desktopScriptLanguage = lang
                            desktopScriptSource = code
                            desktopScriptTrigger++
                            desktopInitialApp = DesktopApp.SCRIPT_CONSOLE
                            desktopPlayIntro = false
                            showDesktopScreen = true
                        },
                        customSlashTemplates = uiState.customSlashTemplates,
                        botSkills = uiState.activeMemories.filter { it.category.equals("skill", ignoreCase = true) },
                        onSaveCustomTemplate = onSaveCustomTemplate,
                        onDeleteCustomTemplate = onDeleteCustomTemplate,
                        onDeleteBotSkill = onDeleteBotMemory,
                        onExportReport = onExportReport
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
                            thinkingThreadId = drawerThinkingThreadId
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
                    attachedApk = uiState.attachedApk,
                    isInspectingApk = uiState.isInspectingApk,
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
                    onClearAttachedApk = onClearAttachedApk,
                    onOpenExtractedBinary = { bin ->
                        onOpenHexFile(bin.workspacePath, FileScope.BOT)
                        desktopInitialApp = DesktopApp.HEX_EDITOR
                        desktopPlayIntro = false
                        showDesktopScreen = true
                    },
                    onRunTriage = { onRunTriage(null) },
                    onClearThread = onClearActiveThread,
                    onSendMessage = onSendMessage,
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
                    onOpenCodeInDecompiler = { snippet ->
                        desktopDecompilerSource = snippet
                        desktopDecompilerTrigger++
                        desktopInitialApp = DesktopApp.DECOMPILER
                        desktopPlayIntro = false
                        showDesktopScreen = true
                    },
                    onRunCodeInConsole = { lang, code ->
                        desktopScriptLanguage = lang
                        desktopScriptSource = code
                        desktopScriptTrigger++
                        desktopInitialApp = DesktopApp.SCRIPT_CONSOLE
                        desktopPlayIntro = false
                        showDesktopScreen = true
                    },
                    customSlashTemplates = uiState.customSlashTemplates,
                    botSkills = uiState.activeMemories.filter { it.category.equals("skill", ignoreCase = true) },
                    onSaveCustomTemplate = onSaveCustomTemplate,
                    onDeleteCustomTemplate = onDeleteCustomTemplate,
                    onDeleteBotSkill = onDeleteBotMemory,
                    onExportReport = onExportReport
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
            onPickApk = {
                apkPickerLauncher.launch(
                    arrayOf(
                        "application/vnd.android.package-archive",
                        "application/octet-stream",
                        "*/*"
                    )
                )
            },
            onPickInstalledApp = {
                showInstalledAppsSheet = true
                onLoadInstalledApps(uiState.showSystemApps)
            },
            onPickImage = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onInsertSnippet = { snippet ->
                onSendMessage(snippet)
            },
            onRunTriage = { onRunTriage(null) },
            onDismiss = { showAttachSheet = false }
        )
    }

    if (showInstalledAppsSheet) {
        InstalledAppsSheet(
            apps = uiState.installedApps,
            isLoading = uiState.isLoadingApps,
            showSystemApps = uiState.showSystemApps,
            onToggleSystemApps = { includeSystem ->
                onLoadInstalledApps(includeSystem)
            },
            onRefresh = { onLoadInstalledApps(uiState.showSystemApps) },
            onSelectApp = { app -> onAttachInstalledApp(app.packageName) },
            onDismiss = { showInstalledAppsSheet = false }
        )
    }

    if (showCreateBotDialog) {
        CreateSpecialistBotDialog(
            customSections = uiState.customSections,
            initialSection = pendingCreateSection,
            onConfirm = onCreateBot,
            onDismiss = {
                showCreateBotDialog = false
                pendingCreateSection = null
            }
        )
    }

    val activeThread = uiState.activeThread
    val isBotActive = (uiState.aiState is com.example.ui.viewmodel.AiStreamState.Streaming &&
        uiState.aiState.threadId == activeThread?.id) ||
        uiState.computerState.isRunningCommand ||
        uiState.computerState.isBrowsing

    if (showBotProfileSheet && activeThread != null) {
        BotProfileSheet(
            thread = activeThread,
            memories = uiState.activeMemories,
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
            onUpdateProfile = { title, role, shape, accent, instruction, style ->
                onUpdateBotProfile(activeThread.id, title, role, shape, accent, instruction, style)
            },
            onOpenCrewOverview = onOpenCrewOverview,
            onOpenSettings = onOpenSettings,
            onClearThread = onClearActiveThread,
            onDismiss = { showBotProfileSheet = false }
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
            onOpenHexFile = onOpenHexFile,
            onImportBinaryUri = onImportBinaryUri,
            onCreateEmptyHexBuffer = onCreateEmptyHexBuffer,
            onSaveHexBytes = onSaveHexBytes,
            onCloseHexFile = onCloseHexFile,
            onAskBotAboutHexSlice = onSendMessage,
            onBrowseUrl = onBrowseLiveUrl,
            onAddMemory = onAddBotMemory,
            onDeleteMemory = onDeleteBotMemory,
            onClearToolLogs = onClearBotToolLogs,
            onSelectSpawnedBot = { id ->
                onSelectThread(id)
                showDesktopScreen = false
            },
            onDismiss = { showDesktopScreen = false },
            initialDecompilerSource = desktopDecompilerSource,
            initialDecompilerTrigger = desktopDecompilerTrigger,
            onRunScript = onRunScript,
            onClearScriptHistory = onClearScriptHistory,
            onLoadScriptFile = onLoadScriptFile,
            initialScriptSource = desktopScriptSource,
            initialScriptLanguage = desktopScriptLanguage,
            initialScriptTrigger = desktopScriptTrigger
        )
    }
}
