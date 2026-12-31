package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BotReplyTransformMode
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageThinkingHelper
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.viewmodel.MessageTransformState

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.outlined.ForwardToInbox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.ui.components.BotAvatar

import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Checklist
import com.example.domain.model.MarkdownParser
import com.example.ui.components.MarkdownContentView

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BotReplyBubble(
    message: ChatMessage,
    transformState: MessageTransformState?,
    availableBots: List<BotThread>,
    onEditMessage: (Long, String) -> Unit,
    onEnhanceMessage: (ChatMessage) -> Unit,
    onPlanMessage: (ChatMessage) -> Unit,
    onRegenerateMessage: (ChatMessage) -> Unit,
    onSaveWorkflowAsSkill: (ChatMessage, String, String) -> Unit,
    onExplainReasoning: (ChatMessage) -> Unit,
    onForwardMessage: (ChatMessage, String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null,
    onAskReviewHelp: ((ChatMessage) -> Unit)? = null
) {
    val haptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    val clipboard = LocalClipboardManager.current

    var showMenu by remember { mutableStateOf(false) }
    var showThinking by rememberSaveable(message.id) { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showForwardDialog by remember { mutableStateOf(false) }
    var showSaveSkillDialog by remember { mutableStateOf(false) }

    val thinkingText = remember(message.actionLabel) {
        MessageThinkingHelper.decodeThinkingAction(message.actionLabel)
    }
    val isTransformingThis = transformState?.messageId == message.id
    val isAnyTransformRunning = transformState != null
    val displayedText = if (
        isTransformingThis &&
        transformState.mode != BotReplyTransformMode.EXPLAIN_REASONING &&
        transformState.partialText.isNotBlank()
    ) {
        transformState.partialText
    } else {
        message.content
    }
    val displayedThinking = if (
        isTransformingThis &&
        transformState.mode == BotReplyTransformMode.EXPLAIN_REASONING &&
        transformState.partialText.isNotBlank()
    ) {
        transformState.partialText
    } else {
        thinkingText
    }

    val cardScale by animateFloatAsState(
        targetValue = if (showMenu) 0.99f else 1f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "bot_reply_menu_scale"
    )

    val cardBorderColor by animateColorAsState(
        targetValue = if (showMenu || isTransformingThis) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)
        },
        animationSpec = if (reducedMotion) tween(0) else tween(180),
        label = "bot_reply_border_color"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = if (showMenu || isTransformingThis) 1.5.dp else 1.dp,
                    color = cardBorderColor
                ),
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                    }
                    .animateContentSize(
                        animationSpec = if (reducedMotion) {
                            tween(0)
                        } else {
                            spring(stiffness = Spring.StiffnessMediumLow)
                        }
                    )
                    // Secondary-button (right-click) support for desktop, ChromeOS, and tablets
                    .pointerInput(message.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    haptics.selectionTick()
                                    showMenu = true
                                }
                            }
                        }
                    }
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.longPressConfirm()
                            showMenu = true
                        }
                    )
                    .testTag("bot_reply_card_${message.id}")
            ) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(message.accentHex))
                            )
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (thinkingText != null) {
                                Surface(
                                    onClick = {
                                        haptics.selectionTick()
                                        showThinking = !showThinking
                                    },
                                    shape = CircleShape,
                                    color = if (showThinking) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("bot_reply_thinking_chip_${message.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Psychology,
                                            contentDescription = null,
                                            tint = if (showThinking) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (showThinking) "Hide Thinking" else "Thinking",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (showThinking) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                haptics.selectionTick()
                                showMenu = true
                            },
                            modifier = Modifier.testTag("bot_reply_menu_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreHoriz,
                                contentDescription = stringResource(R.string.cd_bot_reply_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isTransformingThis,
                        enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(160)) + expandVertically(tween(180)),
                        exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(120)) + shrinkVertically(tween(160))
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = transformState?.statusLabel.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showThinking,
                        enter = if (reducedMotion) {
                            fadeIn(tween(0))
                        } else {
                            fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                expandVertically(tween(220, easing = FastOutSlowInEasing))
                        },
                        exit = if (reducedMotion) {
                            fadeOut(tween(0))
                        } else {
                            fadeOut(tween(140)) + shrinkVertically(tween(180))
                        }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 10.dp, bottom = 2.dp)
                                .testTag("bot_reply_thinking_panel_${message.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Psychology,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.bot_reply_thinking_title),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (!displayedThinking.isNullOrBlank()) {
                                    Text(
                                        text = displayedThinking,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.bot_reply_thinking_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            onExplainReasoning(message)
                                        },
                                        enabled = !isAnyTransformRunning,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .testTag("bot_reply_explain_reasoning_button_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.bot_reply_explain_reasoning))
                                    }
                                }
                            }
                        }
                    }

                    MarkdownContentView(
                        text = displayedText,
                        onRunCodeInConsole = onRunCodeInConsole,
                        onInspectCode = onInspectCode,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
            }

            BotReplyContextMenu(
                expanded = showMenu,
                messageId = message.id,
                isThinkingVisible = showThinking,
                isTransformDisabled = isAnyTransformRunning,
                onDismiss = { showMenu = false },
                onEditMessage = {
                    showMenu = false
                    showEditDialog = true
                },
                onToggleThinking = {
                    showMenu = false
                    showThinking = !showThinking
                },
                onEnhance = {
                    showMenu = false
                    haptics.tap()
                    onEnhanceMessage(message)
                },
                onPlan = {
                    showMenu = false
                    haptics.tap()
                    onPlanMessage(message)
                },
                onRegenerate = {
                    showMenu = false
                    haptics.tap()
                    onRegenerateMessage(message)
                },
                onSaveAsSkill = {
                    showMenu = false
                    haptics.tap()
                    showSaveSkillDialog = true
                },
                onForward = {
                    showMenu = false
                    haptics.tap()
                    showForwardDialog = true
                },
                canForward = availableBots.isNotEmpty(),
                onAskReviewHelp = if (onAskReviewHelp != null && availableBots.isNotEmpty()) {
                    {
                        showMenu = false
                        haptics.tap()
                        onAskReviewHelp(message)
                    }
                } else {
                    null
                },
                onCopy = {
                    showMenu = false
                    haptics.selectionTick()
                    clipboard.setText(AnnotatedString(message.content))
                }
            )
        }
    }

    if (showEditDialog) {
        EditBotMessageDialog(
            senderName = message.senderName,
            initialText = message.content,
            onSave = { updated ->
                onEditMessage(message.id, updated)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showForwardDialog && availableBots.isNotEmpty()) {
        ForwardMessageDialog(
            message = message,
            availableBots = availableBots,
            onConfirm = { targetId, note, openAfter ->
                onForwardMessage(message, targetId, note, openAfter)
                showForwardDialog = false
            },
            onDismiss = { showForwardDialog = false }
        )
    }

    if (showSaveSkillDialog) {
        SaveWorkflowSkillDialog(
            message = message,
            onConfirm = { skillName, summary ->
                onSaveWorkflowAsSkill(message, skillName, summary)
                showSaveSkillDialog = false
            },
            onDismiss = { showSaveSkillDialog = false }
        )
    }
}

@Composable
private fun BotReplyContextMenu(
    expanded: Boolean,
    messageId: Long,
    isThinkingVisible: Boolean,
    isTransformDisabled: Boolean,
    onDismiss: () -> Unit,
    onEditMessage: () -> Unit,
    onToggleThinking: () -> Unit,
    onEnhance: () -> Unit,
    onPlan: () -> Unit,
    onRegenerate: () -> Unit,
    onSaveAsSkill: () -> Unit,
    onForward: () -> Unit,
    canForward: Boolean,
    onAskReviewHelp: (() -> Unit)?,
    onCopy: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_edit)) },
            onClick = onEditMessage,
            modifier = Modifier.testTag("bot_reply_action_edit_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = {
                Text(
                    if (isThinkingVisible) {
                        stringResource(R.string.bot_reply_action_hide_thinking)
                    } else {
                        stringResource(R.string.bot_reply_action_show_thinking)
                    }
                )
            },
            onClick = onToggleThinking,
            modifier = Modifier.testTag("bot_reply_action_thinking_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_enhance)) },
            enabled = !isTransformDisabled,
            onClick = onEnhance,
            modifier = Modifier.testTag("bot_reply_action_enhance_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Checklist,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_plan)) },
            enabled = !isTransformDisabled,
            onClick = onPlan,
            modifier = Modifier.testTag("bot_reply_action_plan_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_regenerate)) },
            enabled = !isTransformDisabled,
            onClick = onRegenerate,
            modifier = Modifier.testTag("bot_reply_action_regenerate_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.BookmarkAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_save_skill)) },
            onClick = onSaveAsSkill,
            modifier = Modifier.testTag("bot_reply_action_save_skill_$messageId")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ForwardToInbox,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_forward)) },
            enabled = canForward,
            onClick = onForward,
            modifier = Modifier.testTag("bot_reply_action_forward_$messageId")
        )
        if (onAskReviewHelp != null) {
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                text = { Text(stringResource(R.string.menu_ask_review_help)) },
                onClick = onAskReviewHelp,
                modifier = Modifier.testTag("bot_reply_action_review_help_$messageId")
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text(stringResource(R.string.bot_reply_action_copy)) },
            onClick = onCopy,
            modifier = Modifier.testTag("bot_reply_action_copy_$messageId")
        )
    }
}

