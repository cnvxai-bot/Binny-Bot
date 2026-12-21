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
import com.example.data.local.PreferencesRepository
import com.example.data.local.SecureCredentialStore
import com.example.data.local.WorkspaceDatabase
import com.example.data.network.EndpointProbeService
import com.example.data.repository.WorkspaceRepository
import com.example.domain.model.ApkInspectionReport
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.BrowseResult
import com.example.domain.model.ChatMessage
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.FileScope
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.ShellCommandResult
import com.example.domain.model.ToolExecutionLog
import com.example.domain.model.WorkspaceFileEntry
import com.example.domain.validation.EndpointValidationResult
import com.example.domain.validation.EndpointValidator
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

data class ComputerUiState(
    val terminalHistory: List<ShellCommandResult> = emptyList(),
    val isRunningCommand: Boolean = false,
    val fileScope: FileScope = FileScope.BOT,
    val workspaceFiles: List<WorkspaceFileEntry> = emptyList(),
    val openFilePath: String? = null,
    val openFileContent: String = "",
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
    private val isTriageRunningFlow = MutableStateFlow(false)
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

    private val agentExtrasFlow = combine(
        activeMemoriesFlow,
        activeToolLogsFlow,
        computerStateFlow,
        endpointFormFlow,
        activityFeedFlow
    ) { memories, toolLogs, computerState, endpointForm, activity ->
        AgentExtrasBundle(memories, toolLogs, computerState, endpointForm, activity)
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        coreDataFlow,
        interactiveUiFlow,
        apkUiFlow,
        agentExtrasFlow
    ) { core, interactive, apkUi, extras ->
        val q = interactive.query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            core.threads
        } else {
            core.threads.filter {
                it.title.lowercase().contains(q) ||
                    it.roleLabel.lowercase().contains(q) ||
                    it.lastPreview.lowercase().contains(q)
            }
        }
        val active = core.threads.find { it.id == core.prefs.activeThreadId }
            ?: core.threads.firstOrNull()

        val activeOpenAi = core.prefs.activeOpenAiEndpointId?.let { id ->
            core.endpoints.find { it.id == id && it.type == EndpointType.OPENAI_COMPATIBLE }
        }
        val engineLabel = if (activeOpenAi != null) {
            "${activeOpenAi.name} · ${activeOpenAi.modelName}"
        } else {
            core.prefs.preferredModelTier.displayName
        }

        WorkspaceUiState(
            isInitialized = core.seeded,
            threads = core.threads,
            filteredThreads = filtered,
            activeThread = active,
            messages = core.messages,
            endpoints = core.endpoints,
            isFocusMode = core.prefs.isFocusMode,
            isSearchVisible = interactive.searchVisible,
            searchQuery = interactive.query,
            preferredModelTier = core.prefs.preferredModelTier,
            activeOpenAiEndpointId = activeOpenAi?.id,
            activeOpenAiEndpoint = activeOpenAi,
            activeEngineLabel = engineLabel,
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
        viewModelScope.launch {
            isInspectingApkFlow.value = true
            try {
                val report = apkInspector.inspectApkUri(uri)
                attachedApkFlow.value = report
                val sizeLabel = ApkInspectorService.formatByteSize(report.apkSizeBytes)
                recordActivity(
                    "APK Attached",
                    "${report.displayName} (${report.packageName}, $sizeLabel, ${report.dexCount} DEX)"
                )
                _toastEvents.tryEmit("Attached ${report.displayName} ($sizeLabel)")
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
        viewModelScope.launch {
            isInspectingApkFlow.value = true
            try {
                val report = apkInspector.inspectInstalledApp(packageName)
                attachedApkFlow.value = report
                val sizeLabel = ApkInspectorService.formatByteSize(report.apkSizeBytes)
                recordActivity(
                    "Installed App Attached",
                    "${report.displayName} (${report.packageName}, $sizeLabel, ${report.dexCount} DEX)"
                )
                _toastEvents.tryEmit("Attached ${report.displayName} ($sizeLabel)")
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

        val tier = uiState.value.preferredModelTier
        val activeOpenAi = uiState.value.activeOpenAiEndpoint
        val providerLabel = activeOpenAi?.name ?: "Gemini"

        attachedImageFlow.value = null
        attachedApkFlow.value = null
        aiStateFlow.value = AiStreamState.Loading

        viewModelScope.launch {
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

        val activeOpenAi = uiState.value.activeOpenAiEndpoint
        val providerLabel = activeOpenAi?.name ?: "Gemini"
        isTriageRunningFlow.value = true
        viewModelScope.launch {
            try {
                val result = repository.runStructuredTriage(
                    thread = thread,
                    snippetContext = contextText,
                    modelTier = uiState.value.preferredModelTier,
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
        systemInstruction: String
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
                }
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

    private data class ApkBundle(
        val attachedApk: ApkInspectionReport?,
        val isInspectingApk: Boolean,
        val installedApps: List<InstalledAppInfo>,
        val isLoadingApps: Boolean,
        val showSystemApps: Boolean
    )

    private data class AgentExtrasBundle(
        val memories: List<BotMemory>,
        val toolLogs: List<ToolExecutionLog>,
        val computerState: ComputerUiState,
        val endpointForm: EndpointFormState,
        val activity: List<WorkspaceActivityEvent>
    )
}
