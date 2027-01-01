package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.viewmodel.WorkflowPipelineRunState

@Composable
fun SectionWorkflowPipelineCard(
    sectionName: String,
    workflow: SectionWorkflow?,
    threads: List<BotThread>,
    customSections: Set<String>,
    runningThreadIds: Set<String>,
    workflowRunState: WorkflowPipelineRunState?,
    onSelectThread: (String) -> Unit,
    onUpsertSectionWorkflow: (SectionWorkflow) -> Unit,
    onRunSectionWorkflow: (sectionName: String, goal: String, stageBotIds: List<String>) -> Unit,
    onStopSectionWorkflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var isExpanded by remember { mutableStateOf(true) }
    var showAddStageDialog by remember { mutableStateOf(false) }
    var showRunPipelineDialog by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }

    val threadsById = remember(threads) { threads.associateBy { it.id } }
    val sectionBots = remember(threads, sectionName, customSections) {
        threads.filter { !it.isGroup && resolveBotSection(it, customSections) == sectionName }
    }
    val explicitStages = remember(workflow, threadsById) {
        workflow?.pipelineBotIds.orEmpty().mapNotNull { threadsById[it] }
    }
    val activeStages = remember(explicitStages, sectionBots) {
        explicitStages.ifEmpty { sectionBots }
    }
    val activeStageIds = remember(activeStages) { activeStages.map { it.id } }
    val isCustomOrder = explicitStages.isNotEmpty()
    val currentRun = workflowRunState?.takeIf { it.sectionName == sectionName }
    val isPipelineRunningHere = currentRun?.isRunning == true

    val savePipelineStages: (List<String>) -> Unit = { nextIds ->
        val base = workflow ?: SectionWorkflow(sectionName = sectionName)
        onUpsertSectionWorkflow(base.copy(pipelineBotIds = nextIds))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPipelineRunningHere) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("section_pipeline_card_${sectionName.lowercase().replace(' ', '_')}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountTree,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$sectionName Pipeline",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCustomOrder) {
                            "${activeStages.size} stage${if (activeStages.size == 1) "" else "s"} · Sequential bot handoff"
                        } else {
                            "${activeStages.size} section bot${if (activeStages.size == 1) "" else "s"} (auto sequence)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isPipelineRunningHere) {
                    Button(
                        onClick = {
                            haptics.tap()
                            onStopSectionWorkflow()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("pipeline_stop_button")
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Button(
                        onClick = {
                            haptics.tap()
                            showRunPipelineDialog = true
                        },
                        enabled = activeStages.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("pipeline_run_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run", style = MaterialTheme.typography.labelMedium)
                    }
                }

                IconButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier.testTag("pipeline_expand_toggle")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse pipeline" else "Expand pipeline",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Execution Progress Bar
            if (currentRun != null) {
                val total = currentRun.stageBotIds.size.coerceAtLeast(1)
                val doneCount = currentRun.completedStageIds.size
                val fraction = if (currentRun.isRunning) {
                    (doneCount + 0.35f) / total.toFloat()
                } else {
                    doneCount.toFloat() / total.toFloat()
                }.coerceIn(0f, 1f)

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        when {
                            currentRun.errorMessage != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            currentRun.isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else -> workspaceColors.success.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    currentRun.errorMessage != null -> "Error: ${currentRun.errorMessage}"
                                    currentRun.isRunning -> "Running stage ${currentRun.currentStageIndex + 1}/$total…"
                                    else -> "Pipeline finished ($doneCount/$total stages)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = when {
                                    currentRun.errorMessage != null -> MaterialTheme.colorScheme.error
                                    currentRun.isRunning -> MaterialTheme.colorScheme.primary
                                    else -> workspaceColors.success
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(fraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Horizontal Visual Node Chain
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeStages.forEachIndexed { idx, bot ->
                            val isCompletedStage = currentRun?.completedStageIds?.contains(bot.id) == true
                            val isActiveStage = currentRun?.isRunning == true &&
                                currentRun.stageBotIds.getOrNull(currentRun.currentStageIndex) == bot.id
                            val isBotBusy = isActiveStage || (bot.id in runningThreadIds)

                            PipelineStageNode(
                                index = idx,
                                totalStages = activeStages.size,
                                bot = bot,
                                isBusy = isBotBusy,
                                isCompleted = isCompletedStage,
                                onOpenBot = { onSelectThread(bot.id) },
                                onMoveLeft = {
                                    if (idx > 0) {
                                        haptics.selectionTick()
                                        val mutable = activeStageIds.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx - 1, item)
                                        savePipelineStages(mutable)
                                    }
                                },
                                onMoveRight = {
                                    if (idx < activeStages.lastIndex) {
                                        haptics.selectionTick()
                                        val mutable = activeStageIds.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx + 1, item)
                                        savePipelineStages(mutable)
                                    }
                                },
                                onRemove = {
                                    haptics.tap()
                                    val mutable = activeStageIds.toMutableList()
                                    mutable.removeAt(idx)
                                    savePipelineStages(mutable)
                                }
                            )

                            if (idx < activeStages.lastIndex) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = "Handoff to next bot",
                                        tint = if (isCompletedStage) workspaceColors.success else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "handoff",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // + Add Stage Card
                        Surface(
                            onClick = { showAddStageDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pipeline_add_stage_button")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add stage",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Add Stage",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Handoff Prompt Template Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { showTemplateDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("pipeline_edit_template_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = workflow?.handoffPromptTemplate?.takeIf { it.isNotBlank() }
                                        ?: "Configure handoff prompt template (optional)…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddStageDialog) {
        val candidateBots = threads.filter { !it.isGroup }
        AlertDialog(
            onDismissRequest = { showAddStageDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Add Bot to $sectionName Pipeline") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    candidateBots.forEach { bot ->
                        Surface(
                            onClick = {
                                val nextIds = activeStageIds + bot.id
                                savePipelineStages(nextIds)
                                showAddStageDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BotAvatar(
                                    shape = bot.avatarShape,
                                    accentHex = bot.accentHex,
                                    size = 32.dp,
                                    style = bot.avatarStyle,
                                    animated = false
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bot.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${bot.roleLabel} · ${resolveBotSection(bot, customSections)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add ${bot.title}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddStageDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showRunPipelineDialog) {
        RunWorkflowPipelineDialog(
            sectionName = sectionName,
            stages = activeStages,
            onConfirmRun = { goal ->
                onRunSectionWorkflow(sectionName, goal, activeStageIds)
            },
            onDismiss = { showRunPipelineDialog = false }
        )
    }

    if (showTemplateDialog) {
        var templateDraft by remember(workflow?.handoffPromptTemplate) {
            mutableStateOf(workflow?.handoffPromptTemplate.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("$sectionName Handoff Template") },
            text = {
                WithSafeTextToolbar {
                    OutlinedTextField(
                        value = templateDraft,
                        onValueChange = { templateDraft = it },
                        label = { Text("Shared Handoff Instructions") },
                        placeholder = { Text("e.g. Summarize changes, list modified files, and highlight verification steps.") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pipeline_template_input")
                    )
                }
            },
            confirmButton = {
                val focus = LocalFocusManager.current
                val keyboard = LocalSoftwareKeyboardController.current
                val toolbar = LocalTextToolbar.current
                Button(
                    onClick = {
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            val base = workflow ?: SectionWorkflow(sectionName = sectionName)
                            onUpsertSectionWorkflow(
                                base.copy(
                                    pipelineBotIds = activeStageIds,
                                    handoffPromptTemplate = templateDraft.trim()
                                )
                            )
                            showTemplateDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                val focus = LocalFocusManager.current
                val keyboard = LocalSoftwareKeyboardController.current
                val toolbar = LocalTextToolbar.current
                TextButton(
                    onClick = { dismissWithTextCleanup(focus, keyboard, toolbar) { showTemplateDialog = false } }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PipelineStageNode(
    index: Int,
    totalStages: Int,
    bot: BotThread,
    isBusy: Boolean,
    isCompleted: Boolean,
    onOpenBot: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    Surface(
        onClick = onOpenBot,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isBusy) 1.5.dp else 1.dp,
            color = when {
                isBusy -> MaterialTheme.colorScheme.primary
                isCompleted -> workspaceColors.success
                else -> Color(bot.accentHex).copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier
            .widthIn(min = 148.dp, max = 180.dp)
            .testTag("pipeline_stage_${index}_${bot.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(bot.accentHex).copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(bot.accentHex),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                when {
                    isBusy -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    isCompleted -> Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Stage completed",
                        tint = workspaceColors.success,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BotAvatar(
                    shape = bot.avatarShape,
                    accentHex = bot.accentHex,
                    size = 28.dp,
                    style = bot.avatarStyle,
                    animated = isBusy,
                    isThinking = isBusy
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bot.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = bot.roleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Reorder & Remove controls with accessible 48dp targets via minimumInteractiveComponentSize
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(enabled = index > 0, onClick = onMoveLeft)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Move stage earlier",
                        tint = if (index > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(enabled = index < totalStages - 1, onClick = onMoveRight)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = "Move stage later",
                        tint = if (index < totalStages - 1) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onRemove)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Remove stage",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RunWorkflowPipelineDialog(
    sectionName: String,
    stages: List<BotThread>,
    onConfirmRun: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var goalDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Run $sectionName Pipeline") },
        text = {
            WithSafeTextToolbar {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Stages: ${stages.joinToString(" → ") { it.title }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = goalDraft,
                        onValueChange = { goalDraft = it },
                        label = { Text("Pipeline Goal / Brief") },
                        placeholder = { Text("e.g. Audit scripts/ directory, fix edge cases, and draft a summary report") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pipeline_run_goal_input")
                    )
                }
            }
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            Button(
                onClick = {
                    val cleaned = goalDraft.trim()
                    if (cleaned.isNotEmpty()) {
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            onConfirmRun(cleaned)
                            onDismiss()
                        }
                    }
                },
                enabled = goalDraft.isNotBlank(),
                modifier = Modifier.testTag("pipeline_run_confirm_button")
            ) {
                Text("Start Pipeline")
            }
        },
        dismissButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            TextButton(
                onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BotHandoffDialog(
    sourceBot: BotThread,
    availableBots: List<BotThread>,
    onConfirmHandoff: (targetBotId: String, handoffNote: String, openTargetAfter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val candidates = remember(availableBots, sourceBot.id) {
        availableBots.filter { it.id != sourceBot.id && !it.isGroup }
    }
    var selectedTargetId by remember(candidates) {
        mutableStateOf(candidates.firstOrNull()?.id.orEmpty())
    }
    var noteDraft by remember(sourceBot.id) {
        mutableStateOf("Continue from ${sourceBot.title}'s latest output and take the next step.")
    }
    var openTargetAfter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Handoff from ${sourceBot.title}",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Target Bot",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (candidates.isEmpty()) {
                        Text(
                            text = "No other specialist bots available for handoff.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        candidates.forEach { target ->
                            val isChosen = selectedTargetId == target.id
                            Surface(
                                onClick = { selectedTargetId = target.id },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = isChosen,
                                        onClick = { selectedTargetId = target.id }
                                    )
                                    BotAvatar(
                                        shape = target.avatarShape,
                                        accentHex = target.accentHex,
                                        size = 28.dp,
                                        style = target.avatarStyle,
                                        animated = false
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = target.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = target.roleLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("Handoff Instructions") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handoff_note_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openTargetAfter = !openTargetAfter },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = openTargetAfter,
                            onCheckedChange = { openTargetAfter = it }
                        )
                        Text(
                            text = "Switch to target bot chat after handoff",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            Button(
                onClick = {
                    val targetId = selectedTargetId
                    val note = noteDraft.trim()
                    if (targetId.isNotEmpty() && note.isNotEmpty()) {
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            onConfirmHandoff(targetId, note, openTargetAfter)
                            onDismiss()
                        }
                    }
                },
                enabled = selectedTargetId.isNotEmpty() && noteDraft.isNotBlank(),
                modifier = Modifier.testTag("handoff_confirm_button")
            ) {
                Text("Send Handoff")
            }
        },
        dismissButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            TextButton(
                onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }
            ) {
                Text("Cancel")
            }
        }
    )
}
