package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.EngineSource
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.theme.LocalWorkspaceColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Soft atmospheric radial glow behind the top area of Settings.
 * Pauses motion automatically when [LocalReducedMotion] is enabled.
 */
@Composable
internal fun SettingsAmbientGlow(
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val phase = if (reducedMotion) {
        0.2f
    } else {
        val transition = rememberInfiniteTransition(label = "settings_ambient_glow")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glow_phase"
        ).value
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val driftX = cos(phase) * w * 0.08f
        val driftY = sin(phase) * h * 0.06f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(w * 0.22f + driftX, h * 0.10f + driftY),
                radius = (w * 0.65f).coerceAtLeast(180f)
            ),
            radius = (w * 0.65f).coerceAtLeast(180f),
            center = Offset(w * 0.22f + driftX, h * 0.10f + driftY)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.13f), Color.Transparent),
                center = Offset(w * 0.84f - driftX, h * 0.08f - driftY),
                radius = (w * 0.55f).coerceAtLeast(160f)
            ),
            radius = (w * 0.55f).coerceAtLeast(160f),
            center = Offset(w * 0.84f - driftX, h * 0.08f - driftY)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tertiary.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.28f + driftY * 0.5f),
                radius = (w * 0.5f).coerceAtLeast(150f)
            ),
            radius = (w * 0.5f).coerceAtLeast(150f),
            center = Offset(w * 0.5f, h * 0.28f + driftY * 0.5f)
        )
    }
}

/**
 * Small glowing status beacon with gentle breathing ripple when active.
 */
@Composable
internal fun LiveStatusBeacon(
    color: Color,
    isActive: Boolean = true,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val pulse = if (reducedMotion || !isActive) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "status_beacon")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "beacon_pulse"
        ).value
    }

    Box(
        modifier = modifier.size(size * 2.1f),
        contentAlignment = Alignment.Center
    ) {
        if (isActive && !reducedMotion) {
            Box(
                modifier = Modifier
                    .size(size * (1f + pulse * 1.15f))
                    .graphicsLayer { alpha = (1f - pulse) * 0.45f }
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/**
 * Staggered fade + spring slide entrance for settings cards.
 */
@Composable
internal fun AnimatedStaggerCard(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    var visible by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            delay((index * 42L).coerceAtMost(210L))
            visible = true
        }
    }

    if (reducedMotion) {
        Box(modifier = modifier) { content() }
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)) + slideInVertically(
                initialOffsetY = { (it * 0.14f).toInt().coerceAtMost(42) },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            modifier = modifier
        ) {
            content()
        }
    }
}

/**
 * Atmospheric hero summary card with live status beacon, active bot avatar,
 * rolling engine label transitions, and interactive stat pills that navigate to tabs.
 */
@Composable
internal fun SettingsAuroraHeroCard(
    activeThread: BotThread?,
    activeEngineLabel: String,
    engineSource: EngineSource,
    savedProfilesCount: Int,
    routedBotsCount: Int,
    sectionsCount: Int,
    onSelectTab: (SettingsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val workspaceColors = LocalWorkspaceColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val baseColor = MaterialTheme.colorScheme.surfaceContainerLow

    val shimmer = if (reducedMotion) {
        0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "hero_aurora_shimmer")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hero_shimmer_pos"
        ).value
    }

    val badgeColor by animateColorAsState(
        targetValue = when (engineSource) {
            EngineSource.BOT_OVERRIDE -> MaterialTheme.colorScheme.primaryContainer
            EngineSource.SECTION_DEFAULT -> MaterialTheme.colorScheme.secondaryContainer
            EngineSource.GLOBAL_DEFAULT -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(220),
        label = "hero_badge_bg"
    )
    val badgeFg by animateColorAsState(
        targetValue = when (engineSource) {
            EngineSource.BOT_OVERRIDE -> MaterialTheme.colorScheme.onPrimaryContainer
            EngineSource.SECTION_DEFAULT -> MaterialTheme.colorScheme.onSecondaryContainer
            EngineSource.GLOBAL_DEFAULT -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(220),
        label = "hero_badge_fg"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = baseColor.copy(alpha = 0.92f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    primary.copy(alpha = 0.45f),
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    secondary.copy(alpha = 0.35f)
                )
            )
        ),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.14f),
                            Color.Transparent,
                            secondary.copy(alpha = 0.10f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
                val orbCenter = Offset(
                    x = size.width * (0.18f + shimmer * 0.64f),
                    y = size.height * 0.22f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.15f), Color.Transparent),
                        center = orbCenter,
                        radius = size.width * 0.48f
                    ),
                    radius = size.width * 0.48f,
                    center = orbCenter
                )
            }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeThread != null) {
                    BotAvatar(
                        shape = activeThread.avatarShape,
                        accentHex = activeThread.accentHex,
                        size = 40.dp,
                        style = activeThread.avatarStyle,
                        tiltInPicker = activeThread.avatarStyle == BotAvatarStyle.FLAT,
                        animated = !reducedMotion,
                        interactive = true
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LiveStatusBeacon(
                            color = workspaceColors.success,
                            isActive = true,
                            size = 7.dp
                        )
                        Text(
                            text = "Active for ${activeThread?.title ?: "Workspace"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(1.dp))
                    AnimatedContent(
                        targetState = activeEngineLabel,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn() togetherWith fadeOut()
                            } else {
                                (fadeIn(tween(200)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(150))
                            }
                        },
                        label = "hero_engine_label"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor
                ) {
                    Text(
                        text = engineSource.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InteractiveStatPill(
                    label = "Profiles",
                    count = savedProfilesCount,
                    onClick = { onSelectTab(SettingsTab.PROFILES) },
                    modifier = Modifier.weight(1f)
                )
                InteractiveStatPill(
                    label = "Overrides",
                    count = routedBotsCount,
                    onClick = { onSelectTab(SettingsTab.ROUTING) },
                    modifier = Modifier.weight(1f)
                )
                InteractiveStatPill(
                    label = "Sections",
                    count = sectionsCount,
                    onClick = { onSelectTab(SettingsTab.ROUTING) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun InteractiveStatPill(
    label: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "stat_pill_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn() togetherWith fadeOut()
                    } else {
                        (fadeIn(tween(180)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(120))
                    }
                },
                label = "stat_count_$label"
            ) { value ->
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Polished animated tab pill with spring scale, color interpolation, and subtle icon pop.
 */
@Composable
internal fun AnimatedSettingsTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
        animationSpec = tween(220),
        label = "tab_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        animationSpec = tween(220),
        label = "tab_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "tab_fg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "tab_icon_fg"
    )
    val scale by animateFloatAsState(
        targetValue = when {
            reducedMotion -> 1f
            pressed -> 0.94f
            selected -> 1.02f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
        label = "tab_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor
            )
        }
    }
}
