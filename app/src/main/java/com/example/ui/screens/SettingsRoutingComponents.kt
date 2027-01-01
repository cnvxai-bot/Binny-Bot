package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.GEMINI_OVERRIDE_PREFIX
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.MonoSmallStyle

@Composable
internal fun BotRoutingSectionCard(
    threads: List<BotThread>,
    endpoints: List<EndpointConfig>,
    customSections: Set<String>,
    sectionWorkflows: Map<String, SectionWorkflow>,
    globalActiveOpenAiId: String?,
    globalGeminiTier: GeminiModelTier,
    onAddCustomSection: (String) -> Unit,
    onEditSectionWorkflow: (SectionWorkflow) -> Unit,
    onDeleteCustomSection: (String) -> Unit,
    onAssignBotsToSection: (String) -> Unit,
    onMoveBotClick: (BotThread) -> Unit,
    onAssignBotEndpointClick: (BotThread) -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val openAiEndpoints = remember(endpoints) {
        endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    }
    val allSections = remember(customSections) {
        WorkspaceSections.BUILT_IN + customSections.sorted() + WorkspaceSections.UNASSIGNED
    }
    var newSectionName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Custom Sidebar Sections & Workflows
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sidebar Sections & Workflows",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Route groups of bots to workflows and optional default AI endpoints",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Inline Quick Create Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newSectionName,
                        onValueChange = { newSectionName = it },
                        placeholder = { Text("New section (e.g. Design Studio)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_new_section_input")
                    )
                    Button(
                        onClick = {
                            val trimmed = newSectionName.trim()
                            if (trimmed.isNotEmpty()) {
                                haptics.tap()
                                onAddCustomSection(trimmed)
                                newSectionName = ""
                            }
                        },
                        enabled = newSectionName.isNotBlank(),
                        modifier = Modifier.testTag("settings_add_section_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allSections.forEach { sectionName ->
                        val isCustom = sectionName in customSections
                        val isEditable = sectionName != WorkspaceSections.UNASSIGNED
                        val assignedBots = threads.filter {
                            resolveBotSection(it, customSections) == sectionName
                        }
                        val workflow = sectionWorkflows[sectionName]
                        val defaultRouteLabel = describeEndpointId(
                            endpointId = workflow?.defaultEndpointId,
                            openAiEndpoints = openAiEndpoints,
                            emptyLabel = "Global default"
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                                .testTag("routing_section_card_${sectionName.lowercase().replace(' ', '_')}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = sectionName,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                Text(
                                                    text = "${assignedBots.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (isCustom) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "Custom",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            val stageCount = workflow?.pipelineBotIds?.size ?: 0
                                            if (stageCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                                ) {
                                                    Text(
                                                        text = "$stageCount stages",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "Route: $defaultRouteLabel",
                                            style = MonoSmallStyle,
                                            color = if (workflow?.defaultEndpointId != null) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val wf = workflow
                                        if (wf != null && !wf.description.isNullOrBlank()) {
                                            Text(
                                                text = wf.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isEditable) {
                                            IconButton(
                                                onClick = {
                                                    haptics.selectionTick()
                                                    onEditSectionWorkflow(
                                                        workflow ?: SectionWorkflow(sectionName = sectionName)
                                                    )
                                                },
                                                modifier = Modifier.testTag(
                                                    "edit_workflow_${sectionName.lowercase().replace(' ', '_')}"
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Edit,
                                                    contentDescription = "Edit section workflow",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (isCustom) {
                                            IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    onDeleteCustomSection(sectionName)
                                                },
                                                modifier = Modifier.testTag(
                                                    "delete_section_${sectionName.lowercase().replace(' ', '_')}"
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete custom section",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isEditable) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                haptics.selectionTick()
                                                onAssignBotsToSection(sectionName)
                                            },
                                            modifier = Modifier.height(38.dp)
                                        ) {
                                            Text(
                                                text = "Assign Bots",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Per-Bot Endpoint & Section Routing Matrix
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bot Endpoint & Section Matrix",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Assign any bot to a section and override its AI endpoint profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                threads.forEachIndexed { index, bot ->
                    val section = resolveBotSection(bot, customSections)
                    val resolved = resolveBotEngine(
                        thread = bot,
                        endpoints = endpoints,
                        sectionWorkflows = sectionWorkflows,
                        customSections = customSections,
                        globalActiveOpenAiId = globalActiveOpenAiId,
                        globalGeminiTier = globalGeminiTier
                    )

                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("routing_bot_row_${bot.id}"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BotAvatar(
                                shape = bot.avatarShape,
                                accentHex = bot.accentHex,
                                size = 34.dp,
                                style = bot.avatarStyle,
                                tiltInPicker = bot.avatarStyle == BotAvatarStyle.FLAT,
                                animated = false,
                                interactive = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bot.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = resolved.displayLabel,
                                    style = MonoSmallStyle,
                                    color = if (resolved.isCustomOpenAi) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when (resolved.source) {
                                    EngineSource.BOT_OVERRIDE -> MaterialTheme.colorScheme.primaryContainer
                                    EngineSource.SECTION_DEFAULT -> MaterialTheme.colorScheme.secondaryContainer
                                    EngineSource.GLOBAL_DEFAULT -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Text(
                                    text = resolved.source.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (resolved.source) {
                                        EngineSource.BOT_OVERRIDE -> MaterialTheme.colorScheme.onPrimaryContainer
                                        EngineSource.SECTION_DEFAULT -> MaterialTheme.colorScheme.onSecondaryContainer
                                        EngineSource.GLOBAL_DEFAULT -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    haptics.selectionTick()
                                    onMoveBotClick(bot)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(section) },
                                modifier = Modifier.testTag("routing_bot_section_chip_${bot.id}")
                            )
                            FilterChip(
                                selected = bot.assignedEndpointId != null,
                                onClick = {
                                    haptics.selectionTick()
                                    onAssignBotEndpointClick(bot)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Memory,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (bot.assignedEndpointId != null) "Endpoint: Override"
                                        else "Endpoint: Inherit"
                                    )
                                },
                                modifier = Modifier.testTag("routing_bot_endpoint_chip_${bot.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditSectionWorkflowDialog(
    workflow: SectionWorkflow,
    isCustomSection: Boolean,
    endpoints: List<EndpointConfig>,
    onSave: (updatedWorkflow: SectionWorkflow, renamedTo: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var nameDraft by remember(workflow.sectionName) { mutableStateOf(workflow.sectionName) }
    var descriptionDraft by remember(workflow.sectionName) { mutableStateOf(workflow.description) }
    var directiveDraft by remember(workflow.sectionName) { mutableStateOf(workflow.workflowInstruction) }
    var selectedEndpointId by remember(workflow.sectionName) { mutableStateOf(workflow.defaultEndpointId) }
    val openAiEndpoints = remember(endpoints) {
        endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = "Workflow: ${workflow.sectionName}",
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
                    if (isCustomSection) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("Section Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workflow_name_input")
                        )
                    }
                    OutlinedTextField(
                        value = descriptionDraft,
                        onValueChange = { descriptionDraft = it },
                        label = { Text("Purpose / Summary") },
                        placeholder = { Text("e.g. Build Compose UI & write unit tests") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workflow_description_input")
                    )
                    OutlinedTextField(
                        value = directiveDraft,
                        onValueChange = { directiveDraft = it },
                        label = { Text("Workflow Directive (Injected to Bots)") },
                        placeholder = { Text("e.g. Keep functions small and document architecture decisions in /shared.") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workflow_directive_input")
                    )

                    Text(
                        text = "Default AI Endpoint Route",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    EndpointOptionTile(
                        title = "Inherit Global Default",
                        subtitle = "Follow the active global engine in Settings",
                        selected = selectedEndpointId == null,
                        onClick = { selectedEndpointId = null }
                    )
                    GeminiModelTier.entries.forEach { tier ->
                        val token = "$GEMINI_OVERRIDE_PREFIX${tier.name}"
                        EndpointOptionTile(
                            title = tier.displayName,
                            subtitle = "Built-in Gemini route",
                            selected = selectedEndpointId == token,
                            onClick = { selectedEndpointId = token }
                        )
                    }
                    openAiEndpoints.forEach { ep ->
                        EndpointOptionTile(
                            title = ep.name,
                            subtitle = "${ep.modelName} • ${ep.baseUrl}",
                            selected = selectedEndpointId == ep.id,
                            onClick = { selectedEndpointId = ep.id }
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
                    val cleanedName = nameDraft.trim().ifBlank { workflow.sectionName }
                    val renameTarget = if (isCustomSection && cleanedName != workflow.sectionName) cleanedName else null
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onSave(
                            SectionWorkflow(
                                sectionName = cleanedName,
                                description = descriptionDraft.trim(),
                                workflowInstruction = directiveDraft.trim(),
                                defaultEndpointId = selectedEndpointId,
                                pipelineBotIds = workflow.pipelineBotIds,
                                handoffPromptTemplate = workflow.handoffPromptTemplate
                            ),
                            renameTarget
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("workflow_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            TextButton(onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AssignBotEndpointDialog(
    botTitle: String,
    currentEndpointId: String?,
    inheritedLabel: String,
    endpoints: List<EndpointConfig>,
    onSelectEndpoint: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val openAiEndpoints = remember(endpoints) {
        endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Hub,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "AI Endpoint for $botTitle",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EndpointOptionTile(
                    title = "Inherit ($inheritedLabel)",
                    subtitle = "Uses section default route or global active engine",
                    selected = currentEndpointId == null,
                    onClick = {
                        haptics.tap()
                        onSelectEndpoint(null)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("assign_endpoint_inherit")
                )

                Text(
                    text = "Built-in Gemini",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                GeminiModelTier.entries.forEach { tier ->
                    val token = "$GEMINI_OVERRIDE_PREFIX${tier.name}"
                    EndpointOptionTile(
                        title = tier.displayName,
                        subtitle = tier.description,
                        selected = currentEndpointId == token,
                        onClick = {
                            haptics.tap()
                            onSelectEndpoint(token)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("assign_endpoint_${tier.name}")
                    )
                }

                Text(
                    text = "Saved OpenAI-Compatible Profiles",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (openAiEndpoints.isEmpty()) {
                    Text(
                        text = "No saved OpenAI-compatible profiles yet. Add one in Settings → Profiles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    openAiEndpoints.forEach { ep ->
                        EndpointOptionTile(
                            title = ep.name,
                            subtitle = "${ep.modelName} • ${ep.baseUrl}",
                            selected = currentEndpointId == ep.id,
                            onClick = {
                                haptics.tap()
                                onSelectEndpoint(ep.id)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("assign_endpoint_${ep.id}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun AssignProfileToBotsDialog(
    endpoint: EndpointConfig,
    threads: List<BotThread>,
    botEndpointAssignments: Map<String, String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedIds by remember(endpoint.id, botEndpointAssignments) {
        mutableStateOf(
            botEndpointAssignments.filterValues { it == endpoint.id }.keys.toSet()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = "Route Bots to ${endpoint.name}",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Selected bots will always use ${endpoint.modelName} at this endpoint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                threads.forEach { bot ->
                    val checked = bot.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedIds = if (checked) selectedIds - bot.id else selectedIds + bot.id
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BotAvatar(
                            shape = bot.avatarShape,
                            accentHex = bot.accentHex,
                            size = 28.dp,
                            style = bot.avatarStyle,
                            tiltInPicker = bot.avatarStyle == BotAvatarStyle.FLAT,
                            animated = false
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bot.title,
                                style = MaterialTheme.typography.bodyMedium,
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
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isOn ->
                                selectedIds = if (isOn) selectedIds + bot.id else selectedIds - bot.id
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedIds)
                    onDismiss()
                },
                modifier = Modifier.testTag("assign_profile_bots_confirm")
            ) {
                Text("Save Routes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun EndpointOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(200),
        label = "option_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        animationSpec = tween(200),
        label = "option_tile_border"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 480f)) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun describeEndpointId(
    endpointId: String?,
    openAiEndpoints: List<EndpointConfig>,
    emptyLabel: String
): String {
    if (endpointId.isNullOrBlank()) return emptyLabel
    if (endpointId.startsWith(GEMINI_OVERRIDE_PREFIX)) {
        val tierName = endpointId.removePrefix(GEMINI_OVERRIDE_PREFIX)
        return runCatching { GeminiModelTier.valueOf(tierName).displayName }.getOrDefault("Gemini")
    }
    val ep = openAiEndpoints.find { it.id == endpointId }
    return if (ep != null) "${ep.name} (${ep.modelName})" else emptyLabel
}