@Composable
private fun EditBotMessageDialog(
    senderName: String,
    initialText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialText) { mutableStateOf(initialText) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val toolbar = LocalTextToolbar.current

    AlertDialog(
        onDismissRequest = {
            dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Edit $senderName Reply",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        minLines = 4,
                        maxLines = 12,
                        label = { Text("Reply Content") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp)
                            .testTag("edit_bot_message_input")
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${draft.trim().length} characters",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty()) {
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            onSave(trimmed)
                        }
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.testTag("edit_bot_message_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ForwardMessageDialog(
    message: ChatMessage,
    availableBots: List<BotThread>,
    onConfirm: (targetThreadId: String, note: String, openAfter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedBotId by remember(availableBots) { mutableStateOf(availableBots.firstOrNull()?.id) }
    var note by remember { mutableStateOf("") }
    var openAfter by remember { mutableStateOf(true) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val toolbar = LocalTextToolbar.current

    AlertDialog(
        onDismissRequest = {
            dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ForwardToInbox,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.bot_reply_action_forward),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose a specialist to receive ${message.senderName}'s reply:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                        ) {
                            items(availableBots, key = { it.id }) { bot ->
                                val selected = bot.id == selectedBotId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedBotId = bot.id }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("forward_target_${bot.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { selectedBotId = bot.id }
                                    )
                                    BotAvatar(
                                        shape = bot.avatarShape,
                                        accentHex = bot.accentHex,
                                        size = 24.dp,
                                        style = bot.avatarStyle,
                                        eyeStyleArch = bot.avatarStyle == BotAvatarStyle.FLAT,
                                        animated = false
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bot.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = bot.roleLabel,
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
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Optional instruction") },
                        placeholder = { Text("e.g. Verify these strings in /shared") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forward_note_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openAfter = !openAfter },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = openAfter,
                            onCheckedChange = { openAfter = it },
                            modifier = Modifier.testTag("forward_open_after_checkbox")
                        )
                        Text(
                            text = "Open target bot chat after forwarding",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = selectedBotId ?: return@Button
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onConfirm(target, note, openAfter)
                    }
                },
                enabled = selectedBotId != null,
                modifier = Modifier.testTag("forward_confirm_button")
            ) {
                Text("Forward")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SaveWorkflowSkillDialog(
    message: ChatMessage,
    onConfirm: (skillName: String, summary: String) -> Unit,
    onDismiss: () -> Unit
) {
    val suggested = remember(message.content) { MarkdownParser.suggestSkillName(message.content) }
    var skillName by remember(suggested) { mutableStateOf(suggested) }
    var summary by remember { mutableStateOf("") }
    val slugPreview = remember(skillName) { MarkdownParser.toSkillSlug(skillName) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val toolbar = LocalTextToolbar.current

    AlertDialog(
        onDismissRequest = {
            dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Outlined.BookmarkAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.bot_reply_action_save_skill),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            WithSafeTextToolbar {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = skillName,
                        onValueChange = { skillName = it },
                        label = { Text("Skill name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_skill_name_input")
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Short description (optional)") },
                        placeholder = { Text("When should this bot reuse this workflow?") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_skill_summary_input")
                    )
                    Text(
                        text = "Saves to /skills/$slugPreview.md and bot Skills memory.",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = skillName.trim()
                    if (cleaned.isNotEmpty()) {
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            onConfirm(cleaned, summary)
                        }
                    }
                },
                enabled = skillName.isNotBlank(),
                modifier = Modifier.testTag("save_skill_confirm_button")
            ) {
                Text("Save Skill")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                }
            ) {
                Text("Cancel")
            }
        }
    )
}
