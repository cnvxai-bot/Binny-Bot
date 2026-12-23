package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.CreateSpecialistBotDialog
import com.example.ui.screens.CrewOverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.viewmodel.WorkspaceViewModel

object WorkspaceRoutes {
    const val ROUTE_WORKSPACE = "workspace"
    const val ROUTE_CREW = "crew"
    const val ROUTE_SETTINGS = "settings"
}

@Composable
fun BinnyLabApp(
    viewModel: WorkspaceViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showCrewCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = WorkspaceRoutes.ROUTE_WORKSPACE
        ) {
            composable(WorkspaceRoutes.ROUTE_WORKSPACE) {
                WorkspaceScreen(
                    uiState = uiState,
                    onSelectThread = viewModel::selectThread,
                    onSetFocusMode = viewModel::setFocusMode,
                    onToggleSearch = viewModel::toggleSearchVisibility,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onOpenCrewOverview = {
                        navController.navigate(WorkspaceRoutes.ROUTE_CREW) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSettings = {
                        navController.navigate(WorkspaceRoutes.ROUTE_SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onAttachImageUri = viewModel::attachImageFromUri,
                    onAttachApkUri = viewModel::attachApkFromUri,
                    onClearAttachment = viewModel::clearAttachedImage,
                    onClearAttachedApk = viewModel::clearAttachedApk,
                    onLoadInstalledApps = viewModel::loadInstalledApps,
                    onAttachInstalledApp = viewModel::attachInstalledApp,
                    onSendMessage = viewModel::sendMessage,
                    onRunTriage = viewModel::runStructuredTriage,
                    onDismissError = viewModel::dismissError,
                    onCreateBot = viewModel::createSpecialistBot,
                    onRunTerminalCommand = viewModel::runTerminalCommand,
                    onClearTerminalHistory = viewModel::clearTerminalHistory,
                    onSelectFileScope = viewModel::setFileScope,
                    onRefreshWorkspaceFiles = { viewModel.refreshWorkspaceFiles() },
                    onOpenWorkspaceFile = viewModel::openWorkspaceFile,
                    onCloseWorkspaceFile = viewModel::closeWorkspaceFile,
                    onSaveWorkspaceFile = viewModel::saveWorkspaceFile,
                    onDeleteWorkspaceFile = viewModel::deleteWorkspaceFile,
                    onOpenHexFile = viewModel::openFileInHexEditor,
                    onImportBinaryUri = viewModel::openBinaryUriInHexEditor,
                    onCreateEmptyHexBuffer = viewModel::createEmptyHexBuffer,
                    onSaveHexBytes = viewModel::saveHexFile,
                    onCloseHexFile = viewModel::closeHexFile,
                    onBrowseLiveUrl = viewModel::browseLiveUrl,
                    onAddBotMemory = viewModel::addBotMemory,
                    onDeleteBotMemory = viewModel::deleteBotMemory,
                    onClearBotToolLogs = viewModel::clearBotToolLogs,
                    onUpdateBotProfile = viewModel::updateBotProfile,
                    onSetBotNotificationsEnabled = viewModel::setBotNotificationsEnabled,
                    onClearActiveThread = viewModel::clearActiveThreadMessages,
                    onToggleSectionExpanded = viewModel::toggleSectionExpanded,
                    onAddCustomSection = viewModel::addCustomSection,
                    onDeleteCustomSection = viewModel::deleteCustomSection,
                    onMoveBotToSection = viewModel::moveBotToSection
                )
            }

            composable(WorkspaceRoutes.ROUTE_CREW) {
                CrewOverviewScreen(
                    threads = uiState.threads,
                    activeThreadId = uiState.activeThread?.id,
                    activeEngineLabel = uiState.activeEngineLabel,
                    customSections = uiState.customSections,
                    onSelectThread = { id ->
                        viewModel.selectThread(id)
                        navController.popBackStack()
                    },
                    onMoveBotToSection = viewModel::moveBotToSection,
                    onDelegateTask = { targetThreadId, task ->
                        viewModel.delegateTaskToBot(targetThreadId, task, openAfter = true)
                        navController.popBackStack()
                    },
                    onOpenCreateBot = { showCrewCreateDialog = true },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(WorkspaceRoutes.ROUTE_SETTINGS) {
                SettingsScreen(
                    activeThread = uiState.activeThread,
                    preferredModelTier = uiState.preferredModelTier,
                    activeOpenAiEndpointId = uiState.activeOpenAiEndpointId,
                    endpoints = uiState.endpoints,
                    endpointForm = uiState.endpointForm,
                    onSelectModelTier = viewModel::setModelTier,
                    onSelectOpenAiEndpoint = viewModel::selectOpenAiEndpoint,
                    onApplyPreset = viewModel::applyOpenAiPreset,
                    onEndpointTypeChange = { type ->
                        viewModel.updateEndpointForm(endpointType = type)
                    },
                    onEndpointFormChange = { name, url, modelName, apiKeyInput, clearStoredKey, timeout, header ->
                        viewModel.updateEndpointForm(
                            name = name,
                            url = url,
                            modelName = modelName,
                            apiKeyInput = apiKeyInput,
                            clearStoredApiKey = clearStoredKey,
                            timeoutMsText = timeout,
                            headerKey = header
                        )
                    },
                    onFetchModels = viewModel::fetchModelsForCurrentForm,
                    onValidateAndSaveEndpoint = viewModel::validateAndSaveEndpoint,
                    onProbeFormEndpoint = viewModel::probeCurrentFormEndpoint,
                    onProbeSavedEndpoint = viewModel::probeEndpoint,
                    onEditEndpoint = viewModel::loadEndpointIntoForm,
                    onDeleteEndpoint = viewModel::deleteEndpoint,
                    onResetForm = viewModel::resetEndpointForm,
                    onUpdateInstruction = viewModel::updateSystemInstruction,
                    onClearThread = viewModel::clearActiveThreadMessages,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 76.dp, start = 16.dp, end = 16.dp)
        )
    }

    if (showCrewCreateDialog) {
        CreateSpecialistBotDialog(
            customSections = uiState.customSections,
            onConfirm = { title, role, shape, accent, instruction, style, section ->
                viewModel.createSpecialistBot(title, role, shape, accent, instruction, style, section)
            },
            onDismiss = { showCrewCreateDialog = false }
        )
    }
}
