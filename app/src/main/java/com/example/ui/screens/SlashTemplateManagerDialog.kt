package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.BotMemory
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.CustomSlashTemplate
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.theme.MonoSmallStyle
import java.util.UUID

@Composable
fun SlashTemplateManagerDialog(
    customTemplates: List<CustomSlashTemplate>,
    botSkills: List<BotMemory>,
    onSaveTemplate: (CustomSlashTemplate) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDeleteSkill: (Long) -> Unit,
    onRunPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var commandInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var descInput by remember { mutableStateOf("") }
    var promptInput by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }

    fun resetForm() {
        editingId = null
        commandInput = ""
        titleInput = ""
        descInput = ""
        promptInput = ""
        showForm = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WithSafeTextToolbar {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .widthIn(max = 560.dp)
                    .heightIn(max = 680.dp)
                    .testTag("slash_template_manager_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Skills & Slash Templates",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Create, edit, and run reusable prompts or saved bot skills",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("slash_manager_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close"
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { Text("Templates (${customTemplates.size})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("slash_manager_tab_templates")
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = { Text("Bot Skills (${botSkills.size})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("slash_manager_tab_skills")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    if (selectedTab == 0) {
                        if (showForm) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = commandInput,
                                        onValueChange = { commandInput = it },
                                        label = { Text("Command") },
                                        placeholder = { Text("/hook") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.45f)
                                            .testTag("slash_form_command_input")
                                    )
                                    OutlinedTextField(
                                        value = titleInput,
                                        onValueChange = { titleInput = it },
                                        label = { Text("Title") },
                                        placeholder = { Text("SSL Bypass Audit") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.55f)
                                            .testTag("slash_form_title_input")
                                    )
                                }
                                OutlinedTextField(
                                    value = descInput,
                                    onValueChange = { descInput = it },
                                    label = { Text("Description") },
                                    placeholder = { Text("Short hint shown in slash menu") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("slash_form_desc_input")
                                )
                                OutlinedTextField(
                                    value = promptInput,
                                    onValueChange = { promptInput = it },
                                    label = { Text("Prompt Template") },
                                    placeholder = { Text("Prompt text inserted into composer when run") },
                                    minLines = 3,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("slash_form_prompt_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                ) {
                                    OutlinedButton(onClick = { resetForm() }) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        enabled = commandInput.isNotBlank() && promptInput.isNotBlank(),
                                        onClick = {
                                            val normalized = ChatCollaborationHelper.normalizeSlashCommand(commandInput)
                                            onSaveTemplate(
                                                CustomSlashTemplate(
                                                    id = editingId ?: "tpl-${UUID.randomUUID().toString().take(8)}",
                                                    command = normalized,
                                                    title = titleInput.trim().ifBlank { normalized.removePrefix("/") },
                                                    description = descInput.trim(),
                                                    promptTemplate = promptInput.trim()
                                                )
                                            )
                                            resetForm()
                                        },
                                        modifier = Modifier.testTag("slash_form_save_button")
                                    ) {
                                        Text(if (editingId == null) "Save Template" else "Update")
                                    }
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    editingId = null
                                    commandInput = "/"
                                    titleInput = ""
                                    descInput = ""
                                    promptInput = ""
                                    showForm = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("slash_new_template_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp).padding(end = 4.dp)
                                )
                                Text("New Slash Template")
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (customTemplates.isEmpty()) {
                                    item {
                                        Text(
                                            text = "No custom templates yet. Create one to trigger reusable prompts with /command.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 16.dp)
                                        )
                                    }
                                } else {
                                    items(customTemplates, key = { it.id }) { tpl ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = tpl.command,
                                                        style = MonoSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(Modifier.size(8.dp))
                                                    Text(
                                                        text = tpl.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                if (tpl.description.isNotBlank()) {
                                                    Text(
                                                        text = tpl.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = tpl.promptTemplate,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(
                                                        onClick = { onDeleteTemplate(tpl.id) },
                                                        modifier = Modifier.testTag("slash_delete_${tpl.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.DeleteOutline,
                                                            contentDescription = "Delete template",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            editingId = tpl.id
                                                            commandInput = tpl.command
                                                            titleInput = tpl.title
                                                            descInput = tpl.description
                                                            promptInput = tpl.promptTemplate
                                                            showForm = true
                                                        },
                                                        modifier = Modifier.testTag("slash_edit_${tpl.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Edit,
                                                            contentDescription = "Edit template",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    FilledTonalButton(
                                                        onClick = {
                                                            onRunPrompt(tpl.promptTemplate)
                                                            onDismiss()
                                                        },
                                                        modifier = Modifier.testTag("slash_run_${tpl.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.PlayArrow,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp).padding(end = 2.dp)
                                                        )
                                                        Text("Use")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (botSkills.isEmpty()) {
                                item {
                                    Text(
                                        text = "No skills saved for this bot yet. Use \"Save Workflow as Skill\" from any bot reply menu to turn it into a reusable /skill command.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 16.dp)
                                    )
                                }
                            } else {
                                items(botSkills, key = { it.id }) { skill ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = skill.key,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = skill.value,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { onDeleteSkill(skill.id) },
                                                    modifier = Modifier.testTag("skill_delete_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Delete skill",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        onRunPrompt("Apply saved skill \"${skill.key}\" (${skill.value}):\n\n")
                                                        onDismiss()
                                                    },
                                                    modifier = Modifier.testTag("skill_run_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PlayArrow,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp).padding(end = 2.dp)
                                                    )
                                                    Text("Run Skill")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
