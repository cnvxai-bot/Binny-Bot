package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.SlashCommandAction
import com.example.domain.model.SlashCommandItem
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.theme.MonoSmallStyle

@Composable
internal fun MentionSuggestionsPopup(
    visible: Boolean,
    candidates: List<BotThread>,
    maxWidth: androidx.compose.ui.unit.Dp,
    onSelectBot: (BotThread) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible && candidates.isNotEmpty(),
        enter = if (reducedMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                expandVertically(tween(160, easing = FastOutSlowInEasing))
        },
        exit = if (reducedMotion) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(100)) + shrinkVertically(tween(120))
        },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("mention_suggestions_popup")
        ) {
            Column {
                Text(
                    text = "Route message to teammate (@mention)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp)
                ) {
                    items(candidates, key = { it.id }) { bot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBot(bot) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("mention_candidate_${bot.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BotAvatar(
                                shape = bot.avatarShape,
                                accentHex = bot.accentHex,
                                size = 28.dp,
                                style = bot.avatarStyle,
                                eyeStyleArch = bot.avatarStyle == BotAvatarStyle.FLAT,
                                animated = false
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = bot.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${ChatCollaborationHelper.toMentionHandle(bot.title)}",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = bot.roleLabel,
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
}

@Composable
internal fun SlashCommandsPopup(
    visible: Boolean,
    commands: List<SlashCommandItem>,
    maxWidth: androidx.compose.ui.unit.Dp,
    onSelectCommand: (SlashCommandItem) -> Unit,
    onManageTemplates: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible && commands.isNotEmpty(),
        enter = if (reducedMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                expandVertically(tween(160, easing = FastOutSlowInEasing))
        },
        exit = if (reducedMotion) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(100)) + shrinkVertically(tween(120))
        },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("slash_commands_popup")
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Slash commands, skills & templates",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onManageTemplates,
                        modifier = Modifier.testTag("slash_popup_manage_button")
                    ) {
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 240.dp)
                ) {
                    items(commands, key = { it.command }) { item ->
                        val icon = when {
                            item.isSkill -> Icons.Outlined.AutoAwesome
                            item.isCustom -> Icons.Outlined.BookmarkBorder
                            item.action == SlashCommandAction.RUN_TRIAGE -> Icons.Outlined.AutoAwesome
                            item.action == SlashCommandAction.OPEN_DESKTOP -> Icons.Outlined.DesktopWindows
                            item.action == SlashCommandAction.CLEAR_THREAD -> Icons.Outlined.DeleteSweep
                            else -> Icons.Outlined.Bolt
                        }
                        val tint = when {
                            item.isSkill -> MaterialTheme.colorScheme.tertiary
                            item.isCustom -> MaterialTheme.colorScheme.primary
                            item.action == SlashCommandAction.CLEAR_THREAD -> MaterialTheme.colorScheme.error
                            item.action == SlashCommandAction.RUN_TRIAGE -> MaterialTheme.colorScheme.primary
                            item.action == SlashCommandAction.OPEN_DESKTOP -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCommand(item) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("slash_cmd_${item.command.removePrefix("/")}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.command,
                                        style = MonoSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = tint
                                    )
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = item.description,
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
}
