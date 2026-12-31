package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.WorkspaceActivityEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    events: List<WorkspaceActivityEvent>,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Workspace Activity",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(events, key = { it.id }) { event ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (event.isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (event.isError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = event.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachContextSheet(
    onPickImage: () -> Unit,
    onInsertSnippet: (String) -> Unit,
    onRunTriage: () -> Unit,
    onOpenAgentHub: () -> Unit = {},
    onOpenQuickCommand: () -> Unit = {},
    onOpenQuickReview: () -> Unit = {},
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Attach Context & Tools",
                style = MaterialTheme.typography.headlineMedium
            )

            SheetOptionRow(
                icon = Icons.Outlined.Hub,
                title = "Connect Coding Agent",
                subtitle = "OpenCode, Claude Code, Grok Build, Codex, Aider & Local LLM",
                testTag = "attach_connect_agent_option",
                onClick = {
                    onDismiss()
                    onOpenAgentHub()
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.Terminal,
                title = "Run Shell Command",
                subtitle = "Execute a sandboxed command & post output to chat",
                testTag = "attach_run_command_option",
                onClick = {
                    onDismiss()
                    onOpenQuickCommand()
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.Code,
                title = "Review Code Snippet",
                subtitle = "Paste code to inspect syntax/diff or ask agent for review",
                testTag = "attach_review_code_option",
                onClick = {
                    onDismiss()
                    onOpenQuickReview()
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.Image,
                title = "Attach Image or UI Screenshot",
                subtitle = "Zero-permission Photo Picker for multimodal vision",
                testTag = "attach_pick_image_option",
                onClick = {
                    onDismiss()
                    onPickImage()
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Run Structured AI Review",
                subtitle = "Generate priority level, key findings & suggested bot",
                testTag = "attach_run_triage_option",
                onClick = {
                    onDismiss()
                    onRunTriage()
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.Code,
                title = "Insert Kotlin / Compose Sample",
                subtitle = "Start with a clean state-driven Compose card snippet",
                onClick = {
                    onDismiss()
                    onInsertSnippet(
                        "Review and improve this Jetpack Compose card:\n\n" +
                            "```kotlin\n" +
                            "@Composable\n" +
                            "fun TaskCard(title: String, done: Boolean, onToggle: () -> Unit) {\n" +
                            "    Card(onClick = onToggle) {\n" +
                            "        Text(text = title)\n" +
                            "    }\n" +
                            "}\n" +
                            "```"
                    )
                }
            )

            SheetOptionRow(
                icon = Icons.Outlined.Description,
                title = "Insert App Feature Spec Template",
                subtitle = "Outline screens, state, and tests before building",
                onClick = {
                    onDismiss()
                    onInsertSnippet(
                        "Help me design and build this app feature:\n" +
                            "- Goal:\n" +
                            "- Target screens / UI:\n" +
                            "- Data & state requirements:\n" +
                            "- Acceptance checks:"
                    )
                }
            )
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
