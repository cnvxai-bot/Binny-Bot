package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.domain.model.ApprovalCardPayload
import com.example.domain.model.ApprovalCardStatus
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.ChatMessage
import com.example.domain.model.PendingToolApproval
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.viewmodel.AiStreamState

@Composable
internal fun AnimatedApprovalCard(
    message: ChatMessage,
    onResolve: (approvalId: String, threadId: String, resolution: ApprovalResolution) -> Unit,
    modifier: Modifier = Modifier
) {
    val payload = remember(message.content) { ApprovalCardPayload.decode(message.content) }
    val reducedMotion = LocalReducedMotion.current
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current

    if (payload == null) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(14.dp)
            )
        }
        return
    }

    val isPending = payload.status == ApprovalCardStatus.PENDING
    val infiniteTransition = rememberInfiniteTransition(label = "approval_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isPending && !reducedMotion) 1.18f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "approval_halo_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (isPending) 0.45f else 0f,
        targetValue = if (isPending && !reducedMotion) 0.14f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "approval_halo_alpha"
    )

    val statusTint by animateColorAsState(
        targetValue = when (payload.status) {
            ApprovalCardStatus.PENDING -> workspaceColors.warning
            ApprovalCardStatus.APPROVED, ApprovalCardStatus.ALWAYS_APPROVED -> workspaceColors.success
            ApprovalCardStatus.DENIED -> MaterialTheme.colorScheme.error
        },
        animationSpec = if (reducedMotion) tween(0) else tween(260),
        label = "approval_card_tint"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (isPending) 1f else 0.99f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "approval_card_scale"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (isPending) 1.5.dp else 1.dp, statusTint.copy(alpha = if (isPending) 0.72f else 0.42f)),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .animateContentSize(
                animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow)
            )
            .testTag("approval_card_${payload.approvalId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
                    if (isPending) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                    alpha = pulseAlpha
                                }
                                .clip(CircleShape)
                                .background(statusTint)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusTint.copy(alpha = 0.16f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (payload.status) {
                                    ApprovalCardStatus.PENDING -> Icons.Outlined.Shield
                                    ApprovalCardStatus.APPROVED, ApprovalCardStatus.ALWAYS_APPROVED -> Icons.Outlined.VerifiedUser
                                    ApprovalCardStatus.DENIED -> Icons.Outlined.Security
                                },
                                contentDescription = stringResource(R.string.approval_card_title),
                                tint = statusTint,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (payload.status) {
                            ApprovalCardStatus.PENDING -> stringResource(R.string.approval_card_title)
                            ApprovalCardStatus.APPROVED -> "Approved once"
                            ApprovalCardStatus.ALWAYS_APPROVED -> "Allowed for bot"
                            ApprovalCardStatus.DENIED -> "Denied by user"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusTint
                    )
                    Text(
                        text = "${payload.botTitle} · ${payload.targetSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = payload.toolName,
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (payload.commandPreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = payload.commandPreview,
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            if (isPending) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.success()
                            onResolve(payload.approvalId, message.threadId, ApprovalResolution.APPROVE_ONCE)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("approval_approve_${payload.approvalId}")
                    ) {
                        Text(stringResource(R.string.approval_approve))
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.selectionTick()
                            onResolve(payload.approvalId, message.threadId, ApprovalResolution.APPROVE_ALWAYS_BOT)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("approval_always_${payload.approvalId}")
                    ) {
                        Text(stringResource(R.string.approval_always_allow))
                    }
                    TextButton(
                        onClick = {
                            haptics.longPressConfirm()
                            onResolve(payload.approvalId, message.threadId, ApprovalResolution.DENY)
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("approval_deny_${payload.approvalId}")
                    ) {
                        Text(stringResource(R.string.approval_deny))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PendingApprovalsBanner(
    pendingApprovals: List<PendingToolApproval>,
    activeThreadId: String?,
    onJumpToThread: (String) -> Unit,
    onResolve: (String, String, ApprovalResolution) -> Unit
) {
    val firstBackground = pendingApprovals.firstOrNull { it.threadId != activeThreadId }
        ?: pendingApprovals.firstOrNull()
        ?: return
    val workspaceColors = LocalWorkspaceColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = workspaceColors.warning.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, workspaceColors.warning.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("pending_approvals_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint = workspaceColors.warning,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${pendingApprovals.size} permission${if (pendingApprovals.size > 1) "s" else ""} needed",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${firstBackground.botTitle}: ${firstBackground.targetSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (firstBackground.threadId != activeThreadId) {
                TextButton(
                    onClick = { onJumpToThread(firstBackground.threadId) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Open")
                }
            } else {
                TextButton(
                    onClick = {
                        onResolve(
                            firstBackground.id,
                            firstBackground.threadId,
                            ApprovalResolution.APPROVE_ONCE
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Approve")
                }
            }
        }
    }
}

@Composable
fun CreateGroupChatDialog(
    availableBots: List<BotThread>,
    onConfirm: (
        title: String,
        subtitle: String,
        memberIds: List<String>,
        accentHex: Long,
        instructions: String,
        workspaceFolder: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val nonGroupBots = remember(availableBots) { availableBots.filterNot { it.isGroup } }
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var workspaceFolder by remember { mutableStateOf("") }
    var selectedAccent by remember { mutableLongStateOf(0xFF7B61FFL) }
    val selectedMembers = remember {
        mutableStateListOf<String>().apply {
            addAll(nonGroupBots.take(2).map { it.id })
        }
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val toolbar = LocalTextToolbar.current

    Dialog(onDismissRequest = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }) {
        WithSafeTextToolbar {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = Color(selectedAccent)
                        )
                        Text(
                            text = stringResource(R.string.create_group_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close))
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Group name") },
                        placeholder = { Text("e.g. App Release Crew") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_group_name_input")
                    )

                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Goal / role (optional)") },
                        placeholder = { Text("Code, review & ship features together") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = workspaceFolder,
                        onValueChange = { workspaceFolder = it },
                        label = { Text("Shared workspace folder (optional)") },
                        placeholder = { Text("bots/release-crew") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.create_group_members_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            nonGroupBots.forEach { bot ->
                                val isChecked = bot.id in selectedMembers
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isChecked) selectedMembers.remove(bot.id)
                                            else selectedMembers.add(bot.id)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("group_member_option_${bot.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked && bot.id !in selectedMembers) selectedMembers.add(bot.id)
                                            else if (!checked) selectedMembers.remove(bot.id)
                                        }
                                    )
                                    BotAvatar(
                                        shape = bot.avatarShape,
                                        accentHex = bot.accentHex,
                                        size = 24.dp,
                                        style = bot.avatarStyle,
                                        animated = false
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bot.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${bot.agentKind.shortBadge} · bots/${bot.effectiveWorkspaceSlug}",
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
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Group coordination rules (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BOT_COLOR_PALETTE.take(8).forEach { hex ->
                            val selected = hex == selectedAccent
                            Surface(
                                onClick = { selectedAccent = hex },
                                shape = CircleShape,
                                color = Color(hex),
                                border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                                modifier = Modifier.size(48.dp).padding(8.dp)
                            ) {}
                        }
                    }

                    val canCreate = title.isNotBlank() && selectedMembers.size >= 2
                    Button(
                        onClick = {
                            dismissWithTextCleanup(focus, keyboard, toolbar) {
                                onConfirm(
                                    title.trim(),
                                    subtitle.trim(),
                                    selectedMembers.toList(),
                                    selectedAccent,
                                    instructions.trim(),
                                    workspaceFolder.trim().ifBlank { null }
                                )
                            }
                        },
                        enabled = canCreate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_group_confirm_button")
                    ) {
                        Text("Create Group (${selectedMembers.size} bots)")
                    }
                }
            }
        }
    }
}

@Composable
fun AskBotReviewHelpDialog(
    activeThreadTitle: String,
    availableBots: List<BotThread>,
    excerpt: String?,
    onConfirm: (helperBotId: String, modeLabel: String, customNote: String, excerpt: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val candidates = remember(availableBots) { availableBots.filterNot { it.isGroup } }
    var selectedBotId by remember(candidates) { mutableStateOf(candidates.firstOrNull()?.id) }
    val modes = remember { listOf("Code Review", "Help & Fix", "Verify Edge Cases", "Security Audit") }
    var selectedMode by remember { mutableStateOf(modes.first()) }
    var customNote by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val toolbar = LocalTextToolbar.current

    AlertDialog(
        onDismissRequest = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.ask_review_dialog_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pick a bot to inspect $activeThreadTitle's latest work and post feedback inline:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        modes.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode },
                                label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                        ) {
                            items(candidates, key = { it.id }) { bot ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedBotId = bot.id }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("review_helper_${bot.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = bot.id == selectedBotId,
                                        onClick = { selectedBotId = bot.id }
                                    )
                                    BotAvatar(
                                        shape = bot.avatarShape,
                                        accentHex = bot.accentHex,
                                        size = 24.dp,
                                        style = bot.avatarStyle,
                                        animated = false
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bot.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(
                                            text = "${bot.roleLabel} · ${bot.agentKind.shortBadge}",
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
                        value = customNote,
                        onValueChange = { customNote = it },
                        label = { Text("Focus note (optional)") },
                        placeholder = { Text("Check error handling, tests, and performance") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = selectedBotId ?: return@Button
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onConfirm(target, selectedMode, customNote.trim(), excerpt)
                    }
                },
                enabled = selectedBotId != null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("review_confirm_button")
            ) {
                Text("Ask Bot")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RunningBotsDialog(
    threads: List<BotThread>,
    runningThreadIds: Set<String>,
    threadAiStates: Map<String, AiStreamState>,
    onSelectThread: (String) -> Unit,
    onStopThread: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val runningThreads = remember(threads, runningThreadIds) {
        threads.filter { it.id in runningThreadIds }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Active Bots (${runningThreads.size})") },
        text = {
            if (runningThreads.isEmpty()) {
                Text(
                    text = "No bots are currently running.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    runningThreads.forEach { bot ->
                        val status = when (val st = threadAiStates[bot.id]) {
                            is AiStreamState.Streaming -> st.statusLabel ?: "Streaming response…"
                            is AiStreamState.Loading -> "Preparing workspace…"
                            else -> "Running…"
                        }
                        Surface(
                            onClick = {
                                onSelectThread(bot.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(bot.accentHex)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bot.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onStopThread(bot.id) },
                                    modifier = Modifier.testTag("stop_running_bot_${bot.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Stop,
                                        contentDescription = stringResource(R.string.cd_stop_generating),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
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
