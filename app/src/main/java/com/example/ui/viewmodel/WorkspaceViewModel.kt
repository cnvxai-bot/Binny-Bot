package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiWorkspaceService
import com.example.data.ai.OpenAiCompatibleService
import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.ScriptExecutionResult
import com.example.data.local.CustomAvatarStorage
import com.example.data.local.PreferencesRepository
import com.example.data.local.SecureCredentialStore
import com.example.data.local.WorkspaceDatabase
import com.example.data.network.EndpointProbeService
import com.example.data.network.RemoteHostHealth
import com.example.data.notifications.WorkspaceNotificationHelper
import com.example.data.repository.WorkspaceRepository
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotMemory
import com.example.domain.model.BotReplyTransformMode
import com.example.domain.model.BotThread
import com.example.domain.model.BrowseResult
import com.example.domain.model.ChatMessage
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.ExportedReport
import com.example.domain.model.FileScope
import com.example.domain.model.GEMINI_OVERRIDE_PREFIX
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.RemoteComputerConfig
import com.example.domain.model.RemoteSecurityLevel
import com.example.domain.model.ReportFormat
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.ShellCommandResult
import com.example.domain.model.ToolApprovalPolicy
import com.example.domain.model.ToolExecutionLog
import com.example.domain.model.UnifiedSearchResults
import com.example.domain.model.WorkspaceFileEntry
import com.example.domain.model.resolveAgentProfile
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import com.example.domain.validation.EndpointValidationResult
import com.example.domain.validation.EndpointValidator
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "WorkspaceViewModel"

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(
        val threadId: String,
        val partialText: String,
        val statusLabel: String? = null
    ) : AiStreamState
    data class Error(val threadId: String, val message: String) : AiStreamState
}

data class MessageTransformState(
    val messageId: Long,
    val mode: BotReplyTransformMode,
    val statusLabel: String,
    val partialText: String = ""
)

data class ComputerUiState(
    val terminalHistory: List<ShellCommandResult> = emptyList(),
    val isRunningCommand: Boolean = false,
    val useRealLinuxShell: Boolean = true,
    val currentWorkingDir: String = "~",
    val lastExitCode: Int? = null,
    val scriptHistory: List<ScriptExecutionResult> = emptyList(),
    val isRunningScript: Boolean = false,
    val fileScope: FileScope = FileScope.BOT,
    val workspaceFiles: List<WorkspaceFileEntry> = emptyList(),
    val openFilePath: String? = null,
    val openFileContent: String = "",
    val browserResult: BrowseResult? = null,
    val isBrowsing: Boolean = false,
    val browserError: String? = null,
    val sandboxEnvVars: Map<String, String> = emptyMap()
)

data class UnifiedSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: UnifiedSearchResults = UnifiedSearchResults()
)

data class WorkflowPipelineRunState(
    val sectionName: String,
    val stageBotIds: List<String>,
    val currentStageIndex: Int = 0,
    val completedStageIds: Set<String> = emptySet(),
    val isRunning: Boolean = false,
    val errorMessage: String? = null
)

data class OpenAiPreset(
    val label: String,
    val defaultName: String,
    val baseUrl: String,
    val defaultModel: String,
    val timeoutMs: String = "30000"
)

data class RemoteDesktopUiState(
    val config: RemoteComputerConfig = RemoteComputerConfig(),
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val isStreamingScreen: Boolean = false,
    val health: RemoteHostHealth? = null,
    val screenBitmap: Bitmap? = null,
    val screenLatencyMs: Long = 0L,
    val securityLevel: RemoteSecurityLevel = RemoteSecurityLevel.TLS_HTTPS,
    val errorMessage: String? = null,
    val remoteShellHistory: List<ShellCommandResult> = emptyList(),
    val isRunningRemoteShell: Boolean = false
)

val OPEN_AI_PRESETS = listOf(
    OpenAiPreset(
        label = "OpenCode",
        defaultName = "OpenCode Server",
        baseUrl = "http://127.0.0.1:4096/v1",
        defaultModel = "anthropic/claude-sonnet-4",
        timeoutMs = "60000"
    ),
    OpenAiPreset(
        label = "Claude Code",
        defaultName = "Claude Code Bridge",
        baseUrl = "http://127.0.0.1:8787/v1",
        defaultModel = "claude-sonnet-4-20250514",
        timeoutMs = "60000"
    ),
    OpenAiPreset(
        label = "Grok Build",
        defaultName = "Grok Build (xAI)",
        baseUrl = "https://api.x.ai/v1",
        defaultModel = "grok-3-beta"
    ),
    OpenAiPreset(
        label = "Codex CLI",
        defaultName = "Codex CLI / OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4.1"
    ),
    OpenAiPreset(
        label = "Aider",
        defaultName = "Aider Bridge",
        baseUrl = "http://127.0.0.1:8080/v1",
        defaultModel = "deepseek-coder",
        timeoutMs = "60000"
    ),
    OpenAiPreset(
        label = "OpenAI",
        defaultName = "OpenAI API",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini"
    ),
    OpenAiPreset(
        label = "OpenRouter",
        defaultName = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini"
    ),
    OpenAiPreset(
        label = "Groq",
        defaultName = "Groq Fast",
        baseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile"
    ),
    OpenAiPreset(
        label = "Ollama",
        defaultName = "Local Ollama",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen2.5-coder:14b",
        timeoutMs = "60000"
    ),
    OpenAiPreset(
        label = "LM Studio",
        defaultName = "LM Studio",
        baseUrl = "http://127.0.0.1:1234/v1",
        defaultModel = "local-model",
        timeoutMs = "60000"
    ),
    OpenAiPreset(
        label = "DeepSeek",
        defaultName = "DeepSeek API",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat"
    ),
    OpenAiPreset(
        label = "Together",
        defaultName = "Together AI",
        baseUrl = "https://api.together.xyz/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo"
    ),
    OpenAiPreset(
        label = "Mistral",
        defaultName = "Mistral API",
        baseUrl = "https://api.mistral.ai/v1",
        defaultModel = "mistral-small-latest"
    ),
    OpenAiPreset(
        label = "vLLM",
        defaultName = "Local vLLM",
        baseUrl = "http://127.0.0.1:8000/v1",
        defaultModel = "Qwen/Qwen2.5-Coder-7B-Instruct",
        timeoutMs = "60000"
    )
)

data class EndpointFormState(
    val editingId: String? = null,
    val endpointType: EndpointType = EndpointType.OPENAI_COMPATIBLE,
    val name: String = "",
    val url: String = "",
    val modelName: String = "",
    val apiKeyInput: String = "",
    val hasStoredApiKey: Boolean = false,
    val clearStoredApiKey: Boolean = false,
    val timeoutMsText: String = "30000",
    val headerKey: String = "",
    val validation: EndpointValidationResult = EndpointValidator.validate(
        name = "",
        rawUrl = "",
        timeoutMsText = "30000",
        headerKey = "",
        endpointType = EndpointType.OPENAI_COMPATIBLE,
        modelName = ""
    ),
    val hasAttemptedSubmit: Boolean = false,
    val isProbing: Boolean = false,
    val isFetchingModels: Boolean = false,
    val availableModels: List<String> = emptyList(),
    val probeBanner: String? = null
)

data class WorkspaceActivityEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val isError: Boolean = false
)

