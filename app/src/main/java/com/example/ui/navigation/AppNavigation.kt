package com.example.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.content.Intent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.LocalHapticsEnabled
import com.example.ui.components.LocalReducedMotion
import com.example.ui.screens.CreateSpecialistBotDialog
import com.example.ui.screens.CrewOverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StartupSplashOverlay
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.viewmodel.WorkspaceViewModel

object WorkspaceRoutes {
    const val ROUTE_WORKSPACE = "workspace"
    const val ROUTE_CREW = "crew"
    const val ROUTE_SETTINGS = "settings"
}

@Composable
fun BinnyLabApp(
    initialThreadId: String? = null,
    onConsumedInitialThread: () -> Unit = {},
    viewModel: WorkspaceViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showCrewCreateDialog by remember { mutableStateOf(false) }
    var showStartupSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(initialThreadId) {
        if (!initialThreadId.isNullOrBlank()) {
            viewModel.selectThread(initialThreadId)
            navController.popBackStack(WorkspaceRoutes.ROUTE_WORKSPACE, inclusive = false)
            onConsumedInitialThread()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.shareReportEvents.collect { report ->
            runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = report.format.mimeType
                    putExtra(Intent.EXTRA_SUBJECT, report.title)
                    putExtra(Intent.EXTRA_TEXT, report.content)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share ${report.title}"))
            }
        }
    }

    CompositionLocalProvider(
        LocalHapticsEnabled provides uiState.hapticsEnabled,
        LocalReducedMotion provides uiState.reducedMotion
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val reduced = uiState.reducedMotion
            NavHost(
                navController = navController,
                startDestination = WorkspaceRoutes.ROUTE_WORKSPACE,
                enterTransition = {
                    if (reduced) EnterTransition.None
                    else fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 12 }
                },
                exitTransition = {
                    if (reduced) ExitTransition.None
                    else fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 16 }
                },
                popEnterTransition = {
                    if (reduced) EnterTransition.None
                    else fadeIn(tween(160)) + slideInHorizontally(tween(200)) { -it / 16 }
                },
                popExitTransition = {
                    if (reduced) ExitTransition.None
                    else fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { it / 12 }
                }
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
                        onClearAttachment = viewModel::clearAttachedImage,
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
                        onMoveBotToSection = viewModel::moveBotToSection,
                        onAssignEndpointToBot = viewModel::assignEndpointToBot,
                        onUpsertSectionWorkflow = viewModel::upsertSectionWorkflow,
                        onRenameCustomSection = viewModel::renameCustomSection,
                        onEditBotMessage = viewModel::editBotMessage,
                        onEnhanceBotMessage = viewModel::enhanceBotMessage,
                        onPlanBotMessage = viewModel::planBotMessage,
                        onRegenerateBotMessage = viewModel::regenerateBotMessage,
                        onSaveWorkflowAsSkill = viewModel::saveWorkflowAsSkill,
                        onExplainBotReasoning = viewModel::explainBotMessageReasoning,
                        onForwardBotMessage = viewModel::forwardBotMessage,
                        onStopGenerating = viewModel::stopGenerating,
                        onSaveCustomTemplate = viewModel::saveCustomSlashTemplate,
                        onDeleteCustomTemplate = viewModel::deleteCustomSlashTemplate,
                        onExportReport = viewModel::exportActiveThreadReport,
                        onRunScript = viewModel::runScriptInConsole,
                        onClearScriptHistory = viewModel::clearScriptHistory,
                        onLoadScriptFile = viewModel::readWorkspaceScript,
                        onCreateGroupChat = viewModel::createGroupChat,
                        onResolveToolApproval = viewModel::resolveToolApproval,
                        onAskBotToReviewOrHelp = viewModel::askBotToReviewOrHelp,
                        onStopGeneratingForThread = { id -> viewModel.stopGenerating(id) },
                        onConnectRemoteComputer = viewModel::connectRemoteComputer,
                        onDisconnectRemoteComputer = viewModel::disconnectRemoteComputer,
                        onRefreshRemoteScreen = viewModel::refreshRemoteScreenNow,
                        onSendRemotePointer = viewModel::sendRemotePointerEvent,
                        onSendRemoteKeyOrText = viewModel::sendRemoteKeyOrText,
                        onRunRemoteShell = viewModel::runRemoteShellCommand,
                        onRunCommandAndPostToChat = { cmd, postToChat ->
                            viewModel.runCommandAndPostToChat(cmd, postToChat)
                        },
                        onSwitchBotAgentKind = viewModel::switchBotAgentKind,
                        onQuickConnectCodingAgent = viewModel::quickConnectCodingAgent,
                        onSetRealLinuxShellMode = viewModel::setRealLinuxShellMode,
                        onStopTerminalCommand = viewModel::stopTerminalCommand,
                        onSaveAgentProfile = viewModel::saveAgentProfile,
                        onResetAgentProfile = viewModel::resetAgentProfile,
                        onApplyAgentProfileToBots = viewModel::applyAgentProfileToMatchingBots,
                        onImportAgentAvatarPhoto = viewModel::importAgentAvatarPhoto,
                        onImportBotAvatarPhoto = viewModel::importBotAvatarPhoto,
                        onRemoveBotAvatarPhoto = viewModel::removeBotAvatarPhoto,
                        onSetSandboxEnvVar = viewModel::setSandboxEnvVar,
                        onRemoveSandboxEnvVar = viewModel::removeSandboxEnvVar,
                        onApplySandboxEnvVars = viewModel::setSandboxEnvVars,
                        onUnifiedSearchQueryChange = viewModel::updateUnifiedSearchQuery
                    )
                }

                composable(WorkspaceRoutes.ROUTE_CREW) {
                    CrewOverviewScreen(
                        threads = uiState.threads,
                        activeThreadId = uiState.activeThread?.id,
                        activeEngineLabel = uiState.activeEngineLabel,
                        runningThreadIds = uiState.runningThreadIds,
                        customSections = uiState.customSections,
                        endpoints = uiState.endpoints,
                        sectionWorkflows = uiState.sectionWorkflows,
                        globalActiveOpenAiId = uiState.activeOpenAiEndpointId,
                        globalGeminiTier = uiState.preferredModelTier,
                        memoryCountsByThread = uiState.memoryCountsByThread,
                        skillCountsByThread = uiState.skillCountsByThread,
                        workflowRunState = uiState.workflowRunState,
                        onSelectThread = { id ->
                            viewModel.selectThread(id)
                            navController.popBackStack()
                        },
                        onMoveBotToSection = viewModel::moveBotToSection,
                        onDelegateTask = { targetThreadId, task ->
                            viewModel.delegateTaskToBot(targetThreadId, task, openAfter = true)
                            navController.popBackStack()
                        },
                        onAskBotToReviewOrHelp = { targetBotId, focusNote ->
                            viewModel.askBotToReviewOrHelp(
                                reviewerBotId = targetBotId,
                                requestNote = focusNote,
                                openReviewerAfter = false
                            )
                            navController.popBackStack()
                        },
                        onUpsertSectionWorkflow = viewModel::upsertSectionWorkflow,
                        onRunSectionWorkflow = viewModel::runSectionWorkflow,
                        onStopSectionWorkflow = viewModel::stopSectionWorkflow,
                        onHandoffBotToBot = viewModel::handoffBotToBot,
                        onOpenCreateBot = { showCrewCreateDialog = true },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(WorkspaceRoutes.ROUTE_SETTINGS) {
                    SettingsScreen(
                        activeThread = uiState.activeThread,
                        threads = uiState.threads,
                        preferredModelTier = uiState.preferredModelTier,
                        activeOpenAiEndpointId = uiState.activeOpenAiEndpointId,
                        activeEngineLabel = uiState.activeEngineLabel,
                        activeEngineSource = uiState.activeEngineSource,
                        endpoints = uiState.endpoints,
                        customSections = uiState.customSections,
                        sectionWorkflows = uiState.sectionWorkflows,
                        botEndpointAssignments = uiState.botEndpointAssignments,
                        hapticsEnabled = uiState.hapticsEnabled,
                        reducedMotion = uiState.reducedMotion,
                        autoScrollStreaming = uiState.autoScrollStreaming,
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
                        onProbeAllEndpoints = viewModel::probeAllEndpoints,
                        onDuplicateEndpoint = viewModel::duplicateEndpoint,
                        onAssignProfileToBots = viewModel::assignEndpointToBots,
                        onAssignEndpointToBot = viewModel::assignEndpointToBot,
                        onMoveBotToSection = viewModel::moveBotToSection,
                        onAddCustomSection = viewModel::addCustomSection,
                        onDeleteCustomSection = viewModel::deleteCustomSection,
                        onUpsertSectionWorkflow = viewModel::upsertSectionWorkflow,
                        onRenameCustomSection = viewModel::renameCustomSection,
                        onSetHapticsEnabled = viewModel::setHapticsEnabled,
                        onSetReducedMotion = viewModel::setReducedMotion,
                        onSetAutoScrollStreaming = viewModel::setAutoScrollStreaming,
                        onEditEndpoint = viewModel::loadEndpointIntoForm,
                        onDeleteEndpoint = viewModel::deleteEndpoint,
                        onResetForm = viewModel::resetEndpointForm,
                        onUpdateInstruction = viewModel::updateSystemInstruction,
                        onClearThread = viewModel::clearActiveThreadMessages,
                        onExportWorkspace = viewModel::exportWorkspaceJson,
                        onImportWorkspace = viewModel::importWorkspaceJson,
                        onBack = { navController.popBackStack() },
                        agentProfiles = uiState.agentProfiles,
                        onSaveAgentProfile = viewModel::saveAgentProfile,
                        onResetAgentProfile = viewModel::resetAgentProfile,
                        onApplyAgentProfileToBots = viewModel::applyAgentProfileToMatchingBots,
                        onImportAgentAvatarPhoto = viewModel::importAgentAvatarPhoto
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

            if (showStartupSplash) {
                StartupSplashOverlay(
                    threads = uiState.threads,
                    onFinished = { showStartupSplash = false }
                )
            }
        }
    }

    if (showCrewCreateDialog) {
        CreateSpecialistBotDialog(
            customSections = uiState.customSections,
            onConfirm = { title, role, shape, accent, instruction, style, section, agentKind, workspaceFolder, approvalPolicy ->
                viewModel.createSpecialistBot(
                    title = title,
                    roleLabel = role,
                    shape = shape,
                    accentHex = accent,
                    systemInstruction = instruction,
                    avatarStyle = style,
                    sectionName = section,
                    agentKind = agentKind,
                    workspaceFolder = workspaceFolder,
                    approvalPolicy = approvalPolicy
                )
            },
            onDismiss = { showCrewCreateDialog = false }
        )
    }
}
