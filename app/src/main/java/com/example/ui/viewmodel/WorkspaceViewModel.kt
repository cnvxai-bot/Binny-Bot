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
import com.example.data.apk.ApkInspectorService
import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.ScriptExecutionResult
import com.example.data.local.PreferencesRepository
import com.example.data.local.SecureCredentialStore
import com.example.data.local.WorkspaceDatabase
import com.example.data.network.EndpointProbeService
import com.example.data.repository.WorkspaceRepository
import com.example.domain.model.ApkInspectionReport
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotMemory
import com.example.domain.model.BotReplyTransformMode
import com.example.domain.model.BotThread
import com.example.domain.model.BrowseResult
import com.example.domain.model.ChatMessage
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.ExportedReport
import com.example.domain.model.FileScope
import com.example.domain.model.GEMINI_OVERRIDE_PREFIX
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.ReportFormat
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.ShellCommandResult
import com.example.domain.model.ToolExecutionLog
import com.example.domain.model.WorkspaceFileEntry
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import com.example.domain.validation.EndpointValidationResult
import com.example.domain.validation.EndpointValidator
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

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

data class HexEditorFileState(
    val filePath: String,
    val scope: FileScope,
    val bytes: ByteArray,
    val loadId: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HexEditorFileState) return false
        return filePath == other.filePath &&
            scope == other.scope &&
            loadId == other.loadId &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = filePath.hashCode()
        result = 31 * result + scope.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + loadId.hashCode()
        return result
    }
}

data class ComputerUiState(
    val terminalHistory: List<ShellCommandResult> = emptyList(),
    val isRunningCommand: Boolean = false,
    val scriptHistory: List<ScriptExecutionResult> = emptyList(),
    val isRunningScript: Boolean = false,
    val fileScope: FileScope = FileScope.BOT,
    val workspaceFiles: List<WorkspaceFileEntry> = emptyList(),
    val openFilePath: String? = null,
    val openFileContent: String = "",
    val hexFile: HexEditorFileState? = null,
    val browserResult: BrowseResult? = null,
    val isBrowsing: Boolean = false,
    val browserError: String? = null
)

data class OpenAiPreset(
    val label: String,
    val defaultName: String,
    val baseUrl: String,
    val defaultModel: String,
    val timeoutMs: String = "30000"
)

