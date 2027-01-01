package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.ai.AgentToolExecutor
import com.example.data.ai.AgentToolProtocol
import com.example.data.ai.ApprovalCoordinator
import com.example.data.ai.GeminiWorkspaceService
import com.example.data.ai.OpenAiCompatibleService
import com.example.data.ai.OpenAiModelsResult
import com.example.data.computer.BotFileWorkspace
import com.example.data.computer.RealLinuxShellService
import com.example.data.computer.SafeWebBrowserService
import com.example.data.computer.SandboxedScriptRunner
import com.example.data.computer.SandboxedShellRunner
import com.example.data.computer.ScriptExecutionResult
import com.example.data.local.CustomAvatarStorage
import com.example.data.local.PreferencesRepository
import com.example.data.local.SecureCredentialStore
import com.example.data.local.WorkspaceDao
import com.example.data.local.WorkspacePreferences
import com.example.data.local.WorkspaceSeedData
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.network.EndpointProbeResult
import com.example.data.network.EndpointProbeService
import com.example.data.network.RemoteComputerBridgeService
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.ApprovalCardPayload
import com.example.domain.model.ApprovalCardStatus
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotMemory
import com.example.domain.model.BotReplyTransformMode
import com.example.domain.model.BotThread
import com.example.domain.model.BrowseResult
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.ChatMessage
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.ExportedReport
import com.example.domain.model.FileScope
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.MarkdownParser
import com.example.domain.model.MessageSenderType
import com.example.domain.model.MessageThinkingHelper
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.RemoteComputerConfig
import com.example.domain.model.ReportFormat
import com.example.domain.model.SearchFileHit
import com.example.domain.model.SearchMessageHit
import com.example.domain.model.SearchToolLogHit
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.ShellCommandResult
import com.example.domain.model.StructuredTriageResult
import com.example.domain.model.ThreadReportExporter
import com.example.domain.model.ToolApprovalPolicy
import com.example.domain.model.ToolCallRequest
import com.example.domain.model.ToolExecutionLog
import com.example.domain.model.UnifiedSearchResults
import com.example.domain.model.WorkspaceFileEntry
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class WorkspaceRepository(
    private val dao: WorkspaceDao,
    private val prefsRepo: PreferencesRepository,
    private val credentialStore: SecureCredentialStore,
    private val geminiService: GeminiWorkspaceService,
    private val openAiService: OpenAiCompatibleService,
    private val probeService: EndpointProbeService,
    val fileWorkspace: BotFileWorkspace,
    val shellRunner: SandboxedShellRunner = SandboxedShellRunner(fileWorkspace),
    val webBrowser: SafeWebBrowserService = SafeWebBrowserService(),
    val scriptRunner: SandboxedScriptRunner = SandboxedScriptRunner(fileWorkspace, shellRunner),
    val approvalCoordinator: ApprovalCoordinator = ApprovalCoordinator(),
    val remoteBridge: RemoteComputerBridgeService = RemoteComputerBridgeService(),
    val linuxShell: RealLinuxShellService = RealLinuxShellService(fileWorkspace, shellRunner)
) {
    init {
        shellRunner.scriptRunner = scriptRunner
    }

    val threads: Flow<List<BotThread>> = dao.observeThreads().map { list ->
        list.map { it.toDomain() }
    }

    val endpoints: Flow<List<EndpointConfig>> = dao.observeEndpoints().map { list ->
        list.map { entity ->
            entity.toDomain().copy(hasApiKey = credentialStore.hasApiKey(entity.id))
        }
    }.flowOn(Dispatchers.IO)

    val preferences: Flow<WorkspacePreferences> = prefsRepo.preferences

    fun observeMessages(threadId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(threadId).map { list -> list.map { it.toDomain() } }

    fun observeMemories(threadId: String): Flow<List<BotMemory>> =
        dao.observeMemories(threadId).map { list -> list.map { it.toDomain() } }

    fun observeAllMemories(): Flow<List<BotMemory>> =
        dao.observeAllMemories().map { list -> list.map { it.toDomain() } }

    fun observeToolLogs(threadId: String): Flow<List<ToolExecutionLog>> =
        dao.observeToolLogs(threadId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val hadLegacyGroup = dao.getThreadById("reverse-engineering") != null
        val hadLegacySmali = dao.getThreadById("smali") != null
        if (hadLegacyGroup || hadLegacySmali) {
            dao.deleteThreadById("reverse-engineering")
            dao.deleteThreadById("smali")
            val seedThreads = WorkspaceSeedData.initialThreads()
            val missingThreads = seedThreads.filter { dao.getThreadById(it.id) == null }
            if (missingThreads.isNotEmpty()) {
                dao.insertThreads(missingThreads)
            }
        }
        if (dao.getThreadCount() == 0) {
            dao.insertThreads(WorkspaceSeedData.initialThreads())
        }
        dao.deleteLegacySeedMessages()
        dao.resetStaleEmptyPreviews()
        if (dao.getEndpointById("local-frida-bridge") != null) {
            dao.deleteEndpointById("local-frida-bridge")
        }
        if (dao.getEndpointCount() == 0) {
            dao.insertEndpoints(WorkspaceSeedData.initialEndpoints())
        }
    }

    suspend fun setActiveThreadId(threadId: String) = prefsRepo.setActiveThreadId(threadId)

    suspend fun setFocusMode(enabled: Boolean) = prefsRepo.setFocusMode(enabled)

    suspend fun setPreferredModelTier(tier: GeminiModelTier) = prefsRepo.setPreferredModelTier(tier)

    suspend fun setActiveOpenAiEndpointId(endpointId: String?) =
        prefsRepo.setActiveOpenAiEndpointId(endpointId)

    suspend fun updateSystemInstruction(threadId: String, instruction: String) {
        dao.updateThreadInstruction(threadId, instruction.trim())
    }

    suspend fun updateBotProfile(
        threadId: String,
        title: String,
        roleLabel: String,
        avatarShape: BotAvatarShape,
        accentHex: Long,
        instruction: String,
        avatarStyle: com.example.domain.model.BotAvatarStyle = com.example.domain.model.BotAvatarStyle.PLUSH,
        agentKind: CodingAgentKind? = null,
        workspaceFolder: String? = null,
        approvalPolicy: ToolApprovalPolicy? = null,
        groupMemberIds: List<String>? = null
    ) {
        dao.updateThreadProfile(
            threadId = threadId,
            title = title.trim(),
            roleLabel = roleLabel.trim().ifBlank { "Specialist" },
            avatarShape = avatarShape.name,
            accentHex = accentHex,
            instruction = instruction.trim()
        )
        prefsRepo.setBotAvatarStyle(threadId, avatarStyle)
        if (agentKind != null) {
            prefsRepo.setBotAgentKind(threadId, agentKind)
        }
        if (workspaceFolder != null) {
            prefsRepo.setBotWorkspaceFolder(threadId, workspaceFolder)
            fileWorkspace.setCustomWorkspaceFolder(threadId, workspaceFolder)
        }
        if (approvalPolicy != null) {
            prefsRepo.setBotApprovalPolicy(threadId, approvalPolicy)
        }
        if (groupMemberIds != null) {
            prefsRepo.setGroupMemberIds(threadId, groupMemberIds)
        }
    }

    suspend fun setBotApprovalPolicy(threadId: String, policy: ToolApprovalPolicy) {
        prefsRepo.setBotApprovalPolicy(threadId, policy)
    }

    suspend fun setGroupMemberIds(groupThreadId: String, memberIds: List<String>) {
        prefsRepo.setGroupMemberIds(groupThreadId, memberIds)
    }

    suspend fun saveAgentProfile(
        profile: AgentProfileConfig,
        applyToMatchingBots: Boolean = false
    ): Int {
        prefsRepo.saveAgentProfile(profile)
        return if (applyToMatchingBots) {
            applyAgentProfileToMatchingBots(profile)
        } else {
            0
        }
    }

    suspend fun resetAgentProfile(kind: CodingAgentKind) {
        val current = prefsRepo.preferences.first().agentProfiles[kind]
        CustomAvatarStorage.deleteAvatarFile(current?.customAvatarPath)
        prefsRepo.resetAgentProfile(kind)
    }

    suspend fun setBotCustomAvatarPath(threadId: String, path: String?) {
        val existing = prefsRepo.preferences.first().botCustomAvatarPaths[threadId]
        if (existing != null && existing != path) {
            CustomAvatarStorage.deleteAvatarFile(existing)
        }
        prefsRepo.setBotCustomAvatarPath(threadId, path)
    }

    suspend fun applyAgentProfileToMatchingBots(profile: AgentProfileConfig): Int {
        val prefs = prefsRepo.preferences.first()
        val allThreads = dao.observeThreads().first().map { it.toDomain() }
        var updatedCount = 0
        for (thread in allThreads) {
            if (thread.isGroup) continue
            val runtime = prefs.botAgentKinds[thread.id] ?: thread.agentKind
            if (runtime == profile.kind) {
                dao.updateThreadProfile(
                    threadId = thread.id,
                    title = thread.title,
                    roleLabel = profile.roleLabel.ifBlank { thread.roleLabel },
                    avatarShape = profile.avatarShape.name,
                    accentHex = profile.accentHex,
                    instruction = if (profile.systemPrompt.isNotBlank()) profile.systemPrompt else thread.systemInstruction
                )
                prefsRepo.setBotAvatarStyle(thread.id, profile.avatarStyle)
                prefsRepo.setBotCustomAvatarPath(thread.id, profile.customAvatarPath)
                updatedCount++
            }
        }
        return updatedCount
    }

    suspend fun resolveToolApproval(
        approvalId: String,
        threadId: String,
        resolution: ApprovalResolution
    ) {
        val status = when (resolution) {
            ApprovalResolution.APPROVE_ONCE -> ApprovalCardStatus.APPROVED
            ApprovalResolution.APPROVE_ALWAYS_BOT -> ApprovalCardStatus.ALWAYS_APPROVED
            ApprovalResolution.DENY -> ApprovalCardStatus.DENIED
        }
        val messages = dao.getMessagesSnapshot(threadId)
        val matchingMsg = messages.lastOrNull {
            it.senderType == MessageSenderType.APPROVAL_CARD.name && it.actionLabel == approvalId
        }
        if (matchingMsg != null) {
            val existingPayload = ApprovalCardPayload.decode(matchingMsg.content)
            if (existingPayload != null) {
                val updated = existingPayload.copy(
                    status = status,
                    decidedAt = System.currentTimeMillis()
                )
                dao.updateMessageContentAndAction(
                    messageId = matchingMsg.id,
                    content = updated.encode(),
                    actionLabel = approvalId
                )
            }
        }
        if (resolution == ApprovalResolution.APPROVE_ALWAYS_BOT) {
            prefsRepo.setBotApprovalPolicy(threadId, ToolApprovalPolicy.AUTO_APPROVE)
        }
        approvalCoordinator.resolve(approvalId, resolution)
    }

    suspend fun saveRemoteComputerConfig(
        hostUrl: String,
        label: String,
        allowInsecureLan: Boolean,
        bearerToken: String?,
        clearToken: Boolean = false
    ) {
        prefsRepo.saveRemoteComputerConfig(hostUrl, label, allowInsecureLan)
        when {
            clearToken -> credentialStore.deleteApiKey(RemoteComputerConfig.REMOTE_TOKEN_CREDENTIAL_ID)
            !bearerToken.isNullOrBlank() -> credentialStore.saveApiKey(
                RemoteComputerConfig.REMOTE_TOKEN_CREDENTIAL_ID,
                bearerToken.trim()
            )
        }
    }

    fun getRemoteToken(): String? =
        credentialStore.getApiKey(RemoteComputerConfig.REMOTE_TOKEN_CREDENTIAL_ID)

    fun hasRemoteToken(): Boolean =
        credentialStore.hasApiKey(RemoteComputerConfig.REMOTE_TOKEN_CREDENTIAL_ID)

    suspend fun setBotNotificationsEnabled(threadId: String, enabled: Boolean) {
        prefsRepo.setBotNotificationsEnabled(threadId, enabled)
    }

    suspend fun moveBotToSection(threadId: String, sectionName: String?) {
        val cleaned = sectionName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleaned != null &&
            cleaned != com.example.domain.model.WorkspaceSections.UNASSIGNED &&
            cleaned !in com.example.domain.model.WorkspaceSections.BUILT_IN
        ) {
            prefsRepo.addCustomSection(cleaned)
        }
        prefsRepo.setBotSectionAssignment(threadId, cleaned)
    }

    suspend fun setBotEndpointAssignment(threadId: String, endpointId: String?) {
        prefsRepo.setBotEndpointAssignment(threadId, endpointId)
    }

    suspend fun upsertSectionWorkflow(workflow: SectionWorkflow) {
        val cleaned = workflow.sectionName.trim()
        if (cleaned.isEmpty()) return
        if (cleaned != com.example.domain.model.WorkspaceSections.UNASSIGNED &&
            cleaned !in com.example.domain.model.WorkspaceSections.BUILT_IN
        ) {
            prefsRepo.addCustomSection(cleaned)
        }
        prefsRepo.upsertSectionWorkflow(workflow)
    }

    suspend fun setSandboxEnvVar(key: String, value: String) =
        prefsRepo.setSandboxEnvVar(key, value)

    suspend fun removeSandboxEnvVar(key: String) =
        prefsRepo.removeSandboxEnvVar(key)

    suspend fun setSandboxEnvVars(vars: Map<String, String>) =
        prefsRepo.setSandboxEnvVars(vars)

    suspend fun renameCustomSection(oldName: String, newName: String) {
        prefsRepo.renameCustomSection(oldName, newName)
    }

    suspend fun setHapticsEnabled(enabled: Boolean) = prefsRepo.setHapticsEnabled(enabled)

    suspend fun setReducedMotion(enabled: Boolean) = prefsRepo.setReducedMotion(enabled)

    suspend fun setAutoScrollStreaming(enabled: Boolean) = prefsRepo.setAutoScrollStreaming(enabled)

    suspend fun addCustomSection(name: String) = prefsRepo.addCustomSection(name)

    suspend fun deleteCustomSection(name: String) {
        prefsRepo.deleteCustomSection(name)
        prefsRepo.deleteSectionWorkflow(name)
    }

    suspend fun toggleSectionExpanded(name: String) = prefsRepo.toggleSectionExpanded(name)

    suspend fun upsertCustomSlashTemplate(template: CustomSlashTemplate) =
        prefsRepo.upsertCustomSlashTemplate(template)

    suspend fun deleteCustomSlashTemplate(templateId: String) =
        prefsRepo.deleteCustomSlashTemplate(templateId)

    suspend fun exportThreadReport(
        thread: BotThread,
        engineLabel: String,
        format: ReportFormat
    ): ExportedReport = withContext(Dispatchers.IO) {
        val messages = dao.getMessagesSnapshot(thread.id).map { it.toDomain() }
        val memories = dao.getMemoriesSnapshot(thread.id).map { it.toDomain() }
        val now = System.currentTimeMillis()
        val relPath = ThreadReportExporter.buildFileName(thread.title, format, now)
        val content = when (format) {
            ReportFormat.MARKDOWN -> ThreadReportExporter.formatMarkdown(
                thread = thread,
                engineLabel = engineLabel,
                messages = messages,
                memories = memories,
                exportedAtMillis = now
            )
            ReportFormat.JSON -> ThreadReportExporter.formatJson(
                thread = thread,
                engineLabel = engineLabel,
                messages = messages,
                memories = memories,
                exportedAtMillis = now
            )
        }
        val entry = fileWorkspace.writeFile(
            threadId = thread.id,
            relativePath = relPath,
            content = content,
            scope = FileScope.SHARED,
            append = false
        )
        ExportedReport(
            relativeSharedPath = entry.relativePath,
            title = "${thread.title} Report (${format.label})",
            content = content,
            format = format
        )
    }

    suspend fun clearThreadMessages(threadId: String) {
        dao.clearThreadMessages(threadId)
        dao.updateThreadPreview(threadId, "No messages yet", formatCurrentTime())
    }

    suspend fun saveMemory(threadId: String, key: String, value: String, category: String = "fact") {
        if (key.isBlank() || value.isBlank()) return
        dao.upsertMemory(
            BotMemory(
                threadId = threadId,
                key = key.trim().take(80),
                value = value.trim().take(600),
                category = category.trim().ifBlank { "fact" }.take(32),
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteMemoryById(memoryId: Long) = dao.deleteMemoryById(memoryId)

    suspend fun clearToolLogs(threadId: String) = dao.clearToolLogs(threadId)

    suspend fun listWorkspaceFiles(threadId: String, scope: FileScope): List<WorkspaceFileEntry> =
        withContext(Dispatchers.IO) { fileWorkspace.listFiles(threadId, ".", scope, recursive = true) }

    suspend fun readWorkspaceFile(threadId: String, path: String, scope: FileScope): String =
        withContext(Dispatchers.IO) { fileWorkspace.readFileText(threadId, path, scope) }

    suspend fun writeWorkspaceFile(
        threadId: String,
        path: String,
        content: String,
        scope: FileScope
    ): WorkspaceFileEntry = withContext(Dispatchers.IO) {
        fileWorkspace.writeFile(threadId, path, content, scope, append = false)
    }

    suspend fun readWorkspaceFileBytes(
        threadId: String,
        path: String,
        scope: FileScope
    ): ByteArray = withContext(Dispatchers.IO) {
        fileWorkspace.readFileBytes(threadId, path, scope)
    }

    suspend fun writeWorkspaceFileBytes(
        threadId: String,
        path: String,
        bytes: ByteArray,
        scope: FileScope
    ): WorkspaceFileEntry = withContext(Dispatchers.IO) {
        fileWorkspace.writeFileBytes(threadId, path, bytes, scope)
    }

    suspend fun deleteWorkspaceFile(threadId: String, path: String, scope: FileScope): Boolean =
        withContext(Dispatchers.IO) { fileWorkspace.deletePath(threadId, path, scope) }

    suspend fun runShellCommand(
        threadId: String,
        command: String,
        envOverride: Map<String, String> = emptyMap()
    ): ShellCommandResult =
        withContext(Dispatchers.IO) {
            val storedEnv = prefsRepo.preferences.first().sandboxEnvVars
            val mergedEnv = if (envOverride.isEmpty()) storedEnv else storedEnv + envOverride
            val result = shellRunner.execute(threadId, command, mergedEnv)
            dao.insertToolLog(
                ToolExecutionLog(
                    threadId = threadId,
                    toolName = "run_command",
                    summary = "$ $command".take(90),
                    outputPreview = result.output.take(400),
                    isSuccess = result.isSuccess,
                    durationMs = result.durationMs
                ).toEntity()
            )
            result
        }

    suspend fun runLinuxShellCommand(threadId: String, command: String): ShellCommandResult =
        withContext(Dispatchers.IO) {
            val result = linuxShell.execute(threadId, command)
            dao.insertToolLog(
                ToolExecutionLog(
                    threadId = threadId,
                    toolName = "linux_sh",
                    summary = "$ $command".take(90),
                    outputPreview = result.output.take(1200),
                    isSuccess = result.isSuccess,
                    durationMs = result.durationMs
                ).toEntity()
            )
            result
        }

    fun stopLinuxCommand(): Boolean = linuxShell.cancelCurrent()

    fun currentLinuxWorkingDir(threadId: String): String = linuxShell.currentWorkingDirDisplay(threadId)

    fun isRealLinuxShellAvailable(): Boolean = linuxShell.isRealShellAvailable

    fun linuxShellBinaryPath(): String? = linuxShell.shellBinaryPath

    suspend fun runCommandAndPostToChat(
        threadId: String,
        command: String,
        useRealLinux: Boolean = true
    ): ShellCommandResult =
        withContext(Dispatchers.IO) {
            val result = if (useRealLinux) {
                runLinuxShellCommand(threadId, command)
            } else {
                runShellCommand(threadId, command)
            }
            val labelPrefix = if (result.isRealShell) "Linux sh" else "Shell"
            val cardContent = buildString {
                appendLine("${result.workingDir}$ $command")
                val body = result.output.trim()
                if (body.isNotEmpty()) {
                    append(body.take(1400))
                    if (body.length > 1400) append("\n… (truncated)")
                } else {
                    append("(no output · exit ${result.exitCode})")
                }
            }
            dao.insertMessage(
                ChatMessage(
                    threadId = threadId,
                    senderType = MessageSenderType.TOOL_CARD,
                    senderName = if (result.isSuccess) {
                        "$labelPrefix · ${result.durationMs}ms"
                    } else {
                        "$labelPrefix Exit ${result.exitCode} · ${result.durationMs}ms"
                    },
                    accentHex = if (result.isSuccess) 0xFF10B981 else 0xFFFF453A,
                    content = cardContent,
                    isMonospace = true,
                    createdAt = System.currentTimeMillis()
                ).toEntity()
            )
            result
        }

    suspend fun runScript(
        threadId: String,
        language: String,
        code: String,
        scriptPath: String? = null,
        saveFirst: Boolean = false,
        envOverride: Map<String, String> = emptyMap()
    ): ScriptExecutionResult = withContext(Dispatchers.IO) {
        val cleanedPath = scriptPath?.trim()?.takeIf { it.isNotEmpty() }
        if (saveFirst && cleanedPath != null) {
            fileWorkspace.writeFile(
                threadId = threadId,
                relativePath = cleanedPath,
                content = code,
                scope = FileScope.BOT,
                append = false
            )
        }
        val storedEnv = prefsRepo.preferences.first().sandboxEnvVars
        val mergedEnv = if (envOverride.isEmpty()) storedEnv else storedEnv + envOverride
        val result = scriptRunner.runScript(
            threadId = threadId,
            language = language,
            code = code,
            scriptPath = cleanedPath,
            customEnvVars = mergedEnv
        )
        dao.insertToolLog(
            ToolExecutionLog(
                threadId = threadId,
                toolName = "run_script",
                summary = "${result.language} ${cleanedPath ?: "(console)"}".take(90),
                outputPreview = result.output.take(400),
                isSuccess = result.isSuccess,
                durationMs = result.durationMs
            ).toEntity()
        )
        result
    }

    suspend fun browseUrl(threadId: String, url: String): BrowseResult =
        withContext(Dispatchers.IO) {
            val result = webBrowser.browse(url)
            dao.insertToolLog(
                ToolExecutionLog(
                    threadId = threadId,
                    toolName = "browse_url",
                    summary = "Browsed ${result.title.take(52)} (${result.statusCode})",
                    outputPreview = result.textContent.take(400),
                    isSuccess = result.statusCode in 200..399,
                    durationMs = result.elapsedMs
                ).toEntity()
            )
            result
        }

    suspend fun createSpecialistBot(
        title: String,
        roleLabel: String,
        avatarShape: BotAvatarShape,
        accentHex: Long,
        systemInstruction: String,
        initialMessage: String? = null,
        avatarStyle: com.example.domain.model.BotAvatarStyle = com.example.domain.model.BotAvatarStyle.PLUSH,
        sectionName: String? = null,
        assignedEndpointId: String? = null,
        agentKind: CodingAgentKind = CodingAgentKind.GEMINI_NATIVE,
        workspaceFolder: String? = null,
        approvalPolicy: ToolApprovalPolicy = ToolApprovalPolicy.ASK_SENSITIVE
    ): BotThread {
        val id = title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "bot" } + "-" + UUID.randomUUID().toString().take(4)

        val currentCount = dao.getThreadCount()
        val preview = initialMessage?.replace('\n', ' ')?.take(48) ?: "No messages yet"
        val cleanedSection = sectionName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanedEndpoint = assignedEndpointId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanedFolder = workspaceFolder?.trim()?.takeIf { it.isNotEmpty() } ?: id
        val bot = BotThread(
            id = id,
            title = title.trim(),
            roleLabel = roleLabel.trim().ifBlank { "${agentKind.shortBadge} Specialist" },
            avatarShape = avatarShape,
            accentHex = accentHex,
            isFeatured = false,
            isGroup = false,
            systemInstruction = systemInstruction.trim(),
            timestampLabel = formatCurrentTime(),
            lastPreview = preview,
            sortOrder = currentCount + 1,
            avatarStyle = avatarStyle,
            assignedSection = cleanedSection,
            assignedEndpointId = cleanedEndpoint,
            agentKind = agentKind,
            workspaceFolder = cleanedFolder,
            approvalPolicy = approvalPolicy
        )
        dao.upsertThread(bot.toEntity())
        prefsRepo.setBotAvatarStyle(bot.id, avatarStyle)
        prefsRepo.setBotAgentKind(bot.id, agentKind)
        prefsRepo.setBotWorkspaceFolder(bot.id, cleanedFolder)
        prefsRepo.setBotApprovalPolicy(bot.id, approvalPolicy)
        fileWorkspace.setCustomWorkspaceFolder(bot.id, cleanedFolder)
        if (cleanedSection != null) {
            moveBotToSection(bot.id, cleanedSection)
        }
        if (cleanedEndpoint != null) {
            prefsRepo.setBotEndpointAssignment(bot.id, cleanedEndpoint)
        }
        if (!initialMessage.isNullOrBlank()) {
            dao.insertMessage(
                ChatMessage(
                    threadId = bot.id,
                    senderType = MessageSenderType.STATUS_CARD,
                    senderName = "Spawn Handoff",
                    accentHex = accentHex,
                    content = initialMessage,
                    createdAt = System.currentTimeMillis()
                ).toEntity()
            )
        }
        return bot
    }

    suspend fun createGroupChat(
        title: String,
        roleLabel: String,
        memberIds: List<String>,
        accentHex: Long,
        systemInstruction: String,
        sectionName: String? = null,
        workspaceFolder: String? = null
    ): BotThread {
        val id = "group-" + title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "crew" } + "-" + UUID.randomUUID().toString().take(4)

        val cleanedMembers = memberIds.distinct()
        val currentCount = dao.getThreadCount()
        val cleanedSection = sectionName?.trim()?.takeIf { it.isNotEmpty() }
            ?: com.example.domain.model.WorkspaceSections.APP_BUILDING
        val cleanedFolder = workspaceFolder?.trim()?.takeIf { it.isNotEmpty() } ?: id
        val group = BotThread(
            id = id,
            title = title.trim(),
            roleLabel = roleLabel.trim().ifBlank { "Group Chat (${cleanedMembers.size} bots)" },
            avatarShape = BotAvatarShape.GROUP_CLUSTER,
            accentHex = accentHex,
            isFeatured = false,
            isGroup = true,
            systemInstruction = systemInstruction.trim(),
            timestampLabel = formatCurrentTime(),
            lastPreview = "Group ready (${cleanedMembers.size} members)",
            sortOrder = currentCount + 1,
            assignedSection = cleanedSection,
            workspaceFolder = cleanedFolder,
            groupMemberIds = cleanedMembers
        )
        dao.upsertThread(group.toEntity())
        prefsRepo.setGroupMemberIds(group.id, cleanedMembers)
        prefsRepo.setBotWorkspaceFolder(group.id, cleanedFolder)
        fileWorkspace.setCustomWorkspaceFolder(group.id, cleanedFolder)
        moveBotToSection(group.id, cleanedSection)
        return group
    }

    suspend fun sendUserMessageAndStreamReply(
        thread: BotThread,
        userText: String,
        attachedBitmap: Bitmap?,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?,
        onStreamingUpdate: (String, String?) -> Unit,
        onApprovalRequested: ((PendingToolApproval) -> Unit)? = null,
        onApprovalResolved: ((String) -> Unit)? = null
    ): String {
        val historySnapshot = dao.getMessagesSnapshot(thread.id).map { it.toDomain() }
            .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
            .toMutableList()
        val isCommand = looksLikeCodeOrCommand(userText)
        val userMsg = ChatMessage(
            threadId = thread.id,
            senderType = MessageSenderType.USER,
            senderName = "You",
            accentHex = 0xFF35353D,
            content = userText,
            isMonospace = isCommand,
            hasImageAttachment = attachedBitmap != null,
            createdAt = System.currentTimeMillis()
        )
        dao.insertMessage(userMsg.toEntity())
        dao.updateThreadPreview(thread.id, userText.take(48), formatCurrentTime())

        val executor = buildToolExecutor(
            parentThread = thread,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint
        )

        var currentPrompt = userText
        var currentBitmap: Bitmap? = attachedBitmap
        var finalReply = ""

        val currentPrefs = prefsRepo.preferences.first()
        val resolvedSectionName = resolveBotSection(
            thread.copy(assignedSection = currentPrefs.botSectionAssignments[thread.id]),
            currentPrefs.customSections
        )
        val activeWorkflow = currentPrefs.sectionWorkflows[resolvedSectionName]
        val agentKind = currentPrefs.botAgentKinds[thread.id] ?: thread.agentKind
        val workspaceSlug = currentPrefs.botWorkspaceFolders[thread.id] ?: thread.effectiveWorkspaceSlug
        var approvalPolicy = currentPrefs.botApprovalPolicies[thread.id] ?: thread.approvalPolicy
        fileWorkspace.syncCustomWorkspaceFolders(currentPrefs.botWorkspaceFolders)

        for (step in 0 until MAX_TOOL_STEPS) {
            val memories = dao.getMemoriesSnapshot(thread.id).map { it.toDomain() }
            val workspaceListing = withContext(Dispatchers.IO) {
                fileWorkspace.buildCompactListing(thread.id)
            }
            val existingBots = threads.first().map { b ->
                b.copy(
                    assignedSection = currentPrefs.botSectionAssignments[b.id],
                    assignedEndpointId = currentPrefs.botEndpointAssignments[b.id]
                )
            }
            val augmentedSystem = AgentToolProtocol.buildAugmentedSystemInstruction(
                baseInstruction = thread.systemInstruction,
                botTitle = thread.title,
                memories = memories,
                workspaceListing = workspaceListing,
                existingBots = existingBots,
                allowSpawningAndHelpers = true,
                customSections = currentPrefs.customSections,
                sectionWorkflow = activeWorkflow,
                agentKind = agentKind,
                workspaceFolder = workspaceSlug,
                approvalPolicy = approvalPolicy
            )

            var lastEmitNs = 0L
            var lastStatus: String? = null
            val minEmitIntervalNs = 24_000_000L // ~41fps max during rapid token streaming

            val rawReply = invokeModelStream(
                systemInstruction = augmentedSystem,
                history = historySnapshot,
                userPrompt = currentPrompt,
                attachedBitmap = currentBitmap,
                modelTier = modelTier,
                activeOpenAiEndpoint = activeOpenAiEndpoint,
                onPartialText = { partial ->
                    val nowNs = System.nanoTime()
                    if (lastEmitNs != 0L && nowNs - lastEmitNs < minEmitIntervalNs) {
                        return@invokeModelStream
                    }
                    val toolStripped = AgentToolProtocol.stripToolCallTags(partial)
                    val parsed = MessageThinkingHelper.extractThinkingFromRaw(toolStripped)
                    val nextStatus = when {
                        parsed.visibleContent.isNotEmpty() -> null
                        parsed.isInsideUnclosedThink -> "Reasoning…"
                        else -> "Preparing tool action…"
                    }
                    if (nextStatus != lastStatus || parsed.visibleContent.isNotEmpty() || lastEmitNs == 0L) {
                        lastEmitNs = nowNs
                        lastStatus = nextStatus
                        onStreamingUpdate(parsed.visibleContent, nextStatus)
                    }
                }
            )
            currentBitmap = null

            val toolCall = AgentToolProtocol.extractToolCall(rawReply)
            if (toolCall == null) {
                finalReply = AgentToolProtocol.stripToolCallTags(rawReply).ifBlank { rawReply }
                break
            }

            // Show live status while executing tool
            val startLabel = AgentToolProtocol.describeToolStart(toolCall)
            onStreamingUpdate("", startLabel)

            val toolResult = executor.execute(
                threadId = thread.id,
                request = toolCall,
                allowSpawningAndHelpers = true,
                requestApproval = { req ->
                    if (!approvalCoordinator.requiresApproval(approvalPolicy, req.tool)) {
                        return@execute true
                    }
                    val decision = awaitUserApprovalForTool(
                        thread = thread,
                        request = req,
                        onStreamingUpdate = onStreamingUpdate,
                        onApprovalRequested = onApprovalRequested,
                        onApprovalResolved = onApprovalResolved
                    )
                    if (decision == ApprovalResolution.APPROVE_ALWAYS_BOT) {
                        approvalPolicy = ToolApprovalPolicy.AUTO_APPROVE
                    }
                    decision != ApprovalResolution.DENY
                }
            )

            // Persist audit log & transparent card inside the bot's ongoing thread
            dao.insertToolLog(
                ToolExecutionLog(
                    threadId = thread.id,
                    toolName = toolResult.tool,
                    summary = toolResult.summary,
                    outputPreview = toolResult.output.take(400),
                    isSuccess = toolResult.isSuccess,
                    durationMs = toolResult.durationMs,
                    helperBotName = toolResult.helperBotName,
                    spawnedThreadId = toolResult.spawnedThreadId
                ).toEntity()
            )
            val cardContent = buildString {
                appendLine(toolResult.summary)
                val preview = toolResult.output.take(280).trim()
                if (preview.isNotEmpty()) {
                    append(preview)
                    if (toolResult.output.length > 280) append("…")
                }
            }.trim()
            dao.insertMessage(
                ChatMessage(
                    threadId = thread.id,
                    senderType = MessageSenderType.TOOL_CARD,
                    senderName = formatToolBadgeName(toolResult.tool, toolResult.helperBotName, toolResult.durationMs),
                    accentHex = if (toolResult.isSuccess) 0xFF10B981 else 0xFFFF453A,
                    content = cardContent,
                    isMonospace = toolResult.tool == "run_command" || toolResult.tool == "run_script",
                    actionLabel = if (!toolResult.spawnedThreadId.isNullOrBlank()) {
                        "OPEN_BOT:${toolResult.spawnedThreadId}"
                    } else null,
                    createdAt = System.currentTimeMillis()
                ).toEntity()
            )

            // Feed assistant call + real tool output back into in-turn scratch history
            historySnapshot.add(
                ChatMessage(
                    threadId = thread.id,
                    senderType = MessageSenderType.USER,
                    senderName = "You",
                    accentHex = 0xFF35353D,
                    content = currentPrompt
                )
            )
            historySnapshot.add(
                ChatMessage(
                    threadId = thread.id,
                    senderType = MessageSenderType.BOT,
                    senderName = thread.title,
                    accentHex = thread.accentHex,
                    content = rawReply
                )
            )
            currentPrompt = AgentToolProtocol.formatToolResultForModel(toolResult)

            if (step == MAX_TOOL_STEPS - 1) {
                finalReply = "Reached the maximum of $MAX_TOOL_STEPS tool steps for this turn. Latest output:\n\n${toolResult.output.take(1000)}"
            }
        }

        val parsedFinal = MessageThinkingHelper.extractThinkingFromRaw(finalReply)
        val storedContent = parsedFinal.visibleContent.ifBlank { finalReply }
        val encodedThinking = MessageThinkingHelper.encodeThinkingAction(parsedFinal.thinkingText)
        val botMsg = ChatMessage(
            threadId = thread.id,
            senderType = MessageSenderType.BOT,
            senderName = thread.title,
            accentHex = thread.accentHex,
            content = storedContent,
            isMonospace = false,
            actionLabel = encodedThinking,
            createdAt = System.currentTimeMillis()
        )
        dao.insertMessage(botMsg.toEntity())
        dao.updateThreadPreview(
            thread.id,
            storedContent.replace('\n', ' ').take(48),
            formatCurrentTime()
        )
        return storedContent
    }

    private suspend fun awaitUserApprovalForTool(
        thread: BotThread,
        request: ToolCallRequest,
        onStreamingUpdate: (String, String?) -> Unit,
        onApprovalRequested: ((PendingToolApproval) -> Unit)?,
        onApprovalResolved: ((String) -> Unit)?
    ): ApprovalResolution {
        val approvalId = "apr-${UUID.randomUUID().toString().take(8)}"
        val (targetSummary, commandPreview) = AgentToolExecutor.describeApprovalDetails(request)
        val payload = ApprovalCardPayload(
            approvalId = approvalId,
            botTitle = thread.title,
            toolName = request.tool,
            targetSummary = targetSummary,
            commandPreview = commandPreview,
            status = ApprovalCardStatus.PENDING
        )
        val msgId = dao.insertMessage(
            ChatMessage(
                threadId = thread.id,
                senderType = MessageSenderType.APPROVAL_CARD,
                senderName = "${thread.title} • Approval Needed",
                accentHex = thread.accentHex,
                content = payload.encode(),
                actionLabel = approvalId,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        val pending = PendingToolApproval(
            id = approvalId,
            threadId = thread.id,
            botTitle = thread.title,
            botAccentHex = thread.accentHex,
            toolName = request.tool,
            targetSummary = targetSummary,
            commandOrPreview = commandPreview
        )
        onStreamingUpdate("", "Waiting for approval: $targetSummary…")
        onApprovalRequested?.invoke(pending)

        return try {
            val resolution = approvalCoordinator.awaitApproval(pending)
            val resolvedStatus = when (resolution) {
                ApprovalResolution.APPROVE_ONCE -> ApprovalCardStatus.APPROVED
                ApprovalResolution.APPROVE_ALWAYS_BOT -> ApprovalCardStatus.ALWAYS_APPROVED
                ApprovalResolution.DENY -> ApprovalCardStatus.DENIED
            }
            dao.updateMessageContentAndAction(
                messageId = msgId,
                content = payload.copy(
                    status = resolvedStatus,
                    decidedAt = System.currentTimeMillis()
                ).encode(),
                actionLabel = approvalId
            )
            resolution
        } catch (e: Exception) {
            dao.updateMessageContentAndAction(
                messageId = msgId,
                content = payload.copy(
                    status = ApprovalCardStatus.DENIED,
                    decidedAt = System.currentTimeMillis()
                ).encode(),
                actionLabel = approvalId
            )
            throw e
        } finally {
            onApprovalResolved?.invoke(approvalId)
        }
    }

    suspend fun runGroupChatTurn(
        groupThread: BotThread,
        userText: String,
        attachedBitmap: Bitmap?,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?,
        allEndpoints: List<EndpointConfig>,
        onStreamingUpdate: (String, String?) -> Unit
    ): String {
        val trimmed = userText.trim()
        val now = System.currentTimeMillis()
        dao.insertMessage(
            ChatMessage(
                threadId = groupThread.id,
                senderType = MessageSenderType.USER,
                senderName = "You",
                accentHex = 0xFF35353D,
                content = trimmed,
                isMonospace = looksLikeCodeOrCommand(trimmed),
                hasImageAttachment = attachedBitmap != null,
                createdAt = now
            ).toEntity()
        )
        dao.updateThreadPreview(groupThread.id, trimmed.take(48), formatCurrentTime())

        val prefs = prefsRepo.preferences.first()
        fileWorkspace.syncCustomWorkspaceFolders(prefs.botWorkspaceFolders)
        val allBots = threads.first().filter { !it.isGroup && it.id != groupThread.id }
        val configuredMemberIds = prefs.groupMemberIdsByThread[groupThread.id] ?: groupThread.groupMemberIds
        val memberBots = configuredMemberIds.mapNotNull { id -> allBots.find { it.id == id } }
            .ifEmpty { allBots.take(3) }

        val responders = memberBots.take(3)
        if (responders.isEmpty()) {
            return sendUserMessageAndStreamReply(
                thread = groupThread,
                userText = trimmed,
                attachedBitmap = attachedBitmap,
                modelTier = modelTier,
                activeOpenAiEndpoint = activeOpenAiEndpoint,
                onStreamingUpdate = onStreamingUpdate
            )
        }

        val memberNames = responders.map { it.title }
        val historySlice = dao.getMessagesSnapshot(groupThread.id).map { it.toDomain() }
            .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
            .takeLast(12)

        onStreamingUpdate("", "Running ${responders.joinToString(" + ") { it.title }} concurrently…")

        val replies = coroutineScope {
            responders.mapIndexed { idx, bot ->
                async {
                    val botWithPrefs = bot.copy(
                        assignedSection = prefs.botSectionAssignments[bot.id],
                        assignedEndpointId = prefs.botEndpointAssignments[bot.id],
                        agentKind = prefs.botAgentKinds[bot.id] ?: bot.agentKind,
                        workspaceFolder = prefs.botWorkspaceFolders[bot.id].orEmpty()
                    )
                    val botEngine = resolveBotEngine(
                        thread = botWithPrefs,
                        endpoints = allEndpoints,
                        sectionWorkflows = prefs.sectionWorkflows,
                        customSections = prefs.customSections,
                        globalActiveOpenAiId = activeOpenAiEndpoint?.id ?: prefs.activeOpenAiEndpointId,
                        globalGeminiTier = modelTier
                    )
                    val botFiles = withContext(Dispatchers.IO) {
                        fileWorkspace.buildCompactListing(bot.id)
                    }
                    val botMemories = dao.getMemoriesSnapshot(bot.id).map { it.toDomain() }
                    val systemPrompt = AgentToolProtocol.buildAugmentedSystemInstruction(
                        baseInstruction = "${bot.systemInstruction}\n\nYou are participating in group chat '${groupThread.title}' (${groupThread.systemInstruction}). Speak strictly from your own specialty concisely.",
                        botTitle = bot.title,
                        memories = botMemories,
                        workspaceListing = botFiles,
                        existingBots = emptyList(),
                        allowSpawningAndHelpers = false,
                        customSections = prefs.customSections,
                        sectionWorkflow = prefs.sectionWorkflows[resolveBotSection(botWithPrefs, prefs.customSections)],
                        agentKind = botWithPrefs.agentKind,
                        workspaceFolder = botWithPrefs.effectiveWorkspaceSlug,
                        approvalPolicy = prefs.botApprovalPolicies[bot.id] ?: bot.approvalPolicy,
                        groupMemberNames = memberNames
                    )
                    val raw = invokeModelStream(
                        systemInstruction = systemPrompt,
                        history = historySlice,
                        userPrompt = trimmed,
                        attachedBitmap = if (idx == 0) attachedBitmap else null,
                        modelTier = botEngine.geminiTier,
                        activeOpenAiEndpoint = botEngine.openAiEndpoint,
                        onPartialText = { partial ->
                            if (idx == 0) {
                                val parsed = MessageThinkingHelper.extractThinkingFromRaw(partial)
                                onStreamingUpdate(
                                    parsed.visibleContent,
                                    "${bot.title} + ${responders.size - 1} peers collaborating…"
                                )
                            }
                        }
                    )
                    val parsed = MessageThinkingHelper.extractThinkingFromRaw(AgentToolProtocol.stripToolCallTags(raw))
                    Triple(botWithPrefs, parsed.visibleContent.ifBlank { raw }, parsed.thinkingText)
                }
            }.awaitAll()
        }

        replies.forEachIndexed { idx, (bot, replyText, thinkingText) ->
            dao.insertMessage(
                ChatMessage(
                    threadId = groupThread.id,
                    senderType = MessageSenderType.BOT,
                    senderName = "${bot.title} · ${bot.agentKind.shortBadge}",
                    accentHex = bot.accentHex,
                    content = replyText,
                    actionLabel = MessageThinkingHelper.encodeThinkingAction(thinkingText),
                    createdAt = System.currentTimeMillis() + idx
                ).toEntity()
            )
        }
        val summaryPreview = "${responders.first().title}: ${replies.first().second.replace('\n', ' ').take(40)}"
        dao.updateThreadPreview(groupThread.id, summaryPreview, formatCurrentTime())
        return replies.joinToString("\n\n") { "${it.first.title}: ${it.second}" }
    }

    suspend fun askBotToReviewOrHelp(
        sourceThread: BotThread,
        reviewerBot: BotThread,
        focusMessage: ChatMessage?,
        requestNote: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): String {
        val recentContext = if (focusMessage != null) {
            focusMessage.content
        } else {
            dao.getMessagesSnapshot(sourceThread.id).map { it.toDomain() }
                .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
                .takeLast(8)
                .joinToString("\n\n") { "${it.senderName}: ${it.content}" }
                .ifBlank { "Thread ${sourceThread.title} (${sourceThread.roleLabel}) has no prior messages yet." }
        }
        val sourceFiles = withContext(Dispatchers.IO) {
            fileWorkspace.buildCompactListing(sourceThread.id)
        }
        val handoffTask = buildString {
            appendLine("[Peer Review / Help Request from ${sourceThread.title}]")
            if (requestNote.isNotBlank()) {
                appendLine("Goal: ${requestNote.trim()}")
            } else {
                appendLine("Goal: Review this work for bugs, edge cases, architecture improvements, or concrete next steps.")
            }
            appendLine()
            appendLine("Source workspace summary (${sourceThread.effectiveWorkspaceSlug}):")
            appendLine(sourceFiles)
            appendLine()
            appendLine("Context to review/assist:")
            appendLine("---")
            appendLine(recentContext.take(6_000))
            appendLine("---")
        }.trim()

        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.TOOL_CARD,
                senderName = "Review / Help → ${reviewerBot.title}",
                accentHex = reviewerBot.accentHex,
                content = requestNote.ifBlank { "Asked ${reviewerBot.title} to review ${sourceThread.title}'s work." },
                actionLabel = "OPEN_BOT:${reviewerBot.id}",
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )

        val (_, reply) = delegateToExistingBot(
            parentThreadTitle = sourceThread.title,
            parentThreadId = sourceThread.id,
            targetBotQuery = reviewerBot.id,
            task = handoffTask,
            sharedFile = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint
        )

        val reviewerLatest = dao.getMessagesSnapshot(reviewerBot.id)
            .lastOrNull { it.senderType == MessageSenderType.BOT.name }
        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.BOT,
                senderName = "${reviewerBot.title} (Review)",
                accentHex = reviewerBot.accentHex,
                content = reply,
                actionLabel = reviewerLatest?.actionLabel,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        dao.updateThreadPreview(
            sourceThread.id,
            "${reviewerBot.title} review: ${reply.replace('\n', ' ').take(34)}",
            formatCurrentTime()
        )
        return reply
    }

    suspend fun updateBotMessage(
        messageId: Long,
        threadId: String,
        newContent: String
    ) {
        val cleaned = newContent.trim()
        if (cleaned.isEmpty()) return
        val existing = dao.getMessageById(messageId) ?: return
        dao.updateMessageContentAndAction(
            messageId = messageId,
            content = cleaned,
            actionLabel = existing.actionLabel
        )
        val latest = dao.getMessagesSnapshot(threadId).lastOrNull()
        if (latest?.id == messageId) {
            dao.updateThreadPreview(
                threadId = threadId,
                preview = cleaned.replace('\n', ' ').take(48),
                timestampLabel = formatCurrentTime()
            )
        }
    }

    suspend fun transformBotMessage(
        thread: BotThread,
        message: ChatMessage,
        mode: BotReplyTransformMode,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?,
        onStreamingUpdate: (String) -> Unit
    ): String {
        val allMessages = dao.getMessagesSnapshot(thread.id).map { it.toDomain() }
        val precedingUserPrompt = if (mode == BotReplyTransformMode.REGENERATE) {
            val idx = allMessages.indexOfFirst { it.id == message.id }
            val priorSlice = if (idx > 0) allMessages.subList(0, idx) else allMessages
            priorSlice.lastOrNull { it.senderType == MessageSenderType.USER }?.content
                ?: message.content
        } else {
            ""
        }
        val regenerationHistory = if (mode == BotReplyTransformMode.REGENERATE) {
            val idx = allMessages.indexOfFirst { it.id == message.id }
            val prior = if (idx > 0) allMessages.subList(0, idx) else emptyList()
            val lastUserIdx = prior.indexOfLast { it.senderType == MessageSenderType.USER }
            val historySlice = if (lastUserIdx > 0) prior.subList(0, lastUserIdx) else emptyList()
            historySlice
                .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
                .takeLast(10)
        } else {
            emptyList()
        }

        val systemInstruction = when (mode) {
            BotReplyTransformMode.ENHANCE, BotReplyTransformMode.REFINE ->
                "You are enhancing an existing assistant reply for ${thread.title}. " +
                    "Elevate technical accuracy, actionable depth, Markdown structure, and code clarity while preserving all facts, commands, and symbols. " +
                    "Return only the enhanced reply text with no meta-commentary."
            BotReplyTransformMode.PLAN ->
                "Convert the provided assistant reply into a concise, actionable step-by-step execution plan for ${thread.title}. " +
                    "Use clean Markdown headings and numbered steps covering prerequisites, concrete verification checks, commands or tools, and expected outcomes."
            BotReplyTransformMode.REGENERATE -> thread.systemInstruction
            BotReplyTransformMode.REPHRASE ->
                "You are rephrasing an existing assistant reply for ${thread.title}. " +
                    "Rewrite it in clearer, smoother, more readable phrasing while keeping every technical detail, code snippet, and conclusion intact. " +
                    "Return only the rephrased reply text with no meta-commentary."
            BotReplyTransformMode.EXPLAIN_REASONING ->
                "Provide a concise, factual step-by-step reasoning summary explaining how an assistant arrives at the given reply. " +
                    "Use short bullet points covering key assumptions, technical checks, and conclusions. Keep it under 180 words."
        }
        val userPrompt = when (mode) {
            BotReplyTransformMode.ENHANCE, BotReplyTransformMode.REFINE ->
                "Enhance and sharpen this reply with clearer structure and stronger technical depth:\n\n${message.content}"
            BotReplyTransformMode.PLAN ->
                "Turn this reply into a concrete step-by-step task plan:\n\n${message.content}"
            BotReplyTransformMode.REGENERATE -> precedingUserPrompt
            BotReplyTransformMode.REPHRASE ->
                "Rephrase this reply clearly while keeping all technical details:\n\n${message.content}"
            BotReplyTransformMode.EXPLAIN_REASONING ->
                "Explain the concise technical reasoning behind this reply:\n\n${message.content}"
        }

        val rawResult = invokeModelStream(
            systemInstruction = systemInstruction,
            history = regenerationHistory,
            userPrompt = userPrompt,
            attachedBitmap = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint,
            onPartialText = { partial ->
                val parsed = MessageThinkingHelper.extractThinkingFromRaw(partial)
                if (parsed.visibleContent.isNotEmpty()) {
                    onStreamingUpdate(parsed.visibleContent)
                }
            }
        )

        val parsed = MessageThinkingHelper.extractThinkingFromRaw(rawResult)
        val output = parsed.visibleContent.ifBlank { rawResult.trim() }
        if (output.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }

        val existing = dao.getMessageById(message.id)
        if (mode == BotReplyTransformMode.EXPLAIN_REASONING) {
            dao.updateMessageContentAndAction(
                messageId = message.id,
                content = existing?.content ?: message.content,
                actionLabel = MessageThinkingHelper.encodeThinkingAction(output)
            )
        } else {
            val newActionLabel = parsed.thinkingText?.let(MessageThinkingHelper::encodeThinkingAction)
                ?: existing?.actionLabel
                ?: message.actionLabel
            dao.updateMessageContentAndAction(
                messageId = message.id,
                content = output,
                actionLabel = newActionLabel
            )
            val latest = dao.getMessagesSnapshot(thread.id).lastOrNull()
            if (latest?.id == message.id) {
                dao.updateThreadPreview(
                    threadId = thread.id,
                    preview = output.replace('\n', ' ').take(48),
                    timestampLabel = formatCurrentTime()
                )
            }
        }
        return output
    }

    suspend fun saveStoppedPartialReply(
        thread: BotThread,
        partialText: String
    ) {
        val cleaned = partialText.trim()
        if (cleaned.isEmpty()) return
        val content = "$cleaned\n\n*(Generation stopped)*"
        dao.insertMessage(
            ChatMessage(
                threadId = thread.id,
                senderType = MessageSenderType.BOT,
                senderName = thread.title,
                accentHex = thread.accentHex,
                content = content,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        dao.updateThreadPreview(
            threadId = thread.id,
            preview = cleaned.replace('\n', ' ').take(48),
            timestampLabel = formatCurrentTime()
        )
    }

    suspend fun saveWorkflowAsSkill(
        threadId: String,
        skillName: String,
        workflowContent: String,
        summaryNote: String
    ): String {
        val cleanName = skillName.trim().ifBlank { MarkdownParser.suggestSkillName(workflowContent) }
        val slug = MarkdownParser.toSkillSlug(cleanName)
        val relativePath = "skills/$slug.md"
        val skillMarkdown = buildString {
            appendLine("# $cleanName")
            if (summaryNote.isNotBlank()) {
                appendLine()
                appendLine("> ${summaryNote.trim()}")
            }
            appendLine()
            appendLine(workflowContent.trim())
        }
        withContext(Dispatchers.IO) {
            fileWorkspace.writeFile(
                threadId = threadId,
                relativePath = relativePath,
                content = skillMarkdown,
                scope = FileScope.BOT,
                append = false
            )
        }
        val memorySummary = summaryNote.trim().ifBlank {
            workflowContent.replace('\n', ' ').take(180)
        }
        saveMemory(
            threadId = threadId,
            key = cleanName,
            value = "$memorySummary (/$relativePath)",
            category = "skill"
        )
        return relativePath
    }

    private fun buildToolExecutor(
        parentThread: BotThread,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): AgentToolExecutor = AgentToolExecutor(
        dao = dao,
        fileWorkspace = fileWorkspace,
        shellRunner = shellRunner,
        webBrowser = webBrowser,
        onSpawnBot = { name, role, instruction, initialMsg, shape, accent, section ->
            createSpecialistBot(
                title = name,
                roleLabel = role,
                avatarShape = shape,
                accentHex = accent,
                systemInstruction = instruction,
                initialMessage = initialMsg,
                sectionName = section
            )
        },
        onDelegateToBot = { botQuery, task, sharedFile ->
            delegateToExistingBot(
                parentThreadTitle = parentThread.title,
                parentThreadId = parentThread.id,
                targetBotQuery = botQuery,
                task = task,
                sharedFile = sharedFile,
                modelTier = modelTier,
                activeOpenAiEndpoint = activeOpenAiEndpoint
            )
        },
        onRunHelper = { helperName, helperInstruction, task ->
            runEphemeralHelper(
                helperName = helperName,
                helperInstruction = helperInstruction,
                task = task,
                modelTier = modelTier,
                activeOpenAiEndpoint = activeOpenAiEndpoint
            )
        },
        scriptRunner = scriptRunner
    )

    suspend fun delegateTaskToBot(
        targetThreadId: String,
        task: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): Pair<BotThread, String> = delegateToExistingBot(
        parentThreadTitle = "Crew Manager",
        parentThreadId = null,
        targetBotQuery = targetThreadId,
        task = task,
        sharedFile = null,
        modelTier = modelTier,
        activeOpenAiEndpoint = activeOpenAiEndpoint
    )

    suspend fun handoffBetweenBots(
        sourceBot: BotThread?,
        targetThreadId: String,
        handoffNote: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): Pair<BotThread, String> {
        val sourceLatest = sourceBot?.let { src ->
            dao.getMessagesSnapshot(src.id)
                .map { it.toDomain() }
                .lastOrNull { it.senderType == MessageSenderType.BOT }
                ?.content
        }.orEmpty()
        val combinedTask = buildString {
            appendLine(handoffNote.trim())
            if (sourceBot != null && sourceLatest.isNotBlank()) {
                appendLine()
                appendLine("Previous output from ${sourceBot.title} (${sourceBot.roleLabel}):")
                appendLine("---")
                appendLine(sourceLatest.take(4_500))
                appendLine("---")
            }
        }.trim()
        if (sourceBot != null) {
            dao.insertMessage(
                ChatMessage(
                    threadId = sourceBot.id,
                    senderType = MessageSenderType.TOOL_CARD,
                    senderName = "Handoff → $targetThreadId",
                    accentHex = sourceBot.accentHex,
                    content = handoffNote.trim(),
                    actionLabel = "OPEN_BOT:$targetThreadId",
                    createdAt = System.currentTimeMillis()
                ).toEntity()
            )
        }
        return delegateToExistingBot(
            parentThreadTitle = sourceBot?.title ?: "Workflow Pipeline",
            parentThreadId = sourceBot?.id,
            targetBotQuery = targetThreadId,
            task = combinedTask,
            sharedFile = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint
        )
    }

    suspend fun unifiedSearch(
        query: String,
        allThreads: List<BotThread>
    ): UnifiedSearchResults = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext UnifiedSearchResults()
        val lower = trimmed.lowercase(Locale.ROOT)
        val escapedLike = trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

        val threadsById = allThreads.associateBy { it.id }

        val botHits = allThreads.filter { bot ->
            bot.title.lowercase(Locale.ROOT).contains(lower) ||
                bot.roleLabel.lowercase(Locale.ROOT).contains(lower) ||
                bot.lastPreview.lowercase(Locale.ROOT).contains(lower)
        }

        val messageHits = dao.searchMessages(escapedLike, 40).mapNotNull { entity ->
            val msg = entity.toDomain()
            if (msg.senderType == MessageSenderType.APPROVAL_CARD) return@mapNotNull null
            val bot = threadsById[msg.threadId]
            SearchMessageHit(
                messageId = msg.id,
                threadId = msg.threadId,
                botTitle = bot?.title ?: msg.threadId,
                botAccentHex = bot?.accentHex ?: msg.accentHex,
                senderName = msg.senderName,
                snippet = extractMatchSnippet(msg.content, lower),
                createdAt = msg.createdAt
            )
        }

        val logHits = dao.searchToolLogs(escapedLike, 40).map { entity ->
            val log = entity.toDomain()
            val bot = threadsById[log.threadId]
            SearchToolLogHit(
                logId = log.id,
                threadId = log.threadId,
                botTitle = bot?.title ?: log.threadId,
                toolName = log.toolName,
                summary = log.summary,
                outputPreview = log.outputPreview,
                isSuccess = log.isSuccess,
                durationMs = log.durationMs,
                createdAt = log.createdAt
            )
        }

        val fileHits = mutableListOf<SearchFileHit>()
        val seenFiles = HashSet<String>()
        // Search shared files first
        val sharedEntries = runCatching {
            fileWorkspace.listFiles(
                threadId = allThreads.firstOrNull()?.id ?: "assistant",
                relativePath = ".",
                scope = FileScope.SHARED,
                recursive = true
            )
        }.getOrDefault(emptyList())
        sharedEntries.filter { !it.isDirectory }.forEach { entry ->
            val dedupKey = "SHARED:${entry.relativePath}"
            if (seenFiles.add(dedupKey)) {
                matchWorkspaceFileEntry(
                    threadId = allThreads.firstOrNull()?.id ?: "assistant",
                    botTitle = "Shared Team",
                    entry = entry,
                    lowerQuery = lower
                )?.let(fileHits::add)
            }
        }
        // Search each bot's private workspace files
        for (bot in allThreads) {
            if (fileHits.size >= 40) break
            val entries = runCatching {
                fileWorkspace.listFiles(bot.id, ".", FileScope.BOT, recursive = true)
            }.getOrDefault(emptyList())
            for (entry in entries) {
                if (entry.isDirectory) continue
                val dedupKey = "BOT:${bot.effectiveWorkspaceSlug}:${entry.relativePath}"
                if (!seenFiles.add(dedupKey)) continue
                matchWorkspaceFileEntry(
                    threadId = bot.id,
                    botTitle = bot.title,
                    entry = entry,
                    lowerQuery = lower
                )?.let(fileHits::add)
                if (fileHits.size >= 40) break
            }
        }

        UnifiedSearchResults(
            query = trimmed,
            botHits = botHits,
            messageHits = messageHits,
            fileHits = fileHits,
            logHits = logHits
        )
    }

    private fun matchWorkspaceFileEntry(
        threadId: String,
        botTitle: String,
        entry: WorkspaceFileEntry,
        lowerQuery: String
    ): SearchFileHit? {
        val pathMatches = entry.relativePath.lowercase(Locale.ROOT).contains(lowerQuery)
        if (pathMatches) {
            return SearchFileHit(
                threadId = threadId,
                botTitle = botTitle,
                scope = entry.scope,
                relativePath = entry.relativePath,
                sizeBytes = entry.sizeBytes,
                matchedInContent = false,
                snippet = "Path match · ${entry.sizeBytes} bytes"
            )
        }
        if (entry.sizeBytes in 1L..65_536L && isLikelyTextPath(entry.relativePath)) {
            val content = runCatching {
                fileWorkspace.readFileText(threadId, entry.relativePath, entry.scope)
            }.getOrNull() ?: return null
            if (content.lowercase(Locale.ROOT).contains(lowerQuery)) {
                return SearchFileHit(
                    threadId = threadId,
                    botTitle = botTitle,
                    scope = entry.scope,
                    relativePath = entry.relativePath,
                    sizeBytes = entry.sizeBytes,
                    matchedInContent = true,
                    snippet = extractMatchSnippet(content, lowerQuery)
                )
            }
        }
        return null
    }

    private fun isLikelyTextPath(path: String): Boolean {
        val lower = path.lowercase(Locale.ROOT)
        return lower.endsWith(".py") || lower.endsWith(".sh") || lower.endsWith(".kt") ||
            lower.endsWith(".java") || lower.endsWith(".ts") || lower.endsWith(".js") ||
            lower.endsWith(".json") || lower.endsWith(".md") || lower.endsWith(".txt") ||
            lower.endsWith(".xml") || lower.endsWith(".yaml") || lower.endsWith(".yml") ||
            lower.endsWith(".csv") || lower.endsWith(".log") || !lower.contains('.')
    }

    private fun extractMatchSnippet(text: String, lowerQuery: String): String {
        val collapsed = text.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        val idx = collapsed.lowercase(Locale.ROOT).indexOf(lowerQuery)
        if (idx < 0) return collapsed.take(140)
        val start = (idx - 42).coerceAtLeast(0)
        val end = (idx + lowerQuery.length + 78).coerceAtMost(collapsed.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < collapsed.length) "…" else ""
        return prefix + collapsed.substring(start, end) + suffix
    }

    private suspend fun delegateToExistingBot(
        parentThreadTitle: String,
        parentThreadId: String?,
        targetBotQuery: String,
        task: String,
        sharedFile: String?,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): Pair<BotThread, String> {
        val candidates = threads.first().filter { it.id != parentThreadId }
        val normalized = targetBotQuery.trim().lowercase(Locale.ROOT)
        val target = candidates.find { it.id.equals(targetBotQuery.trim(), ignoreCase = true) }
            ?: candidates.find { it.title.equals(targetBotQuery.trim(), ignoreCase = true) }
            ?: candidates.find {
                it.title.lowercase(Locale.ROOT).contains(normalized) ||
                    it.roleLabel.lowercase(Locale.ROOT).contains(normalized)
            }
            ?: throw IllegalArgumentException(
                "No matching specialist bot for '$targetBotQuery'. Available: ${candidates.joinToString { it.title }}"
            )

        val handoffPrompt = buildString {
            appendLine("[Team Handoff from $parentThreadTitle]")
            appendLine(task)
            if (!sharedFile.isNullOrBlank()) {
                appendLine()
                appendLine("Shared context file: /shared/${sharedFile.trimStart('/')}")
            }
        }.trim()

        dao.insertMessage(
            ChatMessage(
                threadId = target.id,
                senderType = MessageSenderType.STATUS_CARD,
                senderName = "Team Handoff · $parentThreadTitle",
                accentHex = target.accentHex,
                content = handoffPrompt,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )

        val targetHistory = dao.getMessagesSnapshot(target.id).map { it.toDomain() }
            .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
            .takeLast(10)
            .toMutableList()
        val currentPrefs = prefsRepo.preferences.first()
        val allEndpoints = endpoints.first()
        val targetWithAssignments = target.copy(
            assignedSection = currentPrefs.botSectionAssignments[target.id],
            assignedEndpointId = currentPrefs.botEndpointAssignments[target.id]
        )
        val targetSectionName = resolveBotSection(targetWithAssignments, currentPrefs.customSections)
        val targetWorkflow = currentPrefs.sectionWorkflows[targetSectionName]
        val resolvedTargetEngine = resolveBotEngine(
            thread = targetWithAssignments,
            endpoints = allEndpoints,
            sectionWorkflows = currentPrefs.sectionWorkflows,
            customSections = currentPrefs.customSections,
            globalActiveOpenAiId = activeOpenAiEndpoint?.id ?: currentPrefs.activeOpenAiEndpointId,
            globalGeminiTier = modelTier
        )

        val scopedExecutor = buildToolExecutor(
            parentThread = targetWithAssignments,
            modelTier = resolvedTargetEngine.geminiTier,
            activeOpenAiEndpoint = resolvedTargetEngine.openAiEndpoint
        )

        var stepPrompt = handoffPrompt
        var finalSpecialistReply = ""
        val maxDelegatedSteps = 3

        for (step in 0 until maxDelegatedSteps) {
            val targetMemories = dao.getMemoriesSnapshot(target.id).map { it.toDomain() }
            val targetFiles = withContext(Dispatchers.IO) {
                fileWorkspace.buildCompactListing(target.id)
            }
            val augmentedSystem = AgentToolProtocol.buildAugmentedSystemInstruction(
                baseInstruction = target.systemInstruction,
                botTitle = target.title,
                memories = targetMemories,
                workspaceListing = targetFiles,
                existingBots = emptyList(),
                allowSpawningAndHelpers = false,
                customSections = currentPrefs.customSections,
                sectionWorkflow = targetWorkflow
            )
            val raw = invokeModelStream(
                systemInstruction = augmentedSystem,
                history = targetHistory,
                userPrompt = stepPrompt,
                attachedBitmap = null,
                modelTier = resolvedTargetEngine.geminiTier,
                activeOpenAiEndpoint = resolvedTargetEngine.openAiEndpoint,
                onPartialText = {}
            )
            val toolCall = AgentToolProtocol.extractToolCall(raw)
            if (toolCall == null) {
                finalSpecialistReply = AgentToolProtocol.stripToolCallTags(raw).ifBlank { raw }
                break
            }
            val toolRes = scopedExecutor.execute(
                threadId = target.id,
                request = toolCall,
                allowSpawningAndHelpers = false
            )
            dao.insertToolLog(
                ToolExecutionLog(
                    threadId = target.id,
                    toolName = toolRes.tool,
                    summary = toolRes.summary,
                    outputPreview = toolRes.output.take(400),
                    isSuccess = toolRes.isSuccess,
                    durationMs = toolRes.durationMs
                ).toEntity()
            )
            targetHistory.add(
                ChatMessage(
                    threadId = target.id,
                    senderType = MessageSenderType.USER,
                    senderName = parentThreadTitle,
                    accentHex = target.accentHex,
                    content = stepPrompt
                )
            )
            targetHistory.add(
                ChatMessage(
                    threadId = target.id,
                    senderType = MessageSenderType.BOT,
                    senderName = target.title,
                    accentHex = target.accentHex,
                    content = raw
                )
            )
            stepPrompt = AgentToolProtocol.formatToolResultForModel(toolRes)
            if (step == maxDelegatedSteps - 1) {
                finalSpecialistReply = toolRes.output.take(2000)
            }
        }

        val rawReply = finalSpecialistReply.ifBlank { "(No output produced by ${target.title})" }
        val parsedReply = MessageThinkingHelper.extractThinkingFromRaw(rawReply)
        val replyText = parsedReply.visibleContent.ifBlank { rawReply }
        val thinkingAction = MessageThinkingHelper.encodeThinkingAction(parsedReply.thinkingText)
        dao.insertMessage(
            ChatMessage(
                threadId = target.id,
                senderType = MessageSenderType.BOT,
                senderName = target.title,
                accentHex = target.accentHex,
                content = replyText,
                actionLabel = thinkingAction,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        dao.updateThreadPreview(
            target.id,
            replyText.replace('\n', ' ').take(48),
            formatCurrentTime()
        )
        return target to replyText
    }

    suspend fun forwardMessageToBot(
        sourceThread: BotThread,
        message: ChatMessage,
        targetThreadId: String,
        note: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): Pair<BotThread, String> {
        val forwardPrompt = ChatCollaborationHelper.buildForwardPrompt(
            sourceBotName = message.senderName.ifBlank { sourceThread.title },
            originalContent = message.content,
            note = note
        )
        val (targetBot, reply) = delegateToExistingBot(
            parentThreadTitle = sourceThread.title,
            parentThreadId = sourceThread.id,
            targetBotQuery = targetThreadId,
            task = forwardPrompt,
            sharedFile = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint
        )
        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.TOOL_CARD,
                senderName = "Forwarded to ${targetBot.title}",
                accentHex = targetBot.accentHex,
                content = if (note.isNotBlank()) note.trim() else message.content.take(180),
                actionLabel = "OPEN_BOT:${targetBot.id}",
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        return targetBot to reply
    }

    suspend fun routeMentionInChat(
        sourceThread: BotThread,
        targetBot: BotThread,
        originalUserText: String,
        mentionBody: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): Pair<BotThread, String> {
        val now = System.currentTimeMillis()
        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.USER,
                senderName = "You",
                accentHex = sourceThread.accentHex,
                content = originalUserText.trim(),
                createdAt = now
            ).toEntity()
        )
        dao.updateThreadPreview(
            sourceThread.id,
            originalUserText.trim().replace('\n', ' ').take(48),
            formatCurrentTime()
        )
        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.TOOL_CARD,
                senderName = "Routed via @mention → ${targetBot.title}",
                accentHex = targetBot.accentHex,
                content = mentionBody.take(180),
                actionLabel = "OPEN_BOT:${targetBot.id}",
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        val (resolvedTarget, reply) = delegateToExistingBot(
            parentThreadTitle = sourceThread.title,
            parentThreadId = sourceThread.id,
            targetBotQuery = targetBot.id,
            task = mentionBody,
            sharedFile = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint
        )
        // Mirror teammate's reply inline into the source chat for seamless collaboration
        val targetLatestMsg = dao.getMessagesSnapshot(resolvedTarget.id)
            .lastOrNull { it.senderType == MessageSenderType.BOT.name }
        dao.insertMessage(
            ChatMessage(
                threadId = sourceThread.id,
                senderType = MessageSenderType.BOT,
                senderName = "${resolvedTarget.title} (via @mention)",
                accentHex = resolvedTarget.accentHex,
                content = reply,
                actionLabel = targetLatestMsg?.actionLabel,
                createdAt = System.currentTimeMillis()
            ).toEntity()
        )
        dao.updateThreadPreview(
            sourceThread.id,
            "${resolvedTarget.title}: ${reply.replace('\n', ' ').take(40)}",
            formatCurrentTime()
        )
        return resolvedTarget to reply
    }

    private suspend fun runEphemeralHelper(
        helperName: String,
        helperInstruction: String,
        task: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): String {
        val helperSystem = "$helperInstruction\n\nYou are a short-lived helper sub-agent running inside a parent bot's turn. " +
            "Return a concise, direct, factual response for the parent bot. Do not spawn bots or call tools."
        return invokeModelStream(
            systemInstruction = helperSystem,
            history = emptyList(),
            userPrompt = task,
            attachedBitmap = null,
            modelTier = modelTier,
            activeOpenAiEndpoint = activeOpenAiEndpoint,
            onPartialText = {}
        )
    }

    private suspend fun invokeModelStream(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?,
        onPartialText: (String) -> Unit
    ): String = if (activeOpenAiEndpoint != null && activeOpenAiEndpoint.type == EndpointType.OPENAI_COMPATIBLE) {
        val apiKey = credentialStore.getApiKey(activeOpenAiEndpoint.id)
        openAiService.streamChatReply(
            endpoint = activeOpenAiEndpoint,
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            historyMessages = history,
            userPrompt = userPrompt,
            attachedBitmap = attachedBitmap,
            onPartialText = onPartialText
        )
    } else {
        geminiService.streamChatReply(
            systemInstruction = systemInstruction,
            historyMessages = history,
            userPrompt = userPrompt,
            attachedBitmap = attachedBitmap,
            preferredTier = modelTier,
            onPartialText = onPartialText
        )
    }

    private fun formatToolBadgeName(tool: String, helperName: String?, durationMs: Long): String {
        val label = when (tool) {
            "run_command" -> "Shell"
            "run_script" -> "Script"
            "browse_url" -> "Browser"
            "read_file" -> "Read File"
            "write_file" -> "Write File"
            "delete_file" -> "Delete File"
            "list_files" -> "Files"
            "search_files" -> "Search Files"
            "save_memory" -> "Memory Saved"
            "delete_memory" -> "Memory Removed"
            "delegate_to_bot" -> "Delegated · ${helperName ?: "Bot"}"
            "spawn_bot" -> "Bot Spawned"
            "run_helper" -> "Helper · ${helperName ?: "sub-agent"}"
            else -> tool
        }
        return "$label · ${durationMs}ms"
    }

    suspend fun runStructuredTriage(
        thread: BotThread,
        snippetContext: String,
        modelTier: GeminiModelTier,
        activeOpenAiEndpoint: EndpointConfig?
    ): StructuredTriageResult {
        val endpoint = activeOpenAiEndpoint?.takeIf {
            it.type == EndpointType.OPENAI_COMPATIBLE
        }

        val result = if (endpoint != null) {
            val apiKey = credentialStore.getApiKey(endpoint.id)
            openAiService.generateStructuredTriage(
                endpoint = endpoint,
                apiKey = apiKey,
                threadTitle = thread.title,
                targetSnippet = snippetContext
            )
        } else {
            geminiService.generateStructuredTriage(
                threadTitle = thread.title,
                targetSnippet = snippetContext,
                preferredTier = modelTier
            )
        }

        val formattedCard = buildString {
            appendLine("Priority: ${result.riskLevel}  •  Suggested Lead: ${result.recommendedBot}")
            appendLine()
            appendLine(result.summary)
            if (result.indicators.isNotEmpty()) {
                appendLine()
                appendLine("Findings:")
                result.indicators.forEach { appendLine("• $it") }
            }
            if (result.nextSteps.isNotEmpty()) {
                appendLine()
                appendLine("Next Steps:")
                result.nextSteps.forEachIndexed { idx, step -> appendLine("${idx + 1}. $step") }
            }
        }.trim()

        val cardTitle = if (endpoint != null) {
            "Review (${endpoint.modelName})"
        } else {
            "Gemini Review"
        }

        val cardMessage = ChatMessage(
            threadId = thread.id,
            senderType = MessageSenderType.ANALYSIS_CARD,
            senderName = cardTitle,
            accentHex = 0xFF3B82F6,
            content = formattedCard,
            actionLabel = "Details",
            createdAt = System.currentTimeMillis()
        )
        dao.insertMessage(cardMessage.toEntity())
        dao.updateThreadPreview(thread.id, "Review: ${result.riskLevel}", formatCurrentTime())
        return result
    }

    suspend fun saveEndpoint(
        config: EndpointConfig,
        newApiKey: String? = null,
        clearApiKey: Boolean = false
    ): EndpointConfig {
        val hasStoredKey = when {
            clearApiKey -> {
                credentialStore.deleteApiKey(config.id)
                false
            }
            !newApiKey.isNullOrBlank() -> {
                credentialStore.saveApiKey(config.id, newApiKey)
            }
            else -> credentialStore.hasApiKey(config.id)
        }
        val persisted = config.copy(hasApiKey = hasStoredKey)
        dao.upsertEndpoint(persisted.toEntity())
        return persisted
    }

    suspend fun deleteEndpoint(endpointId: String, activeOpenAiEndpointId: String?) {
        credentialStore.deleteApiKey(endpointId)
        dao.deleteEndpointById(endpointId)
        prefsRepo.clearEndpointReferences(endpointId)
        if (activeOpenAiEndpointId == endpointId) {
            prefsRepo.setActiveOpenAiEndpointId(null)
        }
    }

    suspend fun fetchModelsForEndpoint(
        config: EndpointConfig,
        overrideApiKey: String? = null
    ): OpenAiModelsResult {
        val apiKey = overrideApiKey?.takeIf { it.isNotBlank() }
            ?: credentialStore.getApiKey(config.id)
        return openAiService.fetchAvailableModels(endpoint = config, apiKey = apiKey)
    }

    suspend fun probeAndRecordEndpoint(
        config: EndpointConfig,
        overrideApiKey: String? = null
    ): EndpointProbeResult {
        val result = if (config.type == EndpointType.OPENAI_COMPATIBLE) {
            val apiKey = overrideApiKey?.takeIf { it.isNotBlank() }
                ?: credentialStore.getApiKey(config.id)
            probeService.probeOpenAiEndpoint(
                baseUrl = config.baseUrl,
                timeoutMs = config.timeoutMs,
                headerKey = config.headerKey,
                apiKey = apiKey
            )
        } else {
            probeService.probeEndpoint(
                url = config.baseUrl,
                timeoutMs = config.timeoutMs,
                headerKey = config.headerKey
            )
        }
        val hasStoredKey = credentialStore.hasApiKey(config.id)
        val updated = config.copy(
            hasApiKey = hasStoredKey,
            lastProbeSuccess = result.isReachable,
            lastProbeStatus = result.statusText,
            lastLatencyMs = result.latencyMs,
            lastCheckedAt = System.currentTimeMillis()
        )
        dao.upsertEndpoint(updated.toEntity())
        return result
    }

    private fun looksLikeCodeOrCommand(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith("npm ") ||
            trimmed.startsWith("git ") ||
            trimmed.startsWith("python") ||
            trimmed.startsWith("gradle") ||
            trimmed.startsWith("./") ||
            trimmed.startsWith("fun ") ||
            trimmed.startsWith("class ") ||
            trimmed.startsWith("def ") ||
            trimmed.startsWith("const ") ||
            trimmed.contains("\n")
    }

    suspend fun importWorkspaceBackup(jsonString: String) = withContext(Dispatchers.IO) {
        val root = org.json.JSONObject(jsonString)
        val threadsArr = root.optJSONArray("threads")
        if (threadsArr != null) {
            val entities = mutableListOf<com.example.data.local.BotThreadEntity>()
            for (i in 0 until threadsArr.length()) {
                val obj = threadsArr.getJSONObject(i)
                val thread = BotThread(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "Imported Bot"),
                    roleLabel = obj.optString("roleLabel", "Developer"),
                    avatarShape = BotAvatarShape.CIRCLE,
                    accentHex = obj.optLong("accentHex", 0xFF3B82F6),
                    isFeatured = false,
                    isGroup = false,
                    systemInstruction = obj.optString("systemInstruction", obj.optString("systemPrompt", "")),
                    timestampLabel = "Imported",
                    lastPreview = "",
                    sortOrder = 0,
                    avatarStyle = com.example.domain.model.BotAvatarStyle.PLUSH,
                    assignedSection = obj.optString("assignedSection", obj.optString("sectionName", "General")),
                    assignedEndpointId = obj.optString("assignedEndpointId").takeIf { !it.isNullOrBlank() }
                )
                entities.add(thread.toEntity())
            }
            if (entities.isNotEmpty()) {
                dao.insertThreads(entities)
            }
        }
        val endpointsArr = root.optJSONArray("endpoints")
        if (endpointsArr != null) {
            for (i in 0 until endpointsArr.length()) {
                val obj = endpointsArr.getJSONObject(i)
                val endpoint = EndpointConfig(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = obj.optString("name", "Imported Endpoint"),
                    baseUrl = obj.optString("baseUrl", ""),
                    modelName = obj.optString("modelName", "gpt-4"),
                    type = EndpointType.valueOf(obj.optString("type", "OPENAI_COMPATIBLE")),
                    timeoutMs = obj.optLong("timeoutMs", 30000L).toInt(),
                    headerKey = obj.optString("headerKey", ""),
                    isEnabled = obj.optBoolean("isEnabled", true)
                )
                saveEndpoint(endpoint)
            }
        }
        val sectionsArr = root.optJSONArray("customSections")
        if (sectionsArr != null) {
            for (i in 0 until sectionsArr.length()) {
                addCustomSection(sectionsArr.getString(i))
            }
        }
    }

    private fun formatCurrentTime(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    companion object {
        const val MAX_TOOL_STEPS = 6
    }
}
