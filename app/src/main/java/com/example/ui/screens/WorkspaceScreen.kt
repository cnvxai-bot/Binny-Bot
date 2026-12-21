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
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarShape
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
    onCreateBot: (String, String, BotAvatarShape, Long, String) -> Unit,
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
    onClearBotToolLogs: () -> Unit
) {
    var showNotifications by remember { mutableStateOf(false) }
    var showCreateBotDialog by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showInstalledAppsSheet by remember { mutableStateOf(false) }
    var showComputerSheet by remember { mutableStateOf(false) }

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
                        WorkspaceSidebar(
                            threads = uiState.filteredThreads,
                            activeThreadId = uiState.activeThread?.id,
                            isSearchVisible = uiState.isSearchVisible,
                            searchQuery = uiState.searchQuery,
                            isSplitLayout = true,
                            onSelectThread = onSelectThread,
                            onEnterFocusMode = { onSetFocusMode(true) },
                            onOpenCrewOverview = onOpenCrewOverview,
                            onOpenNotifications = { showNotifications = true },
                            onToggleSearch = onToggleSearch,
                            onSearchQueryChange = onSearchQueryChange,
                            onOpenCreateBot = { showCreateBotDialog = true },
                            modifier = Modifier.width(310.dp)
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
                        onOpenCrewOverview = onOpenCrewOverview,
                        onOpenComputer = { showComputerSheet = true },
                        onOpenSpawnedBot = onSelectThread,
                        onOpenSettings = onOpenSettings,
                        onOpenAttachmentSheet = { showAttachSheet = true },
                        onClearAttachment = onClearAttachment,
                        onClearAttachedApk = onClearAttachedApk,
                        onRunTriage = { onRunTriage(null) },
                        onSendMessage = onSendMessage,
                        onDismissError = onDismissError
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
                        WorkspaceSidebar(
                            threads = uiState.filteredThreads,
                            activeThreadId = uiState.activeThread?.id,
                            isSearchVisible = uiState.isSearchVisible,
                            searchQuery = uiState.searchQuery,
                            isSplitLayout = false,
                            onSelectThread = { id ->
                                onSelectThread(id)
                                scope.launch { drawerState.close() }
                            },
                            onEnterFocusMode = {
                                scope.launch { drawerState.close() }
                                onSetFocusMode(true)
                            },
                            onOpenCrewOverview = {
                                scope.launch { drawerState.close() }
                                onOpenCrewOverview()
                            },
                            onOpenNotifications = { showNotifications = true },
                            onToggleSearch = onToggleSearch,
                            onSearchQueryChange = onSearchQueryChange,
                            onOpenCreateBot = { showCreateBotDialog = true }
                        )
                    }
                }
            ) {
                ChatThreadPane(
                    activeThread = uiState.activeThread,
                    activeEngineLabel = uiState.activeEngineLabel,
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
                    onOpenCrewOverview = onOpenCrewOverview,
                    onOpenComputer = { showComputerSheet = true },
                    onOpenSpawnedBot = onSelectThread,
                    onOpenSettings = onOpenSettings,
                    onOpenAttachmentSheet = { showAttachSheet = true },
                    onClearAttachment = onClearAttachment,
                    onClearAttachedApk = onClearAttachedApk,
                    onRunTriage = { onRunTriage(null) },
                    onSendMessage = onSendMessage,
                    onDismissError = onDismissError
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
            onConfirm = onCreateBot,
            onDismiss = { showCreateBotDialog = false }
        )
    }

    val activeThread = uiState.activeThread
    if (showComputerSheet && activeThread != null) {
        BotComputerSheet(
            thread = activeThread,
            computerState = uiState.computerState,
            memories = uiState.activeMemories,
            toolLogs = uiState.toolLogs,
            onRunCommand = onRunTerminalCommand,
            onClearTerminal = onClearTerminalHistory,
            onSelectFileScope = onSelectFileScope,
            onRefreshFiles = onRefreshWorkspaceFiles,
            onOpenFile = onOpenWorkspaceFile,
            onCloseFile = onCloseWorkspaceFile,
            onSaveFile = onSaveWorkspaceFile,
            onDeleteFile = onDeleteWorkspaceFile,
            onBrowseUrl = onBrowseLiveUrl,
            onAddMemory = onAddBotMemory,
            onDeleteMemory = onDeleteBotMemory,
            onClearToolLogs = onClearBotToolLogs,
            onSelectSpawnedBot = { id ->
                onSelectThread(id)
                showComputerSheet = false
            },
            onDismiss = { showComputerSheet = false }
        )
    }
}
