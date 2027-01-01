package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EngineSource
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.viewmodel.WorkflowPipelineRunState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewOverviewScreen(
    threads: List<BotThread>,
    activeThreadId: String?,
    activeEngineLabel: String,
    runningThreadIds: Set<String> = emptySet(),
    customSections: Set<String> = emptySet(),
    endpoints: List<EndpointConfig> = emptyList(),
    sectionWorkflows: Map<String, SectionWorkflow> = emptyMap(),
    globalActiveOpenAiId: String? = null,
    globalGeminiTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    memoryCountsByThread: Map<String, Int> = emptyMap(),
    skillCountsByThread: Map<String, Int> = emptyMap(),
    workflowRunState: WorkflowPipelineRunState? = null,
    onSelectThread: (String) -> Unit,
    onMoveBotToSection: (String, String) -> Unit = { _, _ -> },
    onDelegateTask: (String, String) -> Unit = { _, _ -> },
    onAskBotToReviewOrHelp: (String, String) -> Unit = { _, _ -> },
    onUpsertSectionWorkflow: (SectionWorkflow) -> Unit = {},
    onRunSectionWorkflow: (String, String, List<String>) -> Unit = { _, _, _ -> },
    onStopSectionWorkflow: () -> Unit = {},
    onHandoffBotToBot: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onOpenCreateBot: () -> Unit,
    onBack: () -> Unit
) {
    var selectedSectionFilter by remember { mutableStateOf<String?>(null) }
    var moveTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var delegateTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var handoffSourceBot by remember { mutableStateOf<BotThread?>(null) }

    val availableSections = remember(customSections) {
        WorkspaceSections.BUILT_IN + customSections.sorted() + WorkspaceSections.UNASSIGNED
    }
    val visibleThreads = remember(threads, selectedSectionFilter, customSections) {
        if (selectedSectionFilter == null) {
            threads
        } else {
            threads.filter { resolveBotSection(it, customSections) == selectedSectionFilter }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("crew_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.crew_overview_title),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = activeEngineLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenCreateBot,
                        modifier = Modifier.testTag("crew_add_bot_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.cd_add_workspace)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.crew_overview_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )

            val customRoutedCount = remember(threads, endpoints, sectionWorkflows, customSections, globalActiveOpenAiId, globalGeminiTier) {
                threads.count { bot ->
                    resolveBotEngine(
                        thread = bot,
                        endpoints = endpoints,
                        sectionWorkflows = sectionWorkflows,
                        customSections = customSections,
                        globalActiveOpenAiId = globalActiveOpenAiId,
                        globalGeminiTier = globalGeminiTier
                    ).source != EngineSource.GLOBAL_DEFAULT
                }
            }
            val totalSkills = remember(skillCountsByThread) { skillCountsByThread.values.sum() }
            Row(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("crew_live_stats_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CrewStatPill(
                    label = "Bots",
                    value = threads.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                CrewStatPill(
                    label = "Running",
                    value = runningThreadIds.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                CrewStatPill(
                    label = "Routed",
                    value = customRoutedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                CrewStatPill(
                    label = "Skills",
                    value = totalSkills.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSectionFilter == null,
                    onClick = { selectedSectionFilter = null },
                    label = { Text("All (${threads.size})") },
                    modifier = Modifier.testTag("crew_filter_all")
                )
                availableSections.forEach { sectionName ->
                    val count = threads.count { resolveBotSection(it, customSections) == sectionName }
                    FilterChip(
                        selected = selectedSectionFilter == sectionName,
                        onClick = {
                            selectedSectionFilter = if (selectedSectionFilter == sectionName) null else sectionName
                        },
                        label = { Text("$sectionName ($count)") },
                        modifier = Modifier.testTag("crew_filter_${sectionName.lowercase().replace(' ', '_')}")
                    )
                }
            }

            val pipelineSection = selectedSectionFilter
                ?: workflowRunState?.sectionName
                ?: availableSections.firstOrNull { !sectionWorkflows[it]?.pipelineBotIds.isNullOrEmpty() }
                ?: WorkspaceSections.CODING

            SectionWorkflowPipelineCard(
                sectionName = pipelineSection,
                workflow = sectionWorkflows[pipelineSection],
                threads = threads,
                customSections = customSections,
                runningThreadIds = runningThreadIds,
                workflowRunState = workflowRunState,
                onSelectThread = onSelectThread,
                onUpsertSectionWorkflow = onUpsertSectionWorkflow,
                onRunSectionWorkflow = onRunSectionWorkflow,
                onStopSectionWorkflow = onStopSectionWorkflow,
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .padding(bottom = 12.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 260.dp),
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleThreads, key = { it.id }) { thread ->
                    val isSelected = thread.id == activeThreadId
                    val resolvedSection = resolveBotSection(thread, customSections)
                    Surface(
                        onClick = { onSelectThread(thread.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                Color(thread.accentHex).copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.testTag("crew_card_${thread.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isRunning = thread.id in runningThreadIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BotAvatar(
                                    shape = thread.avatarShape,
                                    accentHex = thread.accentHex,
                                    size = 48.dp,
                                    style = thread.avatarStyle,
                                    tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
                                    animated = true,
                                    isThinking = isSelected || isRunning,
                                    customAvatarPath = thread.customAvatarPath
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = thread.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isRunning) "Running · ${thread.roleLabel}" else thread.roleLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(thread.accentHex),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val resolvedEngine = remember(thread, endpoints, sectionWorkflows, customSections, globalActiveOpenAiId, globalGeminiTier) {
                                resolveBotEngine(
                                    thread = thread,
                                    endpoints = endpoints,
                                    sectionWorkflows = sectionWorkflows,
                                    customSections = customSections,
                                    globalActiveOpenAiId = globalActiveOpenAiId,
                                    globalGeminiTier = globalGeminiTier
                                )
                            }
                            val engineTint = when (resolvedEngine.source) {
                                EngineSource.BOT_OVERRIDE -> MaterialTheme.colorScheme.primary
                                EngineSource.SECTION_DEFAULT -> MaterialTheme.colorScheme.tertiary
                                EngineSource.GLOBAL_DEFAULT -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val memCount = memoryCountsByThread[thread.id] ?: 0
                            val skillCount = skillCountsByThread[thread.id] ?: 0

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = resolvedSection,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = engineTint.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, engineTint.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = resolvedEngine.displayLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = engineTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = if (thread.isGroup) {
                                    "Group (${thread.groupMemberIds.size} bots) · bots/${thread.effectiveWorkspaceSlug}"
                                } else {
                                    "${thread.agentKind.displayName} · bots/${thread.effectiveWorkspaceSlug}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (memCount > 0 || skillCount > 0) {
                                Text(
                                    text = buildString {
                                        if (skillCount > 0) append("$skillCount skill${if (skillCount == 1) "" else "s"}")
                                        if (skillCount > 0 && memCount > 0) append(" · ")
                                        if (memCount > 0) append("$memCount memor${if (memCount == 1) "y" else "ies"}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            Text(
                                text = thread.systemInstruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { moveTargetBot = thread },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("crew_move_button_${thread.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                    )
                                    Text("Move", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = { delegateTargetBot = thread },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("crew_delegate_button_${thread.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Hub,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                    )
                                    Text("Delegate", style = MaterialTheme.typography.labelMedium)
                                }
                                if (!thread.isGroup) {
                                    OutlinedButton(
                                        onClick = { handoffSourceBot = thread },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("crew_handoff_button_${thread.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.SwapHoriz,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                        )
                                        Text("Handoff", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (!thread.isGroup && thread.id != activeThreadId) {
                                    OutlinedButton(
                                        onClick = { onAskBotToReviewOrHelp(thread.id, "Review active thread and help solve blockers") },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("crew_review_button_${thread.id}")
                                    ) {
                                        Text("Review", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (isSelected) {
                                    Button(
                                        onClick = { onSelectThread(thread.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Active", style = MaterialTheme.typography.labelMedium)
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onSelectThread(thread.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                        )
                                        Text("Open", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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

    delegateTargetBot?.let { bot ->
        DelegateTaskDialog(
            targetBot = bot,
            onDelegate = { task ->
                onDelegateTask(bot.id, task)
            },
            onDismiss = { delegateTargetBot = null }
        )
    }

    handoffSourceBot?.let { sourceBot ->
        BotHandoffDialog(
            sourceBot = sourceBot,
            availableBots = threads,
            onConfirmHandoff = { targetId, note, openAfter ->
                onHandoffBotToBot(sourceBot.id, targetId, note, openAfter)
                if (openAfter) {
                    onBack()
                }
            },
            onDismiss = { handoffSourceBot = null }
        )
    }
}

@Composable
private fun CrewStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