data class WorkspaceUiState(
    val isInitialized: Boolean = false,
    val threads: List<BotThread> = emptyList(),
    val filteredThreads: List<BotThread> = emptyList(),
    val activeThread: BotThread? = null,
    val messages: List<ChatMessage> = emptyList(),
    val endpoints: List<EndpointConfig> = emptyList(),
    val isFocusMode: Boolean = false,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val preferredModelTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    val activeOpenAiEndpointId: String? = null,
    val activeOpenAiEndpoint: EndpointConfig? = null,
    val activeEngineLabel: String = GeminiModelTier.HYDROGEN_BALANCED.displayName,
    val activeEndpointDisplayUrl: String = "gemini://${GeminiModelTier.HYDROGEN_BALANCED.modelId}",
    val activeEndpointIsCustom: Boolean = false,
    val activeEngineSource: EngineSource = EngineSource.GLOBAL_DEFAULT,
    val aiState: AiStreamState = AiStreamState.Idle,
    val isTriageRunning: Boolean = false,
    val attachedImageBitmap: Bitmap? = null,
    val activeMemories: List<BotMemory> = emptyList(),
    val toolLogs: List<ToolExecutionLog> = emptyList(),
    val computerState: ComputerUiState = ComputerUiState(),
    val mutedBotIds: Set<String> = emptySet(),
    val customSections: Set<String> = emptySet(),
    val expandedSections: Set<String> = emptySet(),
    val botSectionAssignments: Map<String, String> = emptyMap(),
    val botEndpointAssignments: Map<String, String> = emptyMap(),
    val sectionWorkflows: Map<String, SectionWorkflow> = emptyMap(),
    val customSlashTemplates: List<CustomSlashTemplate> = emptyList(),
    val memoryCountsByThread: Map<String, Int> = emptyMap(),
    val skillCountsByThread: Map<String, Int> = emptyMap(),
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val autoScrollStreaming: Boolean = true,
    val messageTransformState: MessageTransformState? = null,
    val endpointForm: EndpointFormState = EndpointFormState(),
    val activityFeed: List<WorkspaceActivityEvent> = emptyList(),
    val runningThreadIds: Set<String> = emptySet(),
    val threadStreamStates: Map<String, AiStreamState> = emptyMap(),
    val pendingApprovals: List<PendingToolApproval> = emptyList(),
    val groupMemberIdsByThread: Map<String, List<String>> = emptyMap(),
    val remoteDesktopState: RemoteDesktopUiState = RemoteDesktopUiState(),
    val agentProfiles: Map<CodingAgentKind, AgentProfileConfig> = emptyMap(),
    val unifiedSearchState: UnifiedSearchUiState = UnifiedSearchUiState(),
    val workflowRunState: WorkflowPipelineRunState? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WorkspaceRepository by lazy {
        val db = WorkspaceDatabase.getInstance(application)
        WorkspaceRepository(
            dao = db.workspaceDao(),
            prefsRepo = PreferencesRepository(application),
            credentialStore = SecureCredentialStore(application),
            geminiService = GeminiWorkspaceService(),
            openAiService = OpenAiCompatibleService(),
            probeService = EndpointProbeService(),
            fileWorkspace = BotFileWorkspace(File(application.filesDir, "bot_workspace"))
        )
    }

    private val notificationHelper: WorkspaceNotificationHelper by lazy {
        WorkspaceNotificationHelper(application)
    }

    private val searchQueryFlow = MutableStateFlow("")
    private val isSearchVisibleFlow = MutableStateFlow(false)
    private val threadAiStatesFlow = MutableStateFlow<Map<String, AiStreamState>>(emptyMap())
    private val activeJobsByThread = ConcurrentHashMap<String, Job>()
    private val isTriageRunningFlow = MutableStateFlow(false)
    private val messageTransformFlow = MutableStateFlow<MessageTransformState?>(null)
    private val attachedImageFlow = MutableStateFlow<Bitmap?>(null)
    private val computerStateFlow = MutableStateFlow(ComputerUiState())
    private val endpointFormFlow = MutableStateFlow(EndpointFormState())
    private val remoteDesktopFlow = MutableStateFlow(RemoteDesktopUiState())
    private val unifiedSearchFlow = MutableStateFlow(UnifiedSearchUiState())
    private val workflowRunStateFlow = MutableStateFlow<WorkflowPipelineRunState?>(null)
    private var remoteScreenPollJob: Job? = null
    private var unifiedSearchJob: Job? = null
    private var workflowPipelineJob: Job? = null
    private val activityFeedFlow = MutableStateFlow(
        listOf(
            WorkspaceActivityEvent(
                title = "OpenCode Bot Workspace Ready",
                detail = "Concurrent agents, per-bot workspaces, group chats, animated approvals & secure remote control online."
            )
        )
    )
    private val isSeededFlow = MutableStateFlow(false)

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _shareReportEvents = MutableSharedFlow<ExportedReport>(extraBufferCapacity = 2)
    val shareReportEvents: SharedFlow<ExportedReport> = _shareReportEvents.asSharedFlow()

    private val activeThreadIdFlow = repository.preferences
        .map { it.activeThreadId }
        .distinctUntilChanged()

    private val activeMessagesFlow = activeThreadIdFlow
        .flatMapLatest { threadId ->
            if (threadId.isBlank()) flowOf(emptyList()) else repository.observeMessages(threadId)
        }

    private val activeMemoriesFlow = activeThreadIdFlow
        .flatMapLatest { threadId ->
            if (threadId.isBlank()) flowOf(emptyList()) else repository.observeMemories(threadId)
        }

    private val activeToolLogsFlow = activeThreadIdFlow
        .flatMapLatest { threadId ->
            if (threadId.isBlank()) flowOf(emptyList()) else repository.observeToolLogs(threadId)
        }

    private val coreDataFlow = combine(
        isSeededFlow,
        repository.threads,
        repository.preferences,
        activeMessagesFlow,
        repository.endpoints
    ) { seeded, threads, prefs, messages, endpoints ->
        CoreBundle(seeded, threads, prefs, messages, endpoints)
    }

    private val interactiveUiFlow = combine(
        searchQueryFlow,
        isSearchVisibleFlow,
        threadAiStatesFlow,
        isTriageRunningFlow,
        attachedImageFlow
    ) { query, searchVisible, threadStates, triageRunning, bitmap ->
        InteractiveBundle(query, searchVisible, threadStates, triageRunning, bitmap)
    }

    private val allMemoryStatsFlow = repository.observeAllMemories().map { list ->
        val memCounts = mutableMapOf<String, Int>()
        val skillCounts = mutableMapOf<String, Int>()
        list.forEach { mem ->
            if (mem.category.equals("skill", ignoreCase = true)) {
                skillCounts[mem.threadId] = (skillCounts[mem.threadId] ?: 0) + 1
            } else {
                memCounts[mem.threadId] = (memCounts[mem.threadId] ?: 0) + 1
            }
        }
        memCounts.toMap() to skillCounts.toMap()
    }

    private val agentExtrasFlow = combine(
        combine(activeMemoriesFlow, allMemoryStatsFlow) { active, stats -> active to stats },
        activeToolLogsFlow,
        computerStateFlow,
        endpointFormFlow,
        activityFeedFlow
    ) { memPair, toolLogs, computerState, endpointForm, activity ->
        AgentExtrasBundle(
            memories = memPair.first,
            memoryCountsByThread = memPair.second.first,
            skillCountsByThread = memPair.second.second,
            toolLogs = toolLogs,
            computerState = computerState,
            endpointForm = endpointForm,
            activity = activity
        )
    }

    private val liveCollabFlow = combine(
        repository.approvalCoordinator.pendingApprovals,
        remoteDesktopFlow,
        messageTransformFlow,
        unifiedSearchFlow,
        workflowRunStateFlow
    ) { approvals, remote, transformState, unifiedSearch, workflowRunState ->
        LiveCollabBundle(approvals, remote, transformState, unifiedSearch, workflowRunState)
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        coreDataFlow,
        interactiveUiFlow,
        agentExtrasFlow,
        liveCollabFlow
    ) { core, interactive, extras, live ->
        repository.fileWorkspace.syncCustomWorkspaceFolders(core.prefs.botWorkspaceFolders)

        val styledThreads = core.threads.map { thread ->
            val style = if (thread.id in core.prefs.flatBotIds) {
                BotAvatarStyle.FLAT
            } else {
                BotAvatarStyle.PLUSH
            }
            val assignedSection = core.prefs.botSectionAssignments[thread.id]
            val assignedEndpointId = core.prefs.botEndpointAssignments[thread.id]
            val agentKind = core.prefs.botAgentKinds[thread.id] ?: thread.agentKind
            val workspaceFolder = core.prefs.botWorkspaceFolders[thread.id].orEmpty()
            val approvalPolicy = core.prefs.botApprovalPolicies[thread.id] ?: thread.approvalPolicy
            val groupMembers = core.prefs.groupMemberIdsByThread[thread.id] ?: thread.groupMemberIds
            val resolvedPhoto = core.prefs.botCustomAvatarPaths[thread.id]
                ?: if (!thread.isGroup) core.prefs.agentProfiles[agentKind]?.customAvatarPath else null
            thread.copy(
                avatarStyle = style,
                assignedSection = assignedSection,
                assignedEndpointId = assignedEndpointId,
                agentKind = agentKind,
                workspaceFolder = workspaceFolder,
                approvalPolicy = approvalPolicy,
                groupMemberIds = groupMembers,
                customAvatarPath = resolvedPhoto
            )
        }
        val q = interactive.query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            styledThreads
        } else {
            styledThreads.filter {
                it.title.lowercase().contains(q) ||
                    it.roleLabel.lowercase().contains(q) ||
                    it.lastPreview.lowercase().contains(q) ||
                    it.agentKind.displayName.lowercase().contains(q)
            }
        }
        val active = styledThreads.find { it.id == core.prefs.activeThreadId }
            ?: styledThreads.firstOrNull()

        val globalActiveOpenAi = core.prefs.activeOpenAiEndpointId?.let { id ->
            core.endpoints.find { it.id == id && it.type == EndpointType.OPENAI_COMPATIBLE }
        }
        val resolvedActiveEngine = if (active != null) {
            resolveBotEngine(
                thread = active,
                endpoints = core.endpoints,
                sectionWorkflows = core.prefs.sectionWorkflows,
                customSections = core.prefs.customSections,
                globalActiveOpenAiId = globalActiveOpenAi?.id,
                globalGeminiTier = core.prefs.preferredModelTier
            )
        } else null

        val engineLabel = resolvedActiveEngine?.displayLabel ?: if (globalActiveOpenAi != null) {
            "${globalActiveOpenAi.name} · ${globalActiveOpenAi.modelName}"
        } else {
            core.prefs.preferredModelTier.displayName
        }
        val endpointDisplayUrl = resolvedActiveEngine?.displayUrl ?: if (globalActiveOpenAi != null) {
            formatChatCompletionsDisplayUrl(globalActiveOpenAi.baseUrl)
        } else {
            "gemini://${core.prefs.preferredModelTier.modelId}"
        }

        val activeAiState = active?.let { interactive.threadStates[it.id] } ?: AiStreamState.Idle
        val runningIds = interactive.threadStates
            .filterValues { it is AiStreamState.Loading || it is AiStreamState.Streaming }
            .keys

        val syncedRemote = live.remoteDesktop.copy(
            config = core.prefs.remoteComputerConfig.copy(hasToken = repository.hasRemoteToken())
        )

        WorkspaceUiState(
            isInitialized = core.seeded,
            threads = styledThreads,
            filteredThreads = filtered,
            activeThread = active,
            messages = core.messages,
            endpoints = core.endpoints,
            isFocusMode = core.prefs.isFocusMode,
            isSearchVisible = interactive.searchVisible,
            searchQuery = interactive.query,
            preferredModelTier = core.prefs.preferredModelTier,
            activeOpenAiEndpointId = globalActiveOpenAi?.id,
            activeOpenAiEndpoint = resolvedActiveEngine?.openAiEndpoint ?: globalActiveOpenAi,
            activeEngineLabel = engineLabel,
            activeEndpointDisplayUrl = endpointDisplayUrl,
            activeEndpointIsCustom = resolvedActiveEngine?.isCustomOpenAi ?: (globalActiveOpenAi != null),
            activeEngineSource = resolvedActiveEngine?.source ?: EngineSource.GLOBAL_DEFAULT,
            aiState = activeAiState,
            isTriageRunning = interactive.triageRunning,
            attachedImageBitmap = interactive.bitmap,
            activeMemories = extras.memories,
            toolLogs = extras.toolLogs,
            computerState = extras.computerState.copy(sandboxEnvVars = core.prefs.sandboxEnvVars),
            mutedBotIds = core.prefs.mutedBotIds,
            customSections = core.prefs.customSections,
            expandedSections = core.prefs.expandedSections,
            botSectionAssignments = core.prefs.botSectionAssignments,
            botEndpointAssignments = core.prefs.botEndpointAssignments,
            sectionWorkflows = core.prefs.sectionWorkflows,
            customSlashTemplates = core.prefs.customSlashTemplates,
            memoryCountsByThread = extras.memoryCountsByThread,
            skillCountsByThread = extras.skillCountsByThread,
            hapticsEnabled = core.prefs.hapticsEnabled,
            reducedMotion = core.prefs.reducedMotion,
            autoScrollStreaming = core.prefs.autoScrollStreaming,
            messageTransformState = live.transformState,
            endpointForm = extras.endpointForm,
            activityFeed = extras.activity,
            runningThreadIds = runningIds,
            threadStreamStates = interactive.threadStates,
            pendingApprovals = live.approvals,
            groupMemberIdsByThread = core.prefs.groupMemberIdsByThread,
            remoteDesktopState = syncedRemote,
            agentProfiles = core.prefs.agentProfiles,
            unifiedSearchState = live.unifiedSearch,
            workflowRunState = live.workflowRunState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkspaceUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            isSeededFlow.value = true
        }
    }

    private fun setThreadAiState(threadId: String, state: AiStreamState) {
        threadAiStatesFlow.update { current ->
            if (state is AiStreamState.Idle) current - threadId else current + (threadId to state)
        }
    }

    fun selectThread(threadId: String) {
        viewModelScope.launch {
            repository.setActiveThreadId(threadId)
            val currentState = threadAiStatesFlow.value[threadId]
            if (currentState is AiStreamState.Error) {
                setThreadAiState(threadId, AiStreamState.Idle)
            }
        }
    }

    fun setFocusMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFocusMode(enabled)
        }
    }

    fun toggleSearchVisibility() {
        val next = !isSearchVisibleFlow.value
        isSearchVisibleFlow.value = next
        if (!next) {
            searchQueryFlow.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun setModelTier(tier: GeminiModelTier) {
        viewModelScope.launch {
            repository.setPreferredModelTier(tier)
            recordActivity("Model Engine Updated", "Switched to ${tier.displayName}")
            _toastEvents.tryEmit("Active engine: ${tier.displayName}")
        }
    }

    fun selectOpenAiEndpoint(endpoint: EndpointConfig) {
        if (endpoint.type != EndpointType.OPENAI_COMPATIBLE) return
        viewModelScope.launch {
            repository.setActiveOpenAiEndpointId(endpoint.id)
            val label = "${endpoint.name} (${endpoint.modelName})"
            recordActivity("OpenAI Endpoint Active", "Switched active engine to $label")
            _toastEvents.tryEmit("Active engine: $label")
        }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openInputStream(uri)?.use { stream ->
                        val decoded = BitmapFactory.decodeStream(stream) ?: return@use null
                        scaleBitmapIfNeeded(decoded, maxEdgePx = 1024)
                    }
                }.getOrNull()
            }
            if (bitmap != null) {
                attachedImageFlow.value = bitmap
                _toastEvents.tryEmit("Image attached for multimodal analysis")
            } else {
                _toastEvents.tryEmit("Could not decode selected image")
            }
        }
    }

    fun clearAttachedImage() {
        attachedImageFlow.value = null
    }

    fun sendMessage(rawText: String) {
        val stateSnapshot = uiState.value
        val thread = stateSnapshot.activeThread ?: return
        val attached = attachedImageFlow.value
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() && attached == null) return

        // Route leading @mention directly to teammate bot and mirror reply inline
        val mentionMatch = if (attached == null) {
            com.example.domain.model.ChatCollaborationHelper.parseLeadingMention(
                rawText = trimmed,
                threads = stateSnapshot.threads,
                currentThreadId = thread.id
            )
        } else {
            null
        }
        if (mentionMatch != null) {
            val resolvedEngine = resolveBotEngine(
                thread = mentionMatch.targetBot,
                endpoints = stateSnapshot.endpoints,
                sectionWorkflows = stateSnapshot.sectionWorkflows,
                customSections = stateSnapshot.customSections,
                globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
                globalGeminiTier = stateSnapshot.preferredModelTier
            )
            setThreadAiState(
                thread.id,
                AiStreamState.Streaming(
                    threadId = thread.id,
                    partialText = "",
                    statusLabel = "Routing @${mentionMatch.targetBot.title}…"
                )
            )
            activeJobsByThread[thread.id]?.cancel()
            activeJobsByThread[thread.id] = viewModelScope.launch {
                try {
                    val (_, reply) = repository.routeMentionInChat(
                        sourceThread = thread,
                        targetBot = mentionMatch.targetBot,
                        originalUserText = trimmed,
                        mentionBody = mentionMatch.messageBody,
                        modelTier = resolvedEngine.geminiTier,
                        activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                    )
                    setThreadAiState(thread.id, AiStreamState.Idle)
                    recordActivity(
                        "@Mention Completed",
                        "${mentionMatch.targetBot.title} replied in ${thread.title}"
                    )
                    notifyTaskDone(thread.id, mentionMatch.targetBot.title, reply)
                    _toastEvents.tryEmit("${mentionMatch.targetBot.title} replied via @mention")
                } catch (e: CancellationException) {
                    setThreadAiState(thread.id, AiStreamState.Idle)
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "@mention routing failed", e)
                    val msg = e.localizedMessage ?: "Failed to route @mention"
                    setThreadAiState(thread.id, AiStreamState.Error(thread.id, msg))
                    recordActivity("@Mention Error", msg, isError = true)
                    _toastEvents.tryEmit(msg)
                } finally {
                    activeJobsByThread.remove(thread.id)
                }
            }
            return
        }

        val promptToSend = trimmed.ifEmpty { "Analyze this attached image or screenshot." }

        val resolvedEngine = resolveBotEngine(
            thread = thread,
            endpoints = stateSnapshot.endpoints,
            sectionWorkflows = stateSnapshot.sectionWorkflows,
            customSections = stateSnapshot.customSections,
            globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
            globalGeminiTier = stateSnapshot.preferredModelTier
        )
        val tier = resolvedEngine.geminiTier
        val activeOpenAi = resolvedEngine.openAiEndpoint
        val providerLabel = activeOpenAi?.name ?: "Gemini"

        attachedImageFlow.value = null
        setThreadAiState(thread.id, AiStreamState.Loading)

        // Cancel only a prior in-flight job on THIS thread so other bots run concurrently
        activeJobsByThread[thread.id]?.cancel()
        activeJobsByThread[thread.id] = viewModelScope.launch {
            try {
                val replyText = if (thread.isGroup) {
                    repository.runGroupChatTurn(
                        groupThread = thread,
                        userText = promptToSend,
                        attachedBitmap = attached,
                        modelTier = tier,
                        activeOpenAiEndpoint = activeOpenAi,
                        allEndpoints = stateSnapshot.endpoints,
                        onStreamingUpdate = { partial, statusLabel ->
                            setThreadAiState(
                                thread.id,
                                AiStreamState.Streaming(
                                    threadId = thread.id,
                                    partialText = partial,
                                    statusLabel = statusLabel
                                )
                            )
                        }
                    )
                } else {
                    repository.sendUserMessageAndStreamReply(
                        thread = thread,
                        userText = promptToSend,
                        attachedBitmap = attached,
                        modelTier = tier,
                        activeOpenAiEndpoint = activeOpenAi,
                        onStreamingUpdate = { partial, statusLabel ->
                            setThreadAiState(
                                thread.id,
                                AiStreamState.Streaming(
                                    threadId = thread.id,
                                    partialText = partial,
                                    statusLabel = statusLabel
                                )
                            )
                        },
                        onApprovalRequested = { pending ->
                            recordActivity(
                                "Permission Needed: ${pending.botTitle}",
                                "${pending.toolName} • ${pending.targetSummary}"
                            )
                            if (pending.threadId !in uiState.value.mutedBotIds) {
                                notificationHelper.postApprovalNeededNotification(
                                    approvalId = pending.id,
                                    threadId = pending.threadId,
                                    botTitle = pending.botTitle,
                                    toolName = pending.toolName,
                                    summary = pending.targetSummary
                                )
                            }
                        },
                        onApprovalResolved = { approvalId ->
                            notificationHelper.cancelApprovalNotification(approvalId)
                        }
                    )
                }
                setThreadAiState(thread.id, AiStreamState.Idle)
                notifyTaskDone(thread.id, thread.title, replyText)
                refreshWorkspaceFiles()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "$providerLabel chat timed out", e)
                val msg = "$providerLabel response timed out. Check endpoint settings and connectivity."
                setThreadAiState(thread.id, AiStreamState.Error(thread.id, msg))
                recordActivity("Inference Timeout", msg, isError = true)
            } catch (e: CancellationException) {
                setThreadAiState(thread.id, AiStreamState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$providerLabel chat failed", e)
                val msg = e.localizedMessage ?: "$providerLabel request failed."
                setThreadAiState(thread.id, AiStreamState.Error(thread.id, msg))
                recordActivity("$providerLabel Error", msg, isError = true)
            } finally {
                activeJobsByThread.remove(thread.id)
            }
        }
    }

    private fun notifyTaskDone(threadId: String, botTitle: String, summary: String) {
        val preview = summary.replace(Regex("\\s+"), " ").trim().take(120)
        recordActivity("Task Completed: $botTitle", preview.ifBlank { "Finished turn." })
        if (threadId !in uiState.value.mutedBotIds) {
            val isViewingSameThread = uiState.value.activeThread?.id == threadId
            // Always notify when a background bot completes, or post completion notification cleanly
            if (!isViewingSameThread) {
                notificationHelper.postTaskCompletedNotification(threadId, botTitle, preview)
                _toastEvents.tryEmit("$botTitle finished its task")
            } else {
                notificationHelper.postTaskCompletedNotification(threadId, botTitle, preview)
            }
        }
    }

    fun resolveToolApproval(approvalId: String, threadId: String, resolution: ApprovalResolution) {
        viewModelScope.launch {
            notificationHelper.cancelApprovalNotification(approvalId)
            repository.resolveToolApproval(approvalId, threadId, resolution)
            val label = when (resolution) {
                ApprovalResolution.APPROVE_ONCE -> "Approved tool run"
                ApprovalResolution.APPROVE_ALWAYS_BOT -> "Auto-approved tools for this bot"
                ApprovalResolution.DENY -> "Denied tool run"
            }
            recordActivity("Permission Decision", label)
            _toastEvents.tryEmit(label)
        }
    }

    fun askBotToReviewOrHelp(
        reviewerBotId: String,
        focusMessage: ChatMessage? = null,
        requestNote: String = "",
        openReviewerAfter: Boolean = false
    ) {
        val stateSnapshot = uiState.value
        val sourceThread = stateSnapshot.activeThread ?: return
        val reviewerBot = stateSnapshot.threads.find { it.id == reviewerBotId } ?: return
        val resolvedEngine = resolveBotEngine(
            thread = reviewerBot,
            endpoints = stateSnapshot.endpoints,
            sectionWorkflows = stateSnapshot.sectionWorkflows,
            customSections = stateSnapshot.customSections,
            globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
            globalGeminiTier = stateSnapshot.preferredModelTier
        )
        setThreadAiState(
            sourceThread.id,
            AiStreamState.Streaming(
                threadId = sourceThread.id,
                partialText = "",
                statusLabel = "Asking ${reviewerBot.title} to review / help…"
            )
        )
        activeJobsByThread[sourceThread.id]?.cancel()
        activeJobsByThread[sourceThread.id] = viewModelScope.launch {
            try {
                val reply = repository.askBotToReviewOrHelp(
                    sourceThread = sourceThread,
                    reviewerBot = reviewerBot,
                    focusMessage = focusMessage,
                    requestNote = requestNote,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                )
                setThreadAiState(sourceThread.id, AiStreamState.Idle)
                notifyTaskDone(sourceThread.id, "${reviewerBot.title} Review", reply)
                _toastEvents.tryEmit("${reviewerBot.title} posted review in ${sourceThread.title}")
                if (openReviewerAfter) {
                    repository.setActiveThreadId(reviewerBot.id)
                }
            } catch (e: CancellationException) {
                setThreadAiState(sourceThread.id, AiStreamState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ask bot review/help failed", e)
                val msg = e.localizedMessage ?: "Review request failed"
                setThreadAiState(sourceThread.id, AiStreamState.Error(sourceThread.id, msg))
                recordActivity("Review Failed", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                activeJobsByThread.remove(sourceThread.id)
            }
        }
    }

    fun forwardBotMessage(
        message: ChatMessage,
        targetThreadId: String,
        note: String,
        openAfter: Boolean
    ) {
        val stateSnapshot = uiState.value
        val sourceThread = stateSnapshot.activeThread ?: return
        val targetBot = stateSnapshot.threads.find { it.id == targetThreadId } ?: return
        val resolvedEngine = resolveBotEngine(
            thread = targetBot,
            endpoints = stateSnapshot.endpoints,
            sectionWorkflows = stateSnapshot.sectionWorkflows,
            customSections = stateSnapshot.customSections,
            globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
            globalGeminiTier = stateSnapshot.preferredModelTier
        )
        setThreadAiState(
            targetBot.id,
            AiStreamState.Streaming(
                threadId = targetBot.id,
                partialText = "",
                statusLabel = "Processing handoff from ${sourceThread.title}…"
            )
        )
        activeJobsByThread[targetBot.id]?.cancel()
        activeJobsByThread[targetBot.id] = viewModelScope.launch {
            try {
                val (resolved, reply) = repository.forwardMessageToBot(
                    sourceThread = sourceThread,
                    message = message,
                    targetThreadId = targetThreadId,
                    note = note,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                )
                setThreadAiState(targetBot.id, AiStreamState.Idle)
                if (openAfter) {
                    repository.setActiveThreadId(resolved.id)
                }
                recordActivity("Forwarded Reply", "${sourceThread.title} → ${resolved.title}")
                notifyTaskDone(resolved.id, resolved.title, reply)
                _toastEvents.tryEmit("Forwarded to ${resolved.title}")
            } catch (e: CancellationException) {
                setThreadAiState(targetBot.id, AiStreamState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Forward to bot failed", e)
                val msg = e.localizedMessage ?: "Failed to forward message"
                setThreadAiState(targetBot.id, AiStreamState.Error(targetBot.id, msg))
                recordActivity("Forward Error", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                activeJobsByThread.remove(targetBot.id)
            }
        }
    }

    fun editBotMessage(messageId: Long, newContent: String) {
        val thread = uiState.value.activeThread ?: return
        val cleaned = newContent.trim()
        if (cleaned.isEmpty()) {
            _toastEvents.tryEmit("Message cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.updateBotMessage(
                messageId = messageId,
                threadId = thread.id,
                newContent = cleaned
            )
            _toastEvents.tryEmit("Message updated")
        }
    }

    fun stopGenerating(targetThreadId: String? = null) {
        val activeThread = uiState.value.activeThread
        val threadId = targetThreadId ?: activeThread?.id ?: return
        val currentState = threadAiStatesFlow.value[threadId]
        activeJobsByThread.remove(threadId)?.cancel()
        repository.approvalCoordinator.cancelThreadApprovals(threadId)
        setThreadAiState(threadId, AiStreamState.Idle)
        val threadObj = uiState.value.threads.find { it.id == threadId }
        if (currentState is AiStreamState.Streaming &&
            threadObj != null &&
            currentState.partialText.isNotBlank()
        ) {
            val savedPartial = currentState.partialText
            viewModelScope.launch {
                repository.saveStoppedPartialReply(threadObj, savedPartial)
            }
        }
        _toastEvents.tryEmit("Stopped ${threadObj?.title ?: "bot"}")
    }

    fun enhanceBotMessage(message: ChatMessage) = runBotReplyTransform(message, BotReplyTransformMode.ENHANCE)

    fun planBotMessage(message: ChatMessage) = runBotReplyTransform(message, BotReplyTransformMode.PLAN)

    fun regenerateBotMessage(message: ChatMessage) = runBotReplyTransform(message, BotReplyTransformMode.REGENERATE)

    fun refineBotMessage(message: ChatMessage) = runBotReplyTransform(message, BotReplyTransformMode.REFINE)

    fun rephraseBotMessage(message: ChatMessage) = runBotReplyTransform(message, BotReplyTransformMode.REPHRASE)

    fun explainBotMessageReasoning(message: ChatMessage) =
        runBotReplyTransform(message, BotReplyTransformMode.EXPLAIN_REASONING)

    fun saveWorkflowAsSkill(
        message: ChatMessage,
        skillName: String,
        summaryNote: String
    ) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            try {
                val path = repository.saveWorkflowAsSkill(
                    threadId = thread.id,
                    skillName = skillName,
                    workflowContent = message.content,
                    summaryNote = summaryNote
                )
                refreshWorkspaceFiles()
                recordActivity("Skill Saved", "${thread.title}: /$path")
                _toastEvents.tryEmit("Saved skill to /$path")
            } catch (e: Exception) {
                Log.e(TAG, "Save workflow as skill failed", e)
                _toastEvents.tryEmit(e.localizedMessage ?: "Failed to save skill")
            }
        }
    }

    fun exportActiveThreadReport(format: ReportFormat) {
        val state = uiState.value
        val thread = state.activeThread ?: return
        viewModelScope.launch {
            try {
                val report = repository.exportThreadReport(
                    thread = thread,
                    engineLabel = state.activeEngineLabel,
                    format = format
                )
                refreshWorkspaceFiles(FileScope.SHARED)
                recordActivity("Report Exported", "Saved /shared/${report.relativeSharedPath}")
                _toastEvents.tryEmit("Saved to /shared/${report.relativeSharedPath}")
                _shareReportEvents.tryEmit(report)
            } catch (e: Exception) {
                Log.e(TAG, "Report export failed", e)
                _toastEvents.tryEmit(e.localizedMessage ?: "Failed to export report")
            }
        }
    }

    fun saveCustomSlashTemplate(template: CustomSlashTemplate) {
        viewModelScope.launch {
            repository.upsertCustomSlashTemplate(template)
            _toastEvents.tryEmit("Saved template ${template.command}")
        }
    }

    fun deleteCustomSlashTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteCustomSlashTemplate(templateId)
            _toastEvents.tryEmit("Template removed")
        }
    }

    private fun runBotReplyTransform(message: ChatMessage, mode: BotReplyTransformMode) {
        val thread = uiState.value.activeThread ?: return
        if (messageTransformFlow.value != null) {
            _toastEvents.tryEmit("Already updating a reply…")
            return
        }
        val resolvedEngine = resolveBotEngine(
            thread = thread,
            endpoints = uiState.value.endpoints,
            sectionWorkflows = uiState.value.sectionWorkflows,
            customSections = uiState.value.customSections,
            globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
            globalGeminiTier = uiState.value.preferredModelTier
        )
        messageTransformFlow.value = MessageTransformState(
            messageId = message.id,
            mode = mode,
            statusLabel = mode.statusLabel,
            partialText = ""
        )
        viewModelScope.launch {
            try {
                repository.transformBotMessage(
                    thread = thread,
                    message = message,
                    mode = mode,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = resolvedEngine.openAiEndpoint,
                    onStreamingUpdate = { partial ->
                        messageTransformFlow.value = MessageTransformState(
                            messageId = message.id,
                            mode = mode,
                            statusLabel = mode.statusLabel,
                            partialText = partial
                        )
                    }
                )
                val toast = when (mode) {
                    BotReplyTransformMode.ENHANCE -> "Reply enhanced"
                    BotReplyTransformMode.PLAN -> "Step-by-step plan generated"
                    BotReplyTransformMode.REGENERATE -> "Reply regenerated"
                    BotReplyTransformMode.REFINE -> "Reply refined"
                    BotReplyTransformMode.REPHRASE -> "Reply rephrased"
                    BotReplyTransformMode.EXPLAIN_REASONING -> "Reasoning trace updated"
                }
                _toastEvents.tryEmit(toast)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Bot reply transform (${mode.name}) failed", e)
                _toastEvents.tryEmit(e.localizedMessage ?: "Failed to update reply")
            } finally {
                messageTransformFlow.value = null
            }
        }
    }

    fun runStructuredTriage(customSnippet: String? = null) {
        val thread = uiState.value.activeThread ?: return
        if (isTriageRunningFlow.value) return

        val contextText = customSnippet?.trim()?.takeIf { it.isNotEmpty() }
            ?: uiState.value.messages
                .takeLast(6)
                .joinToString("\n") { "${it.senderName}: ${it.content}" }
                .ifBlank { "Workspace channel ${thread.title} (${thread.roleLabel}) ready for structured review." }

        val resolvedEngine = resolveBotEngine(
            thread = thread,
            endpoints = uiState.value.endpoints,
            sectionWorkflows = uiState.value.sectionWorkflows,
            customSections = uiState.value.customSections,
            globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
            globalGeminiTier = uiState.value.preferredModelTier
        )
        val activeOpenAi = resolvedEngine.openAiEndpoint
        val providerLabel = activeOpenAi?.name ?: "Gemini"
        isTriageRunningFlow.value = true
        viewModelScope.launch {
            try {
                val result = repository.runStructuredTriage(
                    thread = thread,
                    snippetContext = contextText,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = activeOpenAi
                )
                recordActivity(
                    "Structured Review Complete",
                    "${thread.title}: ${result.riskLevel} priority — suggested ${result.recommendedBot}"
                )
                _toastEvents.tryEmit("$providerLabel review complete (${result.riskLevel})")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Structured review timed out", e)
                val msg = "Structured review timed out. Please retry."
                setThreadAiState(thread.id, AiStreamState.Error(thread.id, msg))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Structured review failed", e)
                val msg = e.localizedMessage ?: "Structured review failed."
                setThreadAiState(thread.id, AiStreamState.Error(thread.id, msg))
            } finally {
                isTriageRunningFlow.value = false
            }
        }
    }

    fun dismissError() {
        val threadId = uiState.value.activeThread?.id ?: return
        setThreadAiState(threadId, AiStreamState.Idle)
    }

    fun updateSystemInstruction(threadId: String, instruction: String) {
        if (instruction.isBlank()) {
            _toastEvents.tryEmit("System instruction cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.updateSystemInstruction(threadId, instruction)
            _toastEvents.tryEmit("Agent system instruction saved")
            recordActivity("Prompt Updated", "Updated system instruction for $threadId")
        }
    }

    fun updateBotProfile(
        threadId: String,
        title: String,
        roleLabel: String,
        avatarShape: BotAvatarShape,
        accentHex: Long,
        instruction: String,
        avatarStyle: BotAvatarStyle = BotAvatarStyle.PLUSH,
        agentKind: CodingAgentKind? = null,
        workspaceFolder: String? = null,
        approvalPolicy: ToolApprovalPolicy? = null,
        groupMemberIds: List<String>? = null
    ) {
        if (title.isBlank()) {
            _toastEvents.tryEmit("Bot name is required")
            return
        }
        viewModelScope.launch {
            repository.updateBotProfile(
                threadId = threadId,
                title = title,
                roleLabel = roleLabel,
                avatarShape = avatarShape,
                accentHex = accentHex,
                instruction = instruction.ifBlank {
                    "You are $title, a helpful general, coding, and app-building assistant in OpenCode Bot."
                },
                avatarStyle = avatarStyle,
                agentKind = agentKind,
                workspaceFolder = workspaceFolder,
                approvalPolicy = approvalPolicy,
                groupMemberIds = groupMemberIds
            )
            refreshWorkspaceFiles()
            _toastEvents.tryEmit("Saved ${title.trim()}")
            recordActivity("Bot Updated", "Updated profile for ${title.trim()}")
        }
    }

    fun saveAgentProfile(
        profile: AgentProfileConfig,
        applyToMatchingBots: Boolean = false
    ) {
        viewModelScope.launch {
            val updatedCount = repository.saveAgentProfile(profile, applyToMatchingBots)
            val msg = if (applyToMatchingBots && updatedCount > 0) {
                "Saved ${profile.displayName} & updated $updatedCount bot${if (updatedCount == 1) "" else "s"}"
            } else {
                "Saved ${profile.displayName} profile"
            }
            _toastEvents.tryEmit(msg)
            recordActivity("Agent Profile Saved", "Customized ${profile.displayName} (${profile.kind.shortBadge})")
        }
    }

    fun resetAgentProfile(kind: CodingAgentKind) {
        viewModelScope.launch {
            repository.resetAgentProfile(kind)
            _toastEvents.tryEmit("Reset ${kind.displayName} to default")
        }
    }

    fun applyAgentProfileToMatchingBots(kind: CodingAgentKind) {
        viewModelScope.launch {
            val profile = resolveAgentProfile(kind, uiState.value.agentProfiles)
            val count = repository.applyAgentProfileToMatchingBots(profile)
            if (count > 0) {
                _toastEvents.tryEmit("Applied ${profile.displayName} to $count bot${if (count == 1) "" else "s"}")
            } else {
                _toastEvents.tryEmit("No bots currently use ${profile.displayName}")
            }
        }
    }

    fun importAgentAvatarPhoto(kind: CodingAgentKind, uri: Uri, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            val savedPath = CustomAvatarStorage.importAvatarFromUri(
                context = getApplication(),
                uri = uri,
                ownerKey = "agent_${kind.name}"
            )
            if (savedPath != null) {
                onImported(savedPath)
                _toastEvents.tryEmit("Updated ${kind.displayName} avatar photo")
            } else {
                _toastEvents.tryEmit("Could not read selected image")
            }
        }
    }

    fun importBotAvatarPhoto(threadId: String, uri: Uri) {
        viewModelScope.launch {
            val savedPath = CustomAvatarStorage.importAvatarFromUri(
                context = getApplication(),
                uri = uri,
                ownerKey = "bot_$threadId"
            )
            if (savedPath != null) {
                repository.setBotCustomAvatarPath(threadId, savedPath)
                _toastEvents.tryEmit("Updated avatar photo")
            } else {
                _toastEvents.tryEmit("Could not read selected image")
            }
        }
    }

    fun removeBotAvatarPhoto(threadId: String) {
        viewModelScope.launch {
            repository.setBotCustomAvatarPath(threadId, null)
            _toastEvents.tryEmit("Removed custom photo")
        }
    }

    fun setBotNotificationsEnabled(threadId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setBotNotificationsEnabled(threadId, enabled)
            _toastEvents.tryEmit(
                if (enabled) "Notifications enabled" else "Notifications muted"
            )
        }
    }

    fun moveBotToSection(threadId: String, sectionName: String?) {
        val targetLabel = sectionName?.trim()?.takeIf { it.isNotEmpty() }
            ?: com.example.domain.model.WorkspaceSections.UNASSIGNED
        viewModelScope.launch {
            repository.moveBotToSection(threadId, targetLabel)
            val botName = uiState.value.threads.find { it.id == threadId }?.title ?: "Bot"
            recordActivity("Bot Section Updated", "Moved $botName to \"$targetLabel\"")
            _toastEvents.tryEmit("Moved $botName to \"$targetLabel\"")
        }
    }

    fun delegateTaskToBot(targetThreadId: String, task: String, openAfter: Boolean = true) {
        val trimmedTask = task.trim()
        if (trimmedTask.isEmpty()) {
            _toastEvents.tryEmit("Delegation task cannot be empty")
            return
        }
        val stateSnapshot = uiState.value
        val targetBot = stateSnapshot.threads.find { it.id == targetThreadId }
        val resolvedEngine = if (targetBot != null) {
            resolveBotEngine(
                thread = targetBot,
                endpoints = stateSnapshot.endpoints,
                sectionWorkflows = stateSnapshot.sectionWorkflows,
                customSections = stateSnapshot.customSections,
                globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
                globalGeminiTier = stateSnapshot.preferredModelTier
            )
        } else null
        val tier = resolvedEngine?.geminiTier ?: stateSnapshot.preferredModelTier
        val activeOpenAi = resolvedEngine?.openAiEndpoint ?: stateSnapshot.activeOpenAiEndpoint

        setThreadAiState(
            targetThreadId,
            AiStreamState.Streaming(
                threadId = targetThreadId,
                partialText = "",
                statusLabel = "Running delegated team task…"
            )
        )
        activeJobsByThread[targetThreadId]?.cancel()
        activeJobsByThread[targetThreadId] = viewModelScope.launch {
            try {
                val (bot, reply) = repository.delegateTaskToBot(
                    targetThreadId = targetThreadId,
                    task = trimmedTask,
                    modelTier = tier,
                    activeOpenAiEndpoint = activeOpenAi
                )
                setThreadAiState(targetThreadId, AiStreamState.Idle)
                if (openAfter) {
                    repository.setActiveThreadId(bot.id)
                }
                notifyTaskDone(bot.id, bot.title, reply)
                _toastEvents.tryEmit("${bot.title} completed the delegated task")
            } catch (e: CancellationException) {
                setThreadAiState(targetThreadId, AiStreamState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Team delegation failed", e)
                val msg = e.localizedMessage ?: "Team delegation failed"
                setThreadAiState(targetThreadId, AiStreamState.Error(targetThreadId, msg))
                recordActivity("Delegation Failed", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                activeJobsByThread.remove(targetThreadId)
            }
        }
    }

    fun assignEndpointToBot(threadId: String, endpointId: String?) {
        viewModelScope.launch {
            repository.setBotEndpointAssignment(threadId, endpointId)
            val botName = uiState.value.threads.find { it.id == threadId }?.title ?: "Bot"
            val label = when {
                endpointId.isNullOrBlank() -> "Inherited default"
                endpointId.startsWith(GEMINI_OVERRIDE_PREFIX) -> {
                    val tierName = endpointId.removePrefix(GEMINI_OVERRIDE_PREFIX)
                    runCatching { GeminiModelTier.valueOf(tierName).displayName }.getOrDefault("Gemini")
                }
                else -> uiState.value.endpoints.find { it.id == endpointId }?.name ?: "Endpoint profile"
            }
            recordActivity("Bot Endpoint Routed", "$botName → $label")
            _toastEvents.tryEmit("$botName routed to $label")
        }
    }

    fun assignEndpointToBots(endpointId: String, threadIds: Set<String>) {
        viewModelScope.launch {
            val allThreads = uiState.value.threads
            allThreads.forEach { bot ->
                val currentlyAssigned = uiState.value.botEndpointAssignments[bot.id] == endpointId
                val shouldAssign = bot.id in threadIds
                if (shouldAssign && !currentlyAssigned) {
                    repository.setBotEndpointAssignment(bot.id, endpointId)
                } else if (!shouldAssign && currentlyAssigned) {
                    repository.setBotEndpointAssignment(bot.id, null)
                }
            }
            val epName = uiState.value.endpoints.find { it.id == endpointId }?.name ?: "profile"
            _toastEvents.tryEmit("Updated bot routes for $epName")
        }
    }

    fun upsertSectionWorkflow(workflow: SectionWorkflow) {
        val cleaned = workflow.sectionName.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.upsertSectionWorkflow(workflow)
            recordActivity("Workflow Updated", "Configured routing for \"$cleaned\"")
            _toastEvents.tryEmit("Saved workflow for \"$cleaned\"")
        }
    }

    fun runSectionWorkflow(sectionName: String, goal: String, stageBotIds: List<String>) {
        val cleanedGoal = goal.trim()
        val stages = stageBotIds.distinct()
        if (cleanedGoal.isEmpty() || stages.isEmpty()) return
        val snapshot = uiState.value
        val threadsById = snapshot.threads.associateBy { it.id }
        val handoffTemplate = snapshot.sectionWorkflows[sectionName]?.handoffPromptTemplate?.trim().orEmpty()

        workflowPipelineJob?.cancel()
        workflowPipelineJob = viewModelScope.launch {
            var completed = emptySet<String>()
            var previousBot: BotThread? = null
            workflowRunStateFlow.value = WorkflowPipelineRunState(
                sectionName = sectionName,
                stageBotIds = stages,
                currentStageIndex = 0,
                completedStageIds = emptySet(),
                isRunning = true,
                errorMessage = null
            )
            recordActivity("Pipeline Started", "$sectionName (${stages.size} stages)")

            for ((idx, botId) in stages.withIndex()) {
                val targetBot = threadsById[botId]
                if (targetBot == null) {
                    workflowRunStateFlow.update {
                        it?.copy(isRunning = false, errorMessage = "Stage bot '$botId' not found")
                    }
                    return@launch
                }
                workflowRunStateFlow.update {
                    it?.copy(currentStageIndex = idx, isRunning = true, errorMessage = null)
                }
                val resolvedEngine = resolveBotEngine(
                    thread = targetBot,
                    endpoints = uiState.value.endpoints,
                    sectionWorkflows = uiState.value.sectionWorkflows,
                    customSections = uiState.value.customSections,
                    globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
                    globalGeminiTier = uiState.value.preferredModelTier
                )
                setThreadAiState(
                    botId,
                    AiStreamState.Streaming(
                        threadId = botId,
                        partialText = "",
                        statusLabel = "$sectionName stage ${idx + 1}/${stages.size}…"
                    )
                )
                val stagePrompt = buildString {
                    appendLine("Pipeline: $sectionName (Stage ${idx + 1} of ${stages.size})")
                    appendLine("Goal: $cleanedGoal")
                    if (handoffTemplate.isNotEmpty()) {
                        appendLine("Handoff Instructions: $handoffTemplate")
                    }
                }.trim()

                try {
                    val (resolvedBot, reply) = repository.handoffBetweenBots(
                        sourceBot = previousBot,
                        targetThreadId = botId,
                        handoffNote = stagePrompt,
                        modelTier = resolvedEngine.geminiTier,
                        activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                    )
                    setThreadAiState(botId, AiStreamState.Idle)
                    completed = completed + botId
                    previousBot = resolvedBot
                    workflowRunStateFlow.update {
                        it?.copy(completedStageIds = completed)
                    }
                    notifyTaskDone(resolvedBot.id, resolvedBot.title, reply)
                } catch (e: CancellationException) {
                    setThreadAiState(botId, AiStreamState.Idle)
                    workflowRunStateFlow.update { it?.copy(isRunning = false) }
                    throw e
                } catch (e: Exception) {
                    val msg = e.localizedMessage ?: "Pipeline failed at ${targetBot.title}"
                    setThreadAiState(botId, AiStreamState.Error(botId, msg))
                    workflowRunStateFlow.update {
                        it?.copy(isRunning = false, errorMessage = msg)
                    }
                    recordActivity("Pipeline Error", "$sectionName: $msg", isError = true)
                    _toastEvents.tryEmit(msg)
                    return@launch
                }
            }

            workflowRunStateFlow.update { it?.copy(isRunning = false, errorMessage = null) }
            recordActivity("Pipeline Finished", "$sectionName completed ${stages.size} stages")
            _toastEvents.tryEmit("$sectionName pipeline finished")
        }
    }

    fun stopSectionWorkflow() {
        workflowPipelineJob?.cancel()
        workflowPipelineJob = null
        val activeState = workflowRunStateFlow.value
        val activeStageBotId = activeState?.stageBotIds?.getOrNull(activeState.currentStageIndex)
        if (activeStageBotId != null) {
            setThreadAiState(activeStageBotId, AiStreamState.Idle)
        }
        workflowRunStateFlow.update { it?.copy(isRunning = false) }
        _toastEvents.tryEmit("Pipeline stopped")
    }

    fun handoffBotToBot(
        sourceBotId: String,
        targetBotId: String,
        handoffNote: String,
        openTargetAfter: Boolean
    ) {
        val cleanedNote = handoffNote.trim()
        if (cleanedNote.isEmpty()) {
            _toastEvents.tryEmit("Handoff instructions cannot be empty")
            return
        }
        val stateSnapshot = uiState.value
        val sourceBot = stateSnapshot.threads.find { it.id == sourceBotId }
        val targetBot = stateSnapshot.threads.find { it.id == targetBotId } ?: return
        val resolvedEngine = resolveBotEngine(
            thread = targetBot,
            endpoints = stateSnapshot.endpoints,
            sectionWorkflows = stateSnapshot.sectionWorkflows,
            customSections = stateSnapshot.customSections,
            globalActiveOpenAiId = stateSnapshot.activeOpenAiEndpointId,
            globalGeminiTier = stateSnapshot.preferredModelTier
        )
        setThreadAiState(
            targetBot.id,
            AiStreamState.Streaming(
                threadId = targetBot.id,
                partialText = "",
                statusLabel = "Handoff from ${sourceBot?.title ?: "teammate"}…"
            )
        )
        activeJobsByThread[targetBot.id]?.cancel()
        activeJobsByThread[targetBot.id] = viewModelScope.launch {
            try {
                val (resolved, reply) = repository.handoffBetweenBots(
                    sourceBot = sourceBot,
                    targetThreadId = targetBot.id,
                    handoffNote = cleanedNote,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                )
                setThreadAiState(targetBot.id, AiStreamState.Idle)
                if (openTargetAfter) {
                    repository.setActiveThreadId(resolved.id)
                }
                recordActivity("Bot Handoff", "${sourceBot?.title ?: sourceBotId} → ${resolved.title}")
                notifyTaskDone(resolved.id, resolved.title, reply)
                _toastEvents.tryEmit("Handed off to ${resolved.title}")
            } catch (e: CancellationException) {
                setThreadAiState(targetBot.id, AiStreamState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Bot handoff failed", e)
                val msg = e.localizedMessage ?: "Bot handoff failed"
                setThreadAiState(targetBot.id, AiStreamState.Error(targetBot.id, msg))
                recordActivity("Handoff Error", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                activeJobsByThread.remove(targetBot.id)
            }
        }
    }

    fun renameCustomSection(oldName: String, newName: String) {
        val cleanedNew = newName.trim()
        if (cleanedNew.isEmpty()) {
            _toastEvents.tryEmit("Section name cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.renameCustomSection(oldName, cleanedNew)
            recordActivity("Section Renamed", "\"$oldName\" → \"$cleanedNew\"")
            _toastEvents.tryEmit("Renamed to \"$cleanedNew\"")
        }
    }

    fun duplicateEndpoint(endpoint: EndpointConfig) {
        viewModelScope.launch {
            val copy = endpoint.copy(
                id = "ep-${UUID.randomUUID().toString().take(6)}",
                name = "${endpoint.name.take(40)} Copy",
                hasApiKey = false,
                lastProbeSuccess = null,
                lastProbeStatus = "Cloned profile • Add API key if required",
                lastLatencyMs = null,
                lastCheckedAt = null
            )
            repository.saveEndpoint(config = copy)
            recordActivity("Profile Duplicated", "Created ${copy.name}")
            _toastEvents.tryEmit("Duplicated ${endpoint.name}")
        }
    }

    fun probeAllEndpoints() {
        val all = uiState.value.endpoints
        if (all.isEmpty()) {
            _toastEvents.tryEmit("No saved endpoints to probe")
            return
        }
        viewModelScope.launch {
            endpointFormFlow.value = endpointFormFlow.value.copy(isProbing = true)
            var reachable = 0
            all.forEach { ep ->
                val result = repository.probeAndRecordEndpoint(ep)
                if (result.isReachable) reachable++
            }
            val msg = "Probed ${all.size} endpoints · $reachable reachable"
            endpointFormFlow.value = endpointFormFlow.value.copy(
                isProbing = false,
                probeBanner = msg
            )
            recordActivity("Health Check Complete", msg, isError = reachable == 0)
            _toastEvents.tryEmit(msg)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHapticsEnabled(enabled)
        }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReducedMotion(enabled)
        }
    }

    fun setAutoScrollStreaming(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoScrollStreaming(enabled)
        }
    }

    fun addCustomSection(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) {
            _toastEvents.tryEmit("Section name cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.addCustomSection(cleaned)
            _toastEvents.tryEmit("Added section \"$cleaned\"")
        }
    }

    fun deleteCustomSection(name: String) {
        viewModelScope.launch {
            repository.deleteCustomSection(name)
            _toastEvents.tryEmit("Removed section \"$name\"")
        }
    }

    fun toggleSectionExpanded(name: String) {
        viewModelScope.launch {
            repository.toggleSectionExpanded(name)
        }
    }

    private fun formatChatCompletionsDisplayUrl(rawBaseUrl: String): String {
        val trimmed = rawBaseUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/chat/completions", ignoreCase = true) -> trimmed
            else -> "$trimmed/chat/completions"
        }
    }

    fun clearActiveThreadMessages() {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            repository.clearThreadMessages(thread.id)
            setThreadAiState(thread.id, AiStreamState.Idle)
            _toastEvents.tryEmit("Cleared ${thread.title} history")
        }
    }

    fun createSpecialistBot(
        title: String,
        roleLabel: String,
        shape: BotAvatarShape,
        accentHex: Long,
        systemInstruction: String,
        avatarStyle: BotAvatarStyle = BotAvatarStyle.PLUSH,
        sectionName: String? = null,
        assignedEndpointId: String? = null,
        agentKind: CodingAgentKind = CodingAgentKind.OPENCODE,
        workspaceFolder: String? = null,
        approvalPolicy: ToolApprovalPolicy = ToolApprovalPolicy.ASK_SENSITIVE
    ) {
        if (title.isBlank()) {
            _toastEvents.tryEmit("Bot name is required")
            return
        }
        viewModelScope.launch {
            val created = repository.createSpecialistBot(
                title = title,
                roleLabel = roleLabel,
                avatarShape = shape,
                accentHex = accentHex,
                systemInstruction = systemInstruction.ifBlank {
                    "You are $title, a helpful general, coding, and app-building assistant in OpenCode Bot."
                },
                avatarStyle = avatarStyle,
                sectionName = sectionName,
                assignedEndpointId = assignedEndpointId,
                agentKind = agentKind,
                workspaceFolder = workspaceFolder,
                approvalPolicy = approvalPolicy
            )
            repository.setActiveThreadId(created.id)
            recordActivity("New Specialist Created", "Added ${created.title} (${agentKind.displayName})")
            _toastEvents.tryEmit("Created ${created.title}")
        }
    }

    fun createGroupChat(
        title: String,
        subtitle: String,
        memberThreadIds: List<String>,
        accentHex: Long = 0xFF7B61FFL,
        systemInstruction: String = "",
        workspaceFolder: String? = null
    ) {
        if (title.isBlank()) {
            _toastEvents.tryEmit("Group chat name is required")
            return
        }
        if (memberThreadIds.size < 2) {
            _toastEvents.tryEmit("Select at least 2 bots for a group chat")
            return
        }
        viewModelScope.launch {
            val created = repository.createGroupChat(
                title = title,
                roleLabel = subtitle,
                memberIds = memberThreadIds,
                accentHex = accentHex,
                systemInstruction = systemInstruction,
                workspaceFolder = workspaceFolder
            )
            repository.setActiveThreadId(created.id)
            recordActivity("Group Chat Created", "${created.title} (${memberThreadIds.size} bots)")
            _toastEvents.tryEmit("Created group ${created.title}")
        }
    }

    fun applyOpenAiPreset(preset: OpenAiPreset) {
        val current = endpointFormFlow.value
        val validation = EndpointValidator.validate(
            name = preset.defaultName,
            rawUrl = preset.baseUrl,
            timeoutMsText = preset.timeoutMs,
            headerKey = current.headerKey,
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = preset.defaultModel
        )
        endpointFormFlow.value = current.copy(
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            name = preset.defaultName,
            url = preset.baseUrl,
            modelName = preset.defaultModel,
            timeoutMsText = preset.timeoutMs,
            validation = validation,
            availableModels = emptyList(),
            probeBanner = "Loaded ${preset.label} preset — add an optional API key, fetch models, or save."
        )
    }

    fun updateEndpointForm(
        endpointType: EndpointType? = null,
        name: String? = null,
        url: String? = null,
        modelName: String? = null,
        apiKeyInput: String? = null,
        clearStoredApiKey: Boolean? = null,
        timeoutMsText: String? = null,
        headerKey: String? = null
    ) {
        val current = endpointFormFlow.value
        val nextType = endpointType ?: current.endpointType
        val nextName = name ?: current.name
        val nextUrl = url ?: current.url
        val nextModel = modelName ?: current.modelName
        val nextApiKey = apiKeyInput ?: current.apiKeyInput
        val nextClearKey = clearStoredApiKey ?: (if (!apiKeyInput.isNullOrBlank()) false else current.clearStoredApiKey)
        val nextTimeout = timeoutMsText ?: current.timeoutMsText
        val nextHeader = headerKey ?: current.headerKey

        val validation = EndpointValidator.validate(
            name = nextName,
            rawUrl = nextUrl,
            timeoutMsText = nextTimeout,
            headerKey = nextHeader,
            endpointType = nextType,
            modelName = nextModel
        )
        endpointFormFlow.value = current.copy(
            endpointType = nextType,
            name = nextName,
            url = nextUrl,
            modelName = nextModel,
            apiKeyInput = nextApiKey,
            clearStoredApiKey = nextClearKey,
            timeoutMsText = nextTimeout,
            headerKey = nextHeader,
            validation = validation,
            probeBanner = null
        )
    }

    fun loadEndpointIntoForm(endpoint: EndpointConfig) {
        val validation = EndpointValidator.validate(
            name = endpoint.name,
            rawUrl = endpoint.baseUrl,
            timeoutMsText = endpoint.timeoutMs.toString(),
            headerKey = endpoint.headerKey,
            endpointType = endpoint.type,
            modelName = endpoint.modelName
        )
        endpointFormFlow.value = EndpointFormState(
            editingId = endpoint.id,
            endpointType = endpoint.type,
            name = endpoint.name,
            url = endpoint.baseUrl,
            modelName = endpoint.modelName,
            apiKeyInput = "",
            hasStoredApiKey = endpoint.hasApiKey,
            clearStoredApiKey = false,
            timeoutMsText = endpoint.timeoutMs.toString(),
            headerKey = endpoint.headerKey,
            validation = validation,
            hasAttemptedSubmit = false,
            isProbing = false,
            isFetchingModels = false,
            availableModels = emptyList(),
            probeBanner = endpoint.lastProbeStatus
        )
    }

    fun resetEndpointForm() {
        endpointFormFlow.value = EndpointFormState()
    }

    fun validateAndSaveEndpoint() {
        val current = endpointFormFlow.value
        val validation = EndpointValidator.validate(
            name = current.name,
            rawUrl = current.url,
            timeoutMsText = current.timeoutMsText,
            headerKey = current.headerKey,
            endpointType = current.endpointType,
            modelName = current.modelName
        )
        if (!validation.isValid) {
            endpointFormFlow.value = current.copy(
                validation = validation,
                hasAttemptedSubmit = true
            )
            _toastEvents.tryEmit("Fix invalid endpoint configuration fields")
            return
        }

        viewModelScope.launch {
            val isNew = current.editingId == null
            val config = EndpointConfig(
                id = current.editingId ?: "ep-${UUID.randomUUID().toString().take(6)}",
                name = current.name.trim(),
                baseUrl = validation.normalizedUrl,
                timeoutMs = validation.parsedTimeoutMs,
                headerKey = current.headerKey.trim(),
                isEnabled = true,
                type = current.endpointType,
                modelName = if (current.endpointType == EndpointType.OPENAI_COMPATIBLE) {
                    current.modelName.trim()
                } else {
                    ""
                },
                hasApiKey = current.hasStoredApiKey && !current.clearStoredApiKey,
                lastProbeStatus = "Validated syntax • Ready to probe"
            )
            val saved = repository.saveEndpoint(
                config = config,
                newApiKey = current.apiKeyInput.takeIf { it.isNotBlank() },
                clearApiKey = current.clearStoredApiKey
            )
            if (isNew && saved.type == EndpointType.OPENAI_COMPATIBLE && uiState.value.activeOpenAiEndpointId == null) {
                repository.setActiveOpenAiEndpointId(saved.id)
            }
            endpointFormFlow.value = EndpointFormState(
                endpointType = saved.type,
                probeBanner = if (saved.type == EndpointType.OPENAI_COMPATIBLE) {
                    "Saved ${saved.name} (${saved.modelName})"
                } else {
                    "Saved ${saved.name}"
                }
            )
            recordActivity("Endpoint Saved", "${saved.name} -> ${saved.baseUrl}")
            _toastEvents.tryEmit("Endpoint validated and saved")
        }
    }

    fun fetchModelsForCurrentForm() {
        val current = endpointFormFlow.value
        val urlValidation = EndpointValidator.validate(
            name = current.name.ifBlank { "OpenAI Endpoint" },
            rawUrl = current.url,
            timeoutMsText = current.timeoutMsText,
            headerKey = current.headerKey,
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = current.modelName.ifBlank { "placeholder" }
        )
        if (urlValidation.urlError != null || urlValidation.timeoutError != null || urlValidation.headerError != null) {
            endpointFormFlow.value = current.copy(
                validation = EndpointValidator.validate(
                    name = current.name,
                    rawUrl = current.url,
                    timeoutMsText = current.timeoutMsText,
                    headerKey = current.headerKey,
                    endpointType = EndpointType.OPENAI_COMPATIBLE,
                    modelName = current.modelName
                ),
                hasAttemptedSubmit = true
            )
            return
        }

        val tempConfig = EndpointConfig(
            id = current.editingId ?: "__temp_fetch__",
            name = current.name.ifBlank { "OpenAI Endpoint" },
            baseUrl = urlValidation.normalizedUrl,
            timeoutMs = urlValidation.parsedTimeoutMs,
            headerKey = current.headerKey.trim(),
            isEnabled = true,
            type = EndpointType.OPENAI_COMPATIBLE,
            modelName = current.modelName.trim()
        )

        viewModelScope.launch {
            endpointFormFlow.value = endpointFormFlow.value.copy(isFetchingModels = true, probeBanner = null)
            try {
                val result = repository.fetchModelsForEndpoint(
                    config = tempConfig,
                    overrideApiKey = current.apiKeyInput.takeIf { it.isNotBlank() }
                )
                val nextModel = current.modelName.ifBlank { result.models.firstOrNull().orEmpty() }
                val updatedValidation = EndpointValidator.validate(
                    name = current.name,
                    rawUrl = urlValidation.normalizedUrl,
                    timeoutMsText = current.timeoutMsText,
                    headerKey = current.headerKey,
                    endpointType = EndpointType.OPENAI_COMPATIBLE,
                    modelName = nextModel
                )
                val banner = if (result.models.isNotEmpty()) {
                    "Discovered ${result.models.size} model${if (result.models.size == 1) "" else "s"} (${result.latencyMs}ms)"
                } else {
                    "Connected (${result.latencyMs}ms), but /models returned an empty list"
                }
                endpointFormFlow.value = endpointFormFlow.value.copy(
                    isFetchingModels = false,
                    modelName = nextModel,
                    validation = updatedValidation,
                    availableModels = result.models,
                    probeBanner = banner
                )
                _toastEvents.tryEmit(banner)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to fetch models"
                endpointFormFlow.value = endpointFormFlow.value.copy(
                    isFetchingModels = false,
                    probeBanner = msg
                )
                _toastEvents.tryEmit(msg)
            }
        }
    }

    fun probeEndpoint(config: EndpointConfig) {
        endpointFormFlow.value = endpointFormFlow.value.copy(isProbing = true)
        viewModelScope.launch {
            val result = repository.probeAndRecordEndpoint(config)
            val summary = "${config.name}: ${result.statusText} (${result.latencyMs}ms)"
            endpointFormFlow.value = endpointFormFlow.value.copy(
                isProbing = false,
                probeBanner = summary,
                availableModels = if (config.id == endpointFormFlow.value.editingId && result.discoveredModels.isNotEmpty()) {
                    result.discoveredModels
                } else {
                    endpointFormFlow.value.availableModels
                }
            )
            recordActivity(
                title = if (result.isReachable) "Endpoint Reachable" else "Endpoint Probe Failed",
                detail = summary,
                isError = !result.isReachable
            )
            _toastEvents.tryEmit(summary)
        }
    }

    fun probeCurrentFormEndpoint() {
        val current = endpointFormFlow.value
        val validation = EndpointValidator.validate(
            name = current.name,
            rawUrl = current.url,
            timeoutMsText = current.timeoutMsText,
            headerKey = current.headerKey,
            endpointType = current.endpointType,
            modelName = current.modelName
        )
        if (!validation.isValid) {
            endpointFormFlow.value = current.copy(
                validation = validation,
                hasAttemptedSubmit = true
            )
            return
        }
        val config = EndpointConfig(
            id = current.editingId ?: "ep-${UUID.randomUUID().toString().take(6)}",
            name = current.name.trim(),
            baseUrl = validation.normalizedUrl,
            timeoutMs = validation.parsedTimeoutMs,
            headerKey = current.headerKey.trim(),
            isEnabled = true,
            type = current.endpointType,
            modelName = if (current.endpointType == EndpointType.OPENAI_COMPATIBLE) {
                current.modelName.trim()
            } else {
                ""
            }
        )
        viewModelScope.launch {
            endpointFormFlow.value = current.copy(isProbing = true, hasAttemptedSubmit = true)
            val saved = repository.saveEndpoint(
                config = config,
                newApiKey = current.apiKeyInput.takeIf { it.isNotBlank() },
                clearApiKey = current.clearStoredApiKey
            )
            val result = repository.probeAndRecordEndpoint(saved)
            val summary = "${result.statusText} (${result.latencyMs}ms)"
            endpointFormFlow.value = endpointFormFlow.value.copy(
                editingId = saved.id,
                apiKeyInput = "",
                hasStoredApiKey = saved.hasApiKey,
                clearStoredApiKey = false,
                isProbing = false,
                availableModels = result.discoveredModels,
                probeBanner = summary
            )
            recordActivity(
                title = if (result.isReachable) "Endpoint Validated" else "Probe Warning",
                detail = "${saved.name}: $summary",
                isError = !result.isReachable
            )
        }
    }

    fun deleteEndpoint(endpointId: String) {
        val activeOpenAiId = uiState.value.activeOpenAiEndpointId
        viewModelScope.launch {
            repository.deleteEndpoint(endpointId, activeOpenAiId)
            if (endpointFormFlow.value.editingId == endpointId) {
                endpointFormFlow.value = EndpointFormState()
            }
            _toastEvents.tryEmit("Endpoint removed")
        }
    }

    fun showToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    private fun recordActivity(title: String, detail: String, isError: Boolean = false) {
        val next = listOf(
            WorkspaceActivityEvent(title = title, detail = detail, isError = isError)
        ) + activityFeedFlow.value.take(14)
        activityFeedFlow.value = next
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private data class CoreBundle(
        val seeded: Boolean,
        val threads: List<BotThread>,
        val prefs: com.example.data.local.WorkspacePreferences,
        val messages: List<ChatMessage>,
        val endpoints: List<EndpointConfig>
    )

    private data class InteractiveBundle(
        val query: String,
        val searchVisible: Boolean,
        val threadStates: Map<String, AiStreamState>,
        val triageRunning: Boolean,
        val bitmap: Bitmap?
    )

    private data class LiveCollabBundle(
        val approvals: List<PendingToolApproval>,
        val remoteDesktop: RemoteDesktopUiState,
        val transformState: MessageTransformState?,
        val unifiedSearch: UnifiedSearchUiState,
        val workflowRunState: WorkflowPipelineRunState?
    )

    // Live Computer, Terminal, Files, Browser & Memory actions
    fun setRealLinuxShellMode(enabled: Boolean) {
        val thread = uiState.value.activeThread
        val cwd = if (enabled && thread != null) {
            repository.currentLinuxWorkingDir(thread.id)
        } else {
            "~"
        }
        computerStateFlow.value = computerStateFlow.value.copy(
            useRealLinuxShell = enabled,
            currentWorkingDir = cwd
        )
    }

    fun stopTerminalCommand() {
        val cancelled = repository.stopLinuxCommand()
        if (cancelled) {
            _toastEvents.tryEmit("Sent SIGKILL to running process")
        }
    }

    fun runTerminalCommand(rawCommand: String) {
        val thread = uiState.value.activeThread ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        if (cmd == "clear") {
            clearTerminalHistory()
            return
        }
        val useReal = computerStateFlow.value.useRealLinuxShell
        viewModelScope.launch {
            computerStateFlow.value = computerStateFlow.value.copy(isRunningCommand = true)
            val result = if (useReal) {
                repository.runLinuxShellCommand(thread.id, cmd)
            } else {
                repository.runShellCommand(thread.id, cmd)
            }
            val updatedHistory = (computerStateFlow.value.terminalHistory + result).takeLast(60)
            computerStateFlow.value = computerStateFlow.value.copy(
                terminalHistory = updatedHistory,
                isRunningCommand = false,
                currentWorkingDir = result.workingDir,
                lastExitCode = result.exitCode
            )
            refreshWorkspaceFiles()
        }
    }

    fun clearTerminalHistory() {
        computerStateFlow.value = computerStateFlow.value.copy(
            terminalHistory = emptyList(),
            lastExitCode = null
        )
    }

    fun runCommandAndPostToChat(
        rawCommand: String,
        postToChat: Boolean = true,
        onComplete: ((ShellCommandResult) -> Unit)? = null
    ) {
        val thread = uiState.value.activeThread ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        if (cmd == "clear") {
            clearTerminalHistory()
            return
        }
        val useReal = computerStateFlow.value.useRealLinuxShell
        viewModelScope.launch {
            computerStateFlow.value = computerStateFlow.value.copy(isRunningCommand = true)
            val result = if (postToChat) {
                repository.runCommandAndPostToChat(thread.id, cmd, useRealLinux = useReal)
            } else if (useReal) {
                repository.runLinuxShellCommand(thread.id, cmd)
            } else {
                repository.runShellCommand(thread.id, cmd)
            }
            val updatedHistory = (computerStateFlow.value.terminalHistory + result).takeLast(60)
            computerStateFlow.value = computerStateFlow.value.copy(
                terminalHistory = updatedHistory,
                isRunningCommand = false,
                currentWorkingDir = result.workingDir,
                lastExitCode = result.exitCode
            )
            refreshWorkspaceFiles()
            if (!result.isSuccess) {
                _toastEvents.tryEmit("Command failed (exit ${result.exitCode})")
            } else if (postToChat) {
                _toastEvents.tryEmit("Posted output for '$cmd'")
            }
            recordActivity(
                if (result.isSuccess) "Command Executed" else "Command Failed",
                "$ $cmd (${result.durationMs}ms · exit ${result.exitCode})"
            )
            onComplete?.invoke(result)
        }
    }

    fun switchBotAgentKind(threadId: String, kind: CodingAgentKind) {
        val thread = uiState.value.threads.find { it.id == threadId } ?: return
        viewModelScope.launch {
            repository.updateBotProfile(
                threadId = thread.id,
                title = thread.title,
                roleLabel = thread.roleLabel,
                avatarShape = thread.avatarShape,
                accentHex = thread.accentHex,
                instruction = thread.systemInstruction,
                avatarStyle = thread.avatarStyle,
                agentKind = kind,
                workspaceFolder = thread.workspaceFolder,
                approvalPolicy = thread.approvalPolicy,
                groupMemberIds = thread.groupMemberIds
            )
            if (kind == CodingAgentKind.GEMINI_NATIVE) {
                repository.setBotEndpointAssignment(thread.id, null)
            }
            _toastEvents.tryEmit("Switched ${thread.title} to ${kind.displayName}")
            recordActivity("Agent Switched", "${thread.title} -> ${kind.displayName}")
        }
    }

    fun quickConnectCodingAgent(
        threadId: String,
        kind: CodingAgentKind,
        endpointName: String,
        rawUrl: String,
        modelName: String,
        apiKey: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit
    ) {
        val thread = uiState.value.threads.find { it.id == threadId } ?: return
        if (kind == CodingAgentKind.GEMINI_NATIVE) {
            switchBotAgentKind(threadId, CodingAgentKind.GEMINI_NATIVE)
            onSuccess()
            return
        }
        val effectiveName = endpointName.trim().ifBlank { kind.displayName }
        val effectiveModel = modelName.trim().ifBlank { kind.suggestedModel }
        val validation = EndpointValidator.validate(
            name = effectiveName,
            rawUrl = rawUrl,
            timeoutMsText = "60000",
            headerKey = "Authorization",
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = effectiveModel
        )
        if (!validation.isValid) {
            val err = validation.urlError ?: validation.modelError ?: validation.nameError ?: "Invalid agent endpoint"
            onError(err)
            return
        }
        viewModelScope.launch {
            val config = EndpointConfig(
                id = "ep-${UUID.randomUUID().toString().take(6)}",
                name = effectiveName,
                baseUrl = validation.normalizedUrl,
                timeoutMs = validation.parsedTimeoutMs,
                headerKey = "Authorization",
                isEnabled = true,
                type = EndpointType.OPENAI_COMPATIBLE,
                modelName = effectiveModel,
                hasApiKey = apiKey.isNotBlank(),
                lastProbeStatus = "Connected via Quick Hub"
            )
            val saved = repository.saveEndpoint(
                config = config,
                newApiKey = apiKey.takeIf { it.isNotBlank() },
                clearApiKey = false
            )
            repository.updateBotProfile(
                threadId = thread.id,
                title = thread.title,
                roleLabel = thread.roleLabel,
                avatarShape = thread.avatarShape,
                accentHex = thread.accentHex,
                instruction = thread.systemInstruction,
                avatarStyle = thread.avatarStyle,
                agentKind = kind,
                workspaceFolder = thread.workspaceFolder,
                approvalPolicy = thread.approvalPolicy,
                groupMemberIds = thread.groupMemberIds
            )
            repository.setBotEndpointAssignment(thread.id, saved.id)
            recordActivity("Agent Connected", "${thread.title} -> ${kind.displayName} (${saved.baseUrl})")
            _toastEvents.tryEmit("Connected ${thread.title} to ${kind.displayName}")
            probeEndpoint(saved)
            onSuccess()
        }
    }

    fun runScriptInConsole(
        language: String,
        code: String,
        scriptPath: String? = null,
        saveFirst: Boolean = false,
        envOverride: Map<String, String> = emptyMap()
    ) {
        val thread = uiState.value.activeThread ?: return
        if (code.isBlank()) return
        val cleanedPath = scriptPath?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            computerStateFlow.value = computerStateFlow.value.copy(isRunningScript = true)
            runCatching {
                repository.runScript(
                    threadId = thread.id,
                    language = language,
                    code = code,
                    scriptPath = cleanedPath,
                    saveFirst = saveFirst,
                    envOverride = envOverride
                )
            }.onSuccess { result ->
                val updatedHistory = (computerStateFlow.value.scriptHistory + result).takeLast(30)
                computerStateFlow.value = computerStateFlow.value.copy(
                    scriptHistory = updatedHistory,
                    isRunningScript = false
                )
                if (saveFirst && cleanedPath != null) {
                    _toastEvents.tryEmit("Saved $cleanedPath")
                }
                refreshWorkspaceFiles()
            }.onFailure { err ->
                computerStateFlow.value = computerStateFlow.value.copy(isRunningScript = false)
                _toastEvents.tryEmit(err.localizedMessage ?: "Script execution failed")
            }
        }
    }

    fun setSandboxEnvVar(key: String, value: String) {
        viewModelScope.launch {
            repository.setSandboxEnvVar(key, value)
        }
    }

    fun removeSandboxEnvVar(key: String) {
        viewModelScope.launch {
            repository.removeSandboxEnvVar(key)
        }
    }

    fun setSandboxEnvVars(vars: Map<String, String>) {
        viewModelScope.launch {
            repository.setSandboxEnvVars(vars)
        }
    }

    fun updateUnifiedSearchQuery(query: String) {
        unifiedSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            unifiedSearchFlow.value = UnifiedSearchUiState(
                query = query,
                isSearching = false,
                results = UnifiedSearchResults()
            )
            return
        }
        unifiedSearchFlow.update { it.copy(query = query, isSearching = true) }
        unifiedSearchJob = viewModelScope.launch {
            delay(180L)
            val threadsSnapshot = uiState.value.threads
            val results = runCatching {
                repository.unifiedSearch(trimmed, threadsSnapshot)
            }.getOrDefault(UnifiedSearchResults(query = trimmed))
            unifiedSearchFlow.update {
                if (it.query == query) {
                    it.copy(isSearching = false, results = results)
                } else {
                    it
                }
            }
        }
    }

    fun clearScriptHistory() {
        computerStateFlow.value = computerStateFlow.value.copy(scriptHistory = emptyList())
    }

    fun readWorkspaceScript(relativePath: String, onLoaded: (String) -> Unit) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            runCatching {
                repository.readWorkspaceFile(thread.id, relativePath, FileScope.BOT)
            }.onSuccess { text ->
                onLoaded(text)
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Failed to load script")
            }
        }
    }

    fun setFileScope(scope: FileScope) {
        computerStateFlow.value = computerStateFlow.value.copy(
            fileScope = scope,
            openFilePath = null,
            openFileContent = ""
        )
        refreshWorkspaceFiles(scope)
    }

    fun refreshWorkspaceFiles(scope: FileScope = computerStateFlow.value.fileScope) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            val files = repository.listWorkspaceFiles(thread.id, scope)
            computerStateFlow.value = computerStateFlow.value.copy(
                fileScope = scope,
                workspaceFiles = files
            )
        }
    }

    fun openWorkspaceFile(relativePath: String) {
        val thread = uiState.value.activeThread ?: return
        val scope = computerStateFlow.value.fileScope
        viewModelScope.launch {
            runCatching {
                repository.readWorkspaceFile(thread.id, relativePath, scope)
            }.onSuccess { text ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    openFilePath = relativePath,
                    openFileContent = text
                )
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Failed to read file")
            }
        }
    }

    fun closeWorkspaceFile() {
        computerStateFlow.value = computerStateFlow.value.copy(
            openFilePath = null,
            openFileContent = ""
        )
    }

    fun saveWorkspaceFile(path: String, content: String) {
        val thread = uiState.value.activeThread ?: return
        val scope = computerStateFlow.value.fileScope
        if (path.isBlank()) {
            _toastEvents.tryEmit("File path is required")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.writeWorkspaceFile(thread.id, path.trim(), content, scope)
            }.onSuccess { entry ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    openFilePath = entry.relativePath,
                    openFileContent = content
                )
                refreshWorkspaceFiles(scope)
                _toastEvents.tryEmit("Saved ${entry.relativePath}")
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not save file")
            }
        }
    }

    fun deleteWorkspaceFile(relativePath: String) {
        val thread = uiState.value.activeThread ?: return
        val scope = computerStateFlow.value.fileScope
        viewModelScope.launch {
            runCatching {
                repository.deleteWorkspaceFile(thread.id, relativePath, scope)
            }.onSuccess { removed ->
                if (removed) {
                    if (computerStateFlow.value.openFilePath == relativePath) {
                        closeWorkspaceFile()
                    }
                    refreshWorkspaceFiles(scope)
                    _toastEvents.tryEmit("Deleted $relativePath")
                }
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not delete file")
            }
        }
    }



    fun browseLiveUrl(rawUrl: String) {
        val thread = uiState.value.activeThread ?: return
        if (rawUrl.isBlank()) return
        viewModelScope.launch {
            computerStateFlow.value = computerStateFlow.value.copy(
                isBrowsing = true,
                browserError = null
            )
            runCatching {
                repository.browseUrl(thread.id, rawUrl)
            }.onSuccess { page ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    browserResult = page,
                    isBrowsing = false,
                    browserError = null
                )
            }.onFailure { err ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    isBrowsing = false,
                    browserError = err.localizedMessage ?: "Failed to load URL"
                )
            }
        }
    }

    fun addBotMemory(key: String, value: String, category: String = "fact") {
        val thread = uiState.value.activeThread ?: return
        if (key.isBlank() || value.isBlank()) {
            _toastEvents.tryEmit("Memory key and value are required")
            return
        }
        viewModelScope.launch {
            repository.saveMemory(thread.id, key, value, category)
            _toastEvents.tryEmit("Saved memory: $key")
        }
    }

    fun deleteBotMemory(memoryId: Long) {
        viewModelScope.launch {
            repository.deleteMemoryById(memoryId)
        }
    }

    fun clearBotToolLogs() {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            repository.clearToolLogs(thread.id)
            _toastEvents.tryEmit("Cleared tool history")
        }
    }



    // Secure Remote Computer Screen & Control
    fun connectRemoteComputer(
        hostUrl: String,
        label: String,
        allowInsecureLan: Boolean,
        bearerToken: String?,
        clearToken: Boolean = false
    ) {
        val validation = RemoteComputerConfig.validateHostUrl(hostUrl, allowInsecureLan)
        if (!validation.isValid) {
            remoteDesktopFlow.update {
                it.copy(
                    isConnecting = false,
                    isConnected = false,
                    errorMessage = validation.message,
                    securityLevel = validation.securityLevel
                )
            }
            _toastEvents.tryEmit(validation.message)
            return
        }
        viewModelScope.launch {
            remoteDesktopFlow.update {
                it.copy(
                    isConnecting = true,
                    errorMessage = null,
                    securityLevel = validation.securityLevel
                )
            }
            repository.saveRemoteComputerConfig(
                hostUrl = validation.normalizedUrl,
                label = label,
                allowInsecureLan = allowInsecureLan,
                bearerToken = bearerToken,
                clearToken = clearToken
            )
            val token = repository.getRemoteToken()
            runCatching {
                val health = repository.remoteBridge.checkHealth(
                    hostUrl = validation.normalizedUrl,
                    allowInsecureLan = allowInsecureLan,
                    bearerToken = token
                )
                val firstFrame = runCatching {
                    repository.remoteBridge.fetchScreenFrame(
                        hostUrl = validation.normalizedUrl,
                        allowInsecureLan = allowInsecureLan,
                        bearerToken = token
                    )
                }.getOrNull()
                health to firstFrame
            }.onSuccess { (health, frame) ->
                remoteDesktopFlow.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = true,
                        isStreamingScreen = true,
                        health = health,
                        screenBitmap = frame?.bitmap ?: it.screenBitmap,
                        screenLatencyMs = frame?.latencyMs ?: health.latencyMs,
                        securityLevel = validation.securityLevel,
                        errorMessage = null
                    )
                }
                startRemoteScreenPolling()
                recordActivity("Remote Host Connected", "${health.hostname} (${validation.securityLevel.label})")
                _toastEvents.tryEmit("Connected to ${health.hostname}")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to connect to remote host"
                remoteDesktopFlow.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = false,
                        isStreamingScreen = false,
                        errorMessage = msg
                    )
                }
                recordActivity("Remote Host Error", msg, isError = true)
                _toastEvents.tryEmit(msg)
            }
        }
    }

    fun disconnectRemoteComputer() {
        remoteScreenPollJob?.cancel()
        remoteScreenPollJob = null
        remoteDesktopFlow.update {
            it.copy(
                isConnecting = false,
                isConnected = false,
                isStreamingScreen = false
            )
        }
        _toastEvents.tryEmit("Disconnected remote session")
    }

    fun refreshRemoteScreenNow() {
        val state = uiState.value.remoteDesktopState
        if (!state.isConnected) return
        viewModelScope.launch {
            val token = repository.getRemoteToken()
            runCatching {
                repository.remoteBridge.fetchScreenFrame(
                    hostUrl = state.config.hostUrl,
                    allowInsecureLan = state.config.allowInsecureLan,
                    bearerToken = token
                )
            }.onSuccess { frame ->
                remoteDesktopFlow.update {
                    it.copy(
                        screenBitmap = frame.bitmap,
                        screenLatencyMs = frame.latencyMs,
                        errorMessage = null
                    )
                }
            }
        }
    }

    private fun startRemoteScreenPolling() {
        remoteScreenPollJob?.cancel()
        remoteScreenPollJob = viewModelScope.launch {
            while (isActive) {
                val snap = uiState.value.remoteDesktopState
                if (!snap.isConnected || !snap.isStreamingScreen) break
                val token = repository.getRemoteToken()
                runCatching {
                    repository.remoteBridge.fetchScreenFrame(
                        hostUrl = snap.config.hostUrl,
                        allowInsecureLan = snap.config.allowInsecureLan,
                        bearerToken = token
                    )
                }.onSuccess { frame ->
                    remoteDesktopFlow.update {
                        it.copy(
                            screenBitmap = frame.bitmap,
                            screenLatencyMs = frame.latencyMs,
                            errorMessage = null
                        )
                    }
                }.onFailure { err ->
                    remoteDesktopFlow.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Frame fetch interrupted")
                    }
                }
                delay(snap.config.pollIntervalMs.toLong().coerceIn(400L, 5_000L))
            }
        }
    }

    fun sendRemotePointerEvent(action: String, normalizedX: Float, normalizedY: Float) {
        val state = uiState.value.remoteDesktopState
        if (!state.isConnected) return
        viewModelScope.launch {
            val token = repository.getRemoteToken()
            runCatching {
                repository.remoteBridge.sendPointerEvent(
                    hostUrl = state.config.hostUrl,
                    allowInsecureLan = state.config.allowInsecureLan,
                    bearerToken = token,
                    action = action,
                    normalizedX = normalizedX,
                    normalizedY = normalizedY
                )
            }.onSuccess {
                refreshRemoteScreenNow()
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Pointer command failed")
            }
        }
    }

    fun sendRemoteKeyOrText(key: String? = null, text: String? = null) {
        val state = uiState.value.remoteDesktopState
        if (!state.isConnected) return
        viewModelScope.launch {
            val token = repository.getRemoteToken()
            runCatching {
                repository.remoteBridge.sendKeyOrText(
                    hostUrl = state.config.hostUrl,
                    allowInsecureLan = state.config.allowInsecureLan,
                    bearerToken = token,
                    key = key,
                    text = text
                )
            }.onSuccess {
                refreshRemoteScreenNow()
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Key input failed")
            }
        }
    }

    fun runRemoteShellCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        val state = uiState.value.remoteDesktopState
        if (cmd.isEmpty() || !state.isConnected) return
        viewModelScope.launch {
            remoteDesktopFlow.update { it.copy(isRunningRemoteShell = true) }
            val token = repository.getRemoteToken()
            runCatching {
                repository.remoteBridge.runRemoteShell(
                    hostUrl = state.config.hostUrl,
                    allowInsecureLan = state.config.allowInsecureLan,
                    bearerToken = token,
                    command = cmd
                )
            }.onSuccess { res ->
                val resultEntry = ShellCommandResult(
                    command = cmd,
                    output = res.output.ifBlank { "(exit ${res.exitCode})" },
                    isSuccess = res.exitCode == 0,
                    workingDir = state.health?.hostname ?: "remote",
                    durationMs = res.latencyMs
                )
                remoteDesktopFlow.update {
                    it.copy(
                        isRunningRemoteShell = false,
                        remoteShellHistory = (it.remoteShellHistory + resultEntry).takeLast(30)
                    )
                }
                refreshRemoteScreenNow()
            }.onFailure { err ->
                val failEntry = ShellCommandResult(
                    command = cmd,
                    output = err.localizedMessage ?: "Remote command error",
                    isSuccess = false,
                    workingDir = "remote",
                    durationMs = 0L
                )
                remoteDesktopFlow.update {
                    it.copy(
                        isRunningRemoteShell = false,
                        remoteShellHistory = (it.remoteShellHistory + failEntry).takeLast(30)
                    )
                }
            }
        }
    }

    fun exportWorkspaceJson(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val state = uiState.value
            val exportMap = mapOf(
                "version" to 1,
                "exportedAt" to System.currentTimeMillis(),
                "threads" to state.threads,
                "endpoints" to state.endpoints,
                "customSections" to state.customSections.toList()
            )
            val json = org.json.JSONObject(exportMap as Map<*, *>).toString(2)
            onResult(json)
        }
    }

    fun importWorkspaceJson(jsonString: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.importWorkspaceBackup(jsonString)
            }.onSuccess {
                onSuccess()
                _toastEvents.tryEmit("Workspace imported successfully")
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Invalid workspace JSON")
                _toastEvents.tryEmit("Import failed: ${err.localizedMessage}")
            }
        }
    }

    private data class AgentExtrasBundle(
        val memories: List<BotMemory>,
        val memoryCountsByThread: Map<String, Int>,
        val skillCountsByThread: Map<String, Int>,
        val toolLogs: List<ToolExecutionLog>,
        val computerState: ComputerUiState,
        val endpointForm: EndpointFormState,
        val activity: List<WorkspaceActivityEvent>
    )

    override fun onCleared() {
        super.onCleared()
        remoteScreenPollJob?.cancel()
        unifiedSearchJob?.cancel()
        workflowPipelineJob?.cancel()
        activeJobsByThread.values.forEach { it.cancel() }
        activeJobsByThread.clear()
    }
}
