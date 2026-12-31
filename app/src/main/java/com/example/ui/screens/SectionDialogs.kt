package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup

@Composable
fun MoveBotSectionDialog(
    botTitle: String,
    currentSection: String,
    customSections: Set<String>,
    onSelectSection: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newSectionInput by remember { mutableStateOf("") }
    val allSections = remember(customSections) {
        WorkspaceSections.BUILT_IN + customSections.sorted() + WorkspaceSections.UNASSIGNED
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Move $botTitle to Section",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allSections.forEach { section ->
                        val isSelected = section == currentSection
                        Surface(
                            onClick = {
                                onSelectSection(section)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("section_picker_option_${section.lowercase().replace(' ', '_')}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = section,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected section",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Or create a new section",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSectionInput,
                            onValueChange = { newSectionInput = it },
                            placeholder = { Text("New section name") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("move_bot_new_section_input")
                        )
                        val focus = LocalFocusManager.current
                        val keyboard = LocalSoftwareKeyboardController.current
                        val toolbar = LocalTextToolbar.current
                        Button(
                            onClick = {
                                val cleaned = newSectionInput.trim()
                                if (cleaned.isNotEmpty()) {
                                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                                        onSelectSection(cleaned)
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = newSectionInput.isNotBlank(),
                            modifier = Modifier.testTag("move_bot_new_section_confirm")
                        ) {
                            Text("Create")
                        }
                    }
                }
            }
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            TextButton(
                onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun AssignBotsToSectionDialog(
    sectionName: String,
    threads: List<BotThread>,
    customSections: Set<String>,
    onMoveBotToSection: (threadId: String, sectionName: String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = "Assign Bots to \"$sectionName\"",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                threads.forEach { thread ->
                    val current = resolveBotSection(thread, customSections)
                    val isAssignedHere = current == sectionName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val nextSection = if (isAssignedHere) {
                                    WorkspaceSections.UNASSIGNED
                                } else {
                                    sectionName
                                }
                                onMoveBotToSection(thread.id, nextSection)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BotAvatar(
                            shape = thread.avatarShape,
                            accentHex = thread.accentHex,
                            size = 28.dp,
                            style = thread.avatarStyle,
                            tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
                            animated = false
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = thread.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Checkbox(
                            checked = isAssignedHere,
                            onCheckedChange = { checked ->
                                val nextSection = if (checked) {
                                    sectionName
                                } else {
                                    WorkspaceSections.UNASSIGNED
                                }
                                onMoveBotToSection(thread.id, nextSection)
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
fun DelegateTaskDialog(
    targetBot: BotThread,
    onDelegate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var taskText by remember { mutableStateOf("") }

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
                text = "Delegate Task to ${targetBot.title}",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetBot.roleLabel} will run this task with its own persistent memory and workspace files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = taskText,
                        onValueChange = { taskText = it },
                        placeholder = { Text("Describe the coding task, feature spec, or question…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delegate_task_input")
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
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onDelegate(taskText)
                        onDismiss()
                    }
                },
                enabled = taskText.isNotBlank(),
                modifier = Modifier.testTag("delegate_task_confirm_button")
            ) {
                Text("Dispatch")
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