val OPEN_AI_PRESETS = listOf(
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
        defaultModel = "llama3.2",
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
    val attachedApk: ApkInspectionReport? = null,
    val isInspectingApk: Boolean = false,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val showSystemApps: Boolean = false,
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
    val activityFeed: List<WorkspaceActivityEvent> = emptyList()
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

    private val apkInspector = ApkInspectorService(application)

    private val searchQueryFlow = MutableStateFlow("")
    private val isSearchVisibleFlow = MutableStateFlow(false)
    private val aiStateFlow = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    private var activeStreamJob: Job? = null
    private val isTriageRunningFlow = MutableStateFlow(false)
    private val messageTransformFlow = MutableStateFlow<MessageTransformState?>(null)
    private val attachedImageFlow = MutableStateFlow<Bitmap?>(null)
    private val attachedApkFlow = MutableStateFlow<ApkInspectionReport?>(null)
    private val isInspectingApkFlow = MutableStateFlow(false)
    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoadingAppsFlow = MutableStateFlow(false)
    private val showSystemAppsFlow = MutableStateFlow(false)
    private val computerStateFlow = MutableStateFlow(ComputerUiState())
    private val endpointFormFlow = MutableStateFlow(EndpointFormState())
    private val activityFeedFlow = MutableStateFlow(
        listOf(
            WorkspaceActivityEvent(
                title = "Live Agent Computer Ready",
                detail = "Sandboxed shell, persistent workspace files, safe web browser, memory, bot spawning & helpers online."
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
        aiStateFlow,
        isTriageRunningFlow,
        attachedImageFlow
    ) { query, searchVisible, aiState, triageRunning, bitmap ->
        InteractiveBundle(query, searchVisible, aiState, triageRunning, bitmap)
    }

    private val apkUiFlow = combine(
        attachedApkFlow,
        isInspectingApkFlow,
        installedAppsFlow,
        isLoadingAppsFlow,
        showSystemAppsFlow
    ) { attachedApk, isInspecting, installedApps, isLoadingApps, showSystem ->
        ApkBundle(attachedApk, isInspecting, installedApps, isLoadingApps, showSystem)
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

    val uiState: StateFlow<WorkspaceUiState> = combine(
        coreDataFlow,
        interactiveUiFlow,
        apkUiFlow,
        agentExtrasFlow,
        messageTransformFlow
    ) { core, interactive, apkUi, extras, transformState ->
        val styledThreads = core.threads.map { thread ->
            val style = if (thread.id in core.prefs.flatBotIds) {
                BotAvatarStyle.FLAT
            } else {
                BotAvatarStyle.PLUSH
            }
            val assignedSection = core.prefs.botSectionAssignments[thread.id]
            val assignedEndpointId = core.prefs.botEndpointAssignments[thread.id]
            thread.copy(
                avatarStyle = style,
                assignedSection = assignedSection,
                assignedEndpointId = assignedEndpointId
            )
        }
        val q = interactive.query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            styledThreads
        } else {
            styledThreads.filter {
                it.title.lowercase().contains(q) ||
                    it.roleLabel.lowercase().contains(q) ||
                    it.lastPreview.lowercase().contains(q)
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
            aiState = interactive.aiState,
            isTriageRunning = interactive.triageRunning,
            attachedImageBitmap = interactive.bitmap,
            attachedApk = apkUi.attachedApk,
            isInspectingApk = apkUi.isInspectingApk,
            installedApps = apkUi.installedApps,
            isLoadingApps = apkUi.isLoadingApps,
            showSystemApps = apkUi.showSystemApps,
            activeMemories = extras.memories,
            toolLogs = extras.toolLogs,
            computerState = extras.computerState,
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
            messageTransformState = transformState,
            endpointForm = extras.endpointForm,
            activityFeed = extras.activity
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

    fun selectThread(threadId: String) {
        viewModelScope.launch {
            repository.setActiveThreadId(threadId)
            if (aiStateFlow.value is AiStreamState.Error) {
                aiStateFlow.value = AiStreamState.Idle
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

    fun attachApkFromUri(uri: Uri) {
        if (isInspectingApkFlow.value) return
        val threadId = uiState.value.activeThread?.id
        viewModelScope.launch {
            isInspectingApkFlow.value = true
            try {
                val report = apkInspector.inspectApkUri(
                    uri = uri,
                    workspace = repository.fileWorkspace,
                    threadId = threadId
                )
                attachedApkFlow.value = report
                refreshWorkspaceFiles(FileScope.BOT)
                val sizeLabel = ApkInspectorService.formatByteSize(report.apkSizeBytes)
                val extractedLabel = if (report.extractedBinaries.isNotEmpty()) {
                    ", ${report.extractedBinaries.size} extracted to workspace"
                } else ""
                recordActivity(
                    "APK Attached",
                    "${report.displayName} (${report.packageName}, $sizeLabel, ${report.dexCount} DEX$extractedLabel)"
                )
                _toastEvents.tryEmit(
                    "Attached ${report.displayName} ($sizeLabel${if (report.extractedBinaries.isNotEmpty()) " · ${report.extractedBinaries.size} binaries extracted" else ""})"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "APK inspection failed", e)
                val msg = e.localizedMessage ?: "Could not inspect selected APK file."
                recordActivity("APK Inspection Failed", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                isInspectingApkFlow.value = false
            }
        }
    }

    fun loadInstalledApps(includeSystem: Boolean = showSystemAppsFlow.value) {
        showSystemAppsFlow.value = includeSystem
        viewModelScope.launch {
            isLoadingAppsFlow.value = true
            try {
                val apps = apkInspector.loadInstalledApps(includeSystemApps = includeSystem)
                installedAppsFlow.value = apps
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Loading installed apps failed", e)
                _toastEvents.tryEmit("Could not load installed apps.")
            } finally {
                isLoadingAppsFlow.value = false
            }
        }
    }

    fun attachInstalledApp(packageName: String) {
        if (isInspectingApkFlow.value) return
        val threadId = uiState.value.activeThread?.id
        viewModelScope.launch {
            isInspectingApkFlow.value = true
            try {
                val report = apkInspector.inspectInstalledApp(
                    packageName = packageName,
                    workspace = repository.fileWorkspace,
                    threadId = threadId
                )
                attachedApkFlow.value = report
                refreshWorkspaceFiles(FileScope.BOT)
                val sizeLabel = ApkInspectorService.formatByteSize(report.apkSizeBytes)
                val extractedLabel = if (report.extractedBinaries.isNotEmpty()) {
                    ", ${report.extractedBinaries.size} extracted to workspace"
                } else ""
                recordActivity(
                    "Installed App Attached",
                    "${report.displayName} (${report.packageName}, $sizeLabel, ${report.dexCount} DEX$extractedLabel)"
                )
                _toastEvents.tryEmit(
                    "Attached ${report.displayName} ($sizeLabel${if (report.extractedBinaries.isNotEmpty()) " · ${report.extractedBinaries.size} binaries extracted" else ""})"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Installed app inspection failed", e)
                val msg = e.localizedMessage ?: "Could not inspect $packageName."
                recordActivity("App Inspection Failed", msg, isError = true)
                _toastEvents.tryEmit(msg)
            } finally {
                isInspectingApkFlow.value = false
            }
        }
    }

    fun clearAttachedApk() {
        attachedApkFlow.value = null
    }

    fun sendMessage(rawText: String) {
        val thread = uiState.value.activeThread ?: return
        val attached = attachedImageFlow.value
        val attachedApk = attachedApkFlow.value
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() && attached == null && attachedApk == null) return

        // Route leading @mention directly to teammate bot and mirror reply inline
        val mentionMatch = if (attached == null) {
            com.example.domain.model.ChatCollaborationHelper.parseLeadingMention(
                rawText = trimmed,
                threads = uiState.value.threads,
                currentThreadId = thread.id
            )
        } else {
            null
        }
        if (mentionMatch != null) {
            val formattedApk = attachedApk?.let {
                "${it.toPromptContext(ApkInspectorService.formatByteSize(it.apkSizeBytes))}\n\n"
            }.orEmpty()
            attachedApkFlow.value = null
            val resolvedEngine = resolveBotEngine(
                thread = mentionMatch.targetBot,
                endpoints = uiState.value.endpoints,
                sectionWorkflows = uiState.value.sectionWorkflows,
                customSections = uiState.value.customSections,
                globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
                globalGeminiTier = uiState.value.preferredModelTier
            )
            aiStateFlow.value = AiStreamState.Streaming(
                threadId = thread.id,
                partialText = "",
                statusLabel = "Routing @${mentionMatch.targetBot.title}…"
            )
            activeStreamJob?.cancel()
            activeStreamJob = viewModelScope.launch {
                try {
                    repository.routeMentionInChat(
                        sourceThread = thread,
                        targetBot = mentionMatch.targetBot,
                        originalUserText = trimmed,
                        mentionBody = formattedApk + mentionMatch.messageBody,
                        modelTier = resolvedEngine.geminiTier,
                        activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                    )
                    aiStateFlow.value = AiStreamState.Idle
                    recordActivity(
                        "@Mention Completed",
                        "${mentionMatch.targetBot.title} replied in ${thread.title}"
                    )
                    _toastEvents.tryEmit("${mentionMatch.targetBot.title} replied via @mention")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "@mention routing failed", e)
                    val msg = e.localizedMessage ?: "Failed to route @mention"
                    aiStateFlow.value = AiStreamState.Error(thread.id, msg)
                    recordActivity("@Mention Error", msg, isError = true)
                    _toastEvents.tryEmit(msg)
                }
            }
            return
        }

        val questionText = when {
            trimmed.isNotEmpty() -> trimmed
            attachedApk != null -> "Analyze this APK's attack surface, permissions, frameworks, and key reverse-engineering entry points."
            else -> "Analyze this attached screenshot or binary view."
        }
        val promptToSend = if (attachedApk != null) {
            val formattedSize = ApkInspectorService.formatByteSize(attachedApk.apkSizeBytes)
            "${attachedApk.toPromptContext(formattedSize)}\n\n$questionText"
        } else {
            questionText
        }

        val resolvedEngine = resolveBotEngine(
            thread = thread,
            endpoints = uiState.value.endpoints,
            sectionWorkflows = uiState.value.sectionWorkflows,
            customSections = uiState.value.customSections,
            globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
            globalGeminiTier = uiState.value.preferredModelTier
        )
        val tier = resolvedEngine.geminiTier
        val activeOpenAi = resolvedEngine.openAiEndpoint
        val providerLabel = activeOpenAi?.name ?: "Gemini"

        attachedImageFlow.value = null
        attachedApkFlow.value = null
        aiStateFlow.value = AiStreamState.Loading

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            try {
                repository.sendUserMessageAndStreamReply(
                    thread = thread,
                    userText = promptToSend,
                    attachedBitmap = attached,
                    modelTier = tier,
                    activeOpenAiEndpoint = activeOpenAi,
                    onStreamingUpdate = { partial, statusLabel ->
                        aiStateFlow.value = AiStreamState.Streaming(
                            threadId = thread.id,
                            partialText = partial,
                            statusLabel = statusLabel
                        )
                    }
                )
                aiStateFlow.value = AiStreamState.Idle
                refreshWorkspaceFiles()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "$providerLabel chat timed out", e)
                val msg = "$providerLabel response timed out. Check endpoint settings and connectivity."
                aiStateFlow.value = AiStreamState.Error(thread.id, msg)
                recordActivity("Inference Timeout", msg, isError = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$providerLabel chat failed", e)
                val msg = e.localizedMessage ?: "$providerLabel request failed."
                aiStateFlow.value = AiStreamState.Error(thread.id, msg)
                recordActivity("$providerLabel Error", msg, isError = true)
            }
        }
    }

    fun forwardBotMessage(
        message: ChatMessage,
        targetThreadId: String,
        note: String,
        openAfter: Boolean
    ) {
        val sourceThread = uiState.value.activeThread ?: return
        val targetBot = uiState.value.threads.find { it.id == targetThreadId } ?: return
        val resolvedEngine = resolveBotEngine(
            thread = targetBot,
            endpoints = uiState.value.endpoints,
            sectionWorkflows = uiState.value.sectionWorkflows,
            customSections = uiState.value.customSections,
            globalActiveOpenAiId = uiState.value.activeOpenAiEndpointId,
            globalGeminiTier = uiState.value.preferredModelTier
        )
        aiStateFlow.value = AiStreamState.Streaming(
            threadId = sourceThread.id,
            partialText = "",
            statusLabel = "Forwarding to ${targetBot.title}…"
        )
        viewModelScope.launch {
            try {
                val (resolved, _) = repository.forwardMessageToBot(
                    sourceThread = sourceThread,
                    message = message,
                    targetThreadId = targetThreadId,
                    note = note,
                    modelTier = resolvedEngine.geminiTier,
                    activeOpenAiEndpoint = resolvedEngine.openAiEndpoint
                )
                aiStateFlow.value = AiStreamState.Idle
                if (openAfter) {
                    repository.setActiveThreadId(resolved.id)
                }
                recordActivity("Forwarded Reply", "${sourceThread.title} → ${resolved.title}")
                _toastEvents.tryEmit("Forwarded to ${resolved.title}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Forward to bot failed", e)
                val msg = e.localizedMessage ?: "Failed to forward message"
                aiStateFlow.value = AiStreamState.Error(sourceThread.id, msg)
                recordActivity("Forward Error", msg, isError = true)
                _toastEvents.tryEmit(msg)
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

    fun stopGenerating() {
        val currentState = aiStateFlow.value
        val activeThread = uiState.value.activeThread
        activeStreamJob?.cancel()
        activeStreamJob = null
        aiStateFlow.value = AiStreamState.Idle
        if (currentState is AiStreamState.Streaming &&
            activeThread != null &&
            currentState.threadId == activeThread.id &&
            currentState.partialText.isNotBlank()
        ) {
            val savedPartial = currentState.partialText
            viewModelScope.launch {
                repository.saveStoppedPartialReply(activeThread, savedPartial)
            }
        }
        _toastEvents.tryEmit("Generation stopped")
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

        val attachedApk = attachedApkFlow.value
        val apkContext = attachedApk?.let {
            it.toPromptContext(ApkInspectorService.formatByteSize(it.apkSizeBytes))
        }
        val baseContext = customSnippet?.trim()?.takeIf { it.isNotEmpty() }
            ?: uiState.value.messages
                .takeLast(6)
                .joinToString("\n") { "${it.senderName}: ${it.content}" }
                .ifBlank { "Workspace channel ${thread.title} (${thread.roleLabel}) ready for initial triage." }
        val contextText = if (apkContext != null) {
            "$apkContext\n\n$baseContext"
        } else {
            baseContext
        }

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
                    "Structured Triage Complete",
                    "${thread.title}: ${result.riskLevel} risk — recommended ${result.recommendedBot}"
                )
                _toastEvents.tryEmit("$providerLabel triage complete (${result.riskLevel})")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Structured triage timed out", e)
                val msg = "Structured triage timed out. Please retry."
                aiStateFlow.value = AiStreamState.Error(thread.id, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Structured triage failed", e)
                val msg = e.localizedMessage ?: "Structured triage failed."
                aiStateFlow.value = AiStreamState.Error(thread.id, msg)
            } finally {
                isTriageRunningFlow.value = false
            }
        }
    }

    fun dismissError() {
        aiStateFlow.value = AiStreamState.Idle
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
        avatarStyle: BotAvatarStyle = BotAvatarStyle.PLUSH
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
                    "You are $title, a specialized reverse engineering assistant in BinnyLab."
                },
                avatarStyle = avatarStyle
            )
            _toastEvents.tryEmit("Saved ${title.trim()}")
            recordActivity("Bot Updated", "Updated profile for ${title.trim()}")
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
        val tier = uiState.value.preferredModelTier
        val activeOpenAi = uiState.value.activeOpenAiEndpoint
        viewModelScope.launch {
            aiStateFlow.value = AiStreamState.Streaming(
                threadId = targetThreadId,
                partialText = "",
                statusLabel = "Running delegated team task…"
            )
            try {
                val (bot, _) = repository.delegateTaskToBot(
                    targetThreadId = targetThreadId,
                    task = trimmedTask,
                    modelTier = tier,
                    activeOpenAiEndpoint = activeOpenAi
                )
                aiStateFlow.value = AiStreamState.Idle
                if (openAfter) {
                    repository.setActiveThreadId(bot.id)
                }
                recordActivity("Team Task Completed", "${bot.title} finished delegated task")
                _toastEvents.tryEmit("${bot.title} completed the delegated task")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Team delegation failed", e)
                val msg = e.localizedMessage ?: "Team delegation failed"
                aiStateFlow.value = AiStreamState.Error(targetThreadId, msg)
                recordActivity("Delegation Failed", msg, isError = true)
                _toastEvents.tryEmit(msg)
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
            aiStateFlow.value = AiStreamState.Idle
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
        assignedEndpointId: String? = null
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
                    "You are $title, a specialized reverse engineering assistant in BinnyLab."
                },
                avatarStyle = avatarStyle,
                sectionName = sectionName,
                assignedEndpointId = assignedEndpointId
            )
            repository.setActiveThreadId(created.id)
            recordActivity("New Specialist Created", "Added ${created.title} (${created.roleLabel})")
            _toastEvents.tryEmit("Created ${created.title}")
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
        val aiState: AiStreamState,
        val triageRunning: Boolean,
        val bitmap: Bitmap?
    )

    // Live Computer, Terminal, Files, Browser & Memory actions
    fun runTerminalCommand(rawCommand: String) {
        val thread = uiState.value.activeThread ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        viewModelScope.launch {
            computerStateFlow.value = computerStateFlow.value.copy(isRunningCommand = true)
            val result = repository.runShellCommand(thread.id, cmd)
            val updatedHistory = (computerStateFlow.value.terminalHistory + result).takeLast(40)
            computerStateFlow.value = computerStateFlow.value.copy(
                terminalHistory = updatedHistory,
                isRunningCommand = false
            )
            refreshWorkspaceFiles()
        }
    }

    fun clearTerminalHistory() {
        computerStateFlow.value = computerStateFlow.value.copy(terminalHistory = emptyList())
    }

    fun runScriptInConsole(
        language: String,
        code: String,
        scriptPath: String? = null,
        saveFirst: Boolean = false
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
                    saveFirst = saveFirst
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

    fun openFileInHexEditor(
        relativePath: String,
        scope: FileScope = computerStateFlow.value.fileScope
    ) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            runCatching {
                repository.readWorkspaceFileBytes(thread.id, relativePath, scope)
            }.onSuccess { bytes ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    hexFile = HexEditorFileState(
                        filePath = relativePath,
                        scope = scope,
                        bytes = bytes
                    )
                )
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not open file in hex editor")
            }
        }
    }

    fun openBinaryUriInHexEditor(uri: Uri) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val maxBytes = com.example.data.computer.BotFileWorkspace.MAX_FILE_BYTES.toInt()
                    val displayName = resolveDocumentDisplayName(uri) ?: "imported.bin"
                    val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (total < maxBytes) {
                            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        out.toByteArray()
                    } ?: throw java.io.IOException("Unable to read selected file.")
                    val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "imported.bin" }
                    val saved = repository.writeWorkspaceFileBytes(
                        threadId = thread.id,
                        path = "hex/$safeName",
                        bytes = rawBytes,
                        scope = FileScope.BOT
                    )
                    saved.relativePath to rawBytes
                }
            }.onSuccess { (path, bytes) ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    hexFile = HexEditorFileState(
                        filePath = path,
                        scope = FileScope.BOT,
                        bytes = bytes
                    )
                )
                refreshWorkspaceFiles(FileScope.BOT)
                _toastEvents.tryEmit("Loaded ${bytes.size} bytes into Hex Editor")
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not import binary file")
            }
        }
    }

    fun createEmptyHexBuffer(fileName: String = "patch.bin") {
        val thread = uiState.value.activeThread ?: return
        val safeName = fileName.trim().replace(Regex("[^A-Za-z0-9._/-]"), "_").ifBlank { "patch.bin" }
        val initialBytes = ByteArray(64)
        viewModelScope.launch {
            runCatching {
                repository.writeWorkspaceFileBytes(thread.id, safeName, initialBytes, computerStateFlow.value.fileScope)
            }.onSuccess { entry ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    hexFile = HexEditorFileState(
                        filePath = entry.relativePath,
                        scope = entry.scope,
                        bytes = initialBytes
                    )
                )
                refreshWorkspaceFiles(entry.scope)
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not create binary buffer")
            }
        }
    }

    fun saveHexFile(path: String, bytes: ByteArray, scope: FileScope) {
        val thread = uiState.value.activeThread ?: return
        viewModelScope.launch {
            runCatching {
                repository.writeWorkspaceFileBytes(thread.id, path, bytes, scope)
            }.onSuccess { entry ->
                computerStateFlow.value = computerStateFlow.value.copy(
                    hexFile = HexEditorFileState(
                        filePath = entry.relativePath,
                        scope = scope,
                        bytes = bytes.copyOf()
                    )
                )
                refreshWorkspaceFiles(scope)
                _toastEvents.tryEmit("Saved ${bytes.size} bytes to ${entry.relativePath}")
            }.onFailure { err ->
                _toastEvents.tryEmit(err.localizedMessage ?: "Could not save binary file")
            }
        }
    }

    fun closeHexFile() {
        computerStateFlow.value = computerStateFlow.value.copy(hexFile = null)
    }

    private fun resolveDocumentDisplayName(uri: Uri): String? {
        return runCatching {
            val resolver = getApplication<Application>().contentResolver
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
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

    private data class ApkBundle(
        val attachedApk: ApkInspectionReport?,
        val isInspectingApk: Boolean,
        val installedApps: List<InstalledAppInfo>,
        val isLoadingApps: Boolean,
        val showSystemApps: Boolean
    )

    private data class AgentExtrasBundle(
        val memories: List<BotMemory>,
        val memoryCountsByThread: Map<String, Int>,
        val skillCountsByThread: Map<String, Int>,
        val toolLogs: List<ToolExecutionLog>,
        val computerState: ComputerUiState,
        val endpointForm: EndpointFormState,
        val activity: List<WorkspaceActivityEvent>
    )
}
