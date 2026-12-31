package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CustomAvatarStorage
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.example.ui.theme.BotBlue
import com.example.ui.theme.BotOrange
import com.example.ui.theme.PrimaryCrimson
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHighest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun BotAvatar(
    shape: BotAvatarShape,
    accentHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    style: BotAvatarStyle = BotAvatarStyle.PLUSH,
    showAmbientGlow: Boolean = false,
    tiltInPicker: Boolean = false,
    showSelectionRing: Boolean = false,
    eyeStyleArch: Boolean = false,
    animated: Boolean = true,
    interactive: Boolean = false,
    isThinking: Boolean = false,
    externalReactionTrigger: Int = 0,
    customAvatarPath: String? = null,
    onAvatarTap: (() -> Unit)? = null,
    onAvatarLongPress: (() -> Unit)? = null
) {
    val fillColor = Color(accentHex)
    if (!customAvatarPath.isNullOrBlank()) {
        val loadedPhoto by rememberCustomAvatarBitmap(customAvatarPath)
        val photoBitmap = loadedPhoto
        if (photoBitmap != null) {
            CustomAvatarPhoto(
                bitmap = photoBitmap,
                accentHex = accentHex,
                size = size,
                shape = shape,
                showSelectionRing = showSelectionRing,
                isThinking = isThinking,
                modifier = modifier
            )
            return
        }
    }
    if (shape == BotAvatarShape.GROUP_CLUSTER) {
        GroupClusterAvatar(
            size = size,
            style = style,
            animated = animated,
            isThinking = isThinking,
            externalReactionTrigger = externalReactionTrigger,
            modifier = modifier
        )
        return
    }

    val workspaceHaptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val effectiveAnimated = animated && !reducedMotion
    val scope = rememberCoroutineScope()

    val steadyPlushPx = remember(size, density) {
        with(density) { (size.toPx() * 0.80f * PlushAvatarCache.paddingRatio).coerceAtLeast(48f) }
    }
    var cachedPlushBitmap by remember(shape, accentHex, steadyPlushPx, style) {
        mutableStateOf<ImageBitmap?>(
            if (style == BotAvatarStyle.PLUSH) {
                PlushAvatarCache.getCachedPlushBody(shape, accentHex, steadyPlushPx)
            } else {
                null
            }
        )
    }
    LaunchedEffect(shape, accentHex, steadyPlushPx, style) {
        if (style == BotAvatarStyle.PLUSH && cachedPlushBitmap == null) {
            cachedPlushBitmap = withContext(Dispatchers.Default) {
                PlushAvatarCache.prewarmPlushBody(shape, accentHex, steadyPlushPx)
            }
        }
    }

    // Deterministic per-bot phase offset so avatars feel unique rather than moving in unison
    val seed = remember(shape, accentHex) {
        val raw = (shape.ordinal * 37 + (accentHex xor (accentHex ushr 32)).toInt())
        (abs(raw) % 1000) / 1000f
    }

    // Continuous idle breathing, bobbing, tilt & eye glancing
    val idleClock = if (effectiveAnimated) {
        val transition = rememberInfiniteTransition(label = "bot_avatar_idle")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isThinking) 1700 else 3600,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "bot_idle_phase"
        )
        val slowPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isThinking) 2400 else 5200,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "bot_slow_phase"
        )
        val aura = if (isThinking) {
            val auraState by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "bot_aura_pulse"
            )
            auraState
        } else {
            0f
        }
        Triple(phase + seed * (2.0 * PI).toFloat(), slowPhase + seed * 4.2f, aura)
    } else {
        Triple(0f, 0f, 0f)
    }

    // Natural periodic blink
    val blinkAnim = remember { Animatable(1f) }
    LaunchedEffect(effectiveAnimated, seed) {
        if (!effectiveAnimated) {
            blinkAnim.snapTo(1f)
            return@LaunchedEffect
        }
        delay((1400L + (seed * 2400L).toLong()))
        while (true) {
            blinkAnim.animateTo(0.08f, animationSpec = tween(durationMillis = 80))
            blinkAnim.animateTo(1f, animationSpec = tween(durationMillis = 110))
            val pauseMs = 3100L + ((seed * 2100f).toLong() % 2300L)
            delay(pauseMs)
        }
    }

    // Interactive spring physics (squash/stretch, wiggle, finger eye tracking, happy arch smile & ripple)
    val pressScaleX = remember { Animatable(1f) }
    val pressScaleY = remember { Animatable(1f) }
    val wiggleDeg = remember { Animatable(0f) }
    val touchEyeX = remember { Animatable(0f) }
    val touchEyeY = remember { Animatable(0f) }
    val dragTiltDeg = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(1f) }
    var isHappyReacting by remember { mutableStateOf(false) }

    // Plays joyful bounce + wiggle + brief happy eyes + expanding ring ripple
    fun triggerReactionBurst() {
        scope.launch {
            launch {
                pressScaleX.snapTo(0.86f)
                pressScaleX.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                pressScaleY.snapTo(1.20f)
                pressScaleY.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                wiggleDeg.snapTo(0f)
                wiggleDeg.animateTo(15f, animationSpec = tween(75))
                wiggleDeg.animateTo(-13f, animationSpec = tween(95))
                wiggleDeg.animateTo(8f, animationSpec = tween(90))
                wiggleDeg.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
            launch {
                rippleProgress.snapTo(0f)
                rippleProgress.animateTo(1f, animationSpec = tween(durationMillis = 520))
            }
            launch {
                isHappyReacting = true
                delay(1050L)
                isHappyReacting = false
            }
        }
    }

    LaunchedEffect(externalReactionTrigger) {
        if (externalReactionTrigger > 0) {
            triggerReactionBurst()
        }
    }

    val baseAngle = if (tiltInPicker) {
        when (shape) {
            BotAvatarShape.CIRCLE -> -10f
            BotAvatarShape.BEAN -> -16f
            BotAvatarShape.ROUNDED_SQUARE -> 24f
            BotAvatarShape.CAPSULE -> -22f
            BotAvatarShape.CLOUD -> 12f
            BotAvatarShape.GHOST -> -14f
            BotAvatarShape.FLOWER -> 10f
            BotAvatarShape.BELL -> -18f
            BotAvatarShape.DROPLET -> 12f
            BotAvatarShape.TRIANGLE -> -14f
            BotAvatarShape.BLOB -> -12f
            BotAvatarShape.STAR -> 16f
            BotAvatarShape.HEXAGON -> -8f
            BotAvatarShape.GROUP_CLUSTER -> 0f
        }
    } else {
        0f
    }

    val interactionModifier = if (interactive) {
        Modifier.pointerInput(onAvatarTap, onAvatarLongPress, workspaceHaptics) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var maxTravel = 0f
                var didTriggerLongPress = false
                val radius = (this.size.width.coerceAtLeast(1)) / 2f

                workspaceHaptics.selectionTick()
                scope.launch {
                    pressScaleX.animateTo(1.14f, spring(stiffness = Spring.StiffnessMedium))
                }
                scope.launch {
                    pressScaleY.animateTo(0.86f, spring(stiffness = Spring.StiffnessMedium))
                }

                // Track finger position so eyes look directly where the user touches/drags
                val initialDx = ((down.position.x - radius) / radius).coerceIn(-1f, 1f)
                val initialDy = ((down.position.y - radius) / radius).coerceIn(-1f, 1f)
                scope.launch { touchEyeX.snapTo(initialDx * 0.14f) }
                scope.launch { touchEyeY.snapTo(initialDy * 0.10f) }
                scope.launch { dragTiltDeg.snapTo(initialDx * 14f) }

                val holdJob = scope.launch {
                    delay(175L)
                    if (maxTravel < viewConfiguration.touchSlop * 2.2f) {
                        workspaceHaptics.holdPulse()
                        rippleProgress.snapTo(0.18f)
                        pressScaleX.animateTo(1.19f, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                    delay(220L)
                    if (maxTravel < viewConfiguration.touchSlop * 2.2f) {
                        didTriggerLongPress = true
                        workspaceHaptics.longPressConfirm()
                        triggerReactionBurst()
                        onAvatarLongPress?.invoke()
                    }
                }

                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val dist = hypot(
                        change.position.x - startPos.x,
                        change.position.y - startPos.y
                    )
                    if (dist > maxTravel) maxTravel = dist
                    if (dist > viewConfiguration.touchSlop * 2.2f && holdJob.isActive) {
                        holdJob.cancel()
                    }

                    val nx = ((change.position.x - radius) / radius).coerceIn(-1.2f, 1.2f)
                    val ny = ((change.position.y - radius) / radius).coerceIn(-1.2f, 1.2f)
                    scope.launch { touchEyeX.snapTo(nx.coerceIn(-1f, 1f) * 0.16f) }
                    scope.launch { touchEyeY.snapTo(ny.coerceIn(-1f, 1f) * 0.12f) }
                    scope.launch { dragTiltDeg.snapTo(nx.coerceIn(-1f, 1f) * 16f) }

                    if (change.pressed) {
                        change.consume()
                    }
                } while (event.changes.any { it.pressed })

                holdJob.cancel()

                // Release: return eyes & tilt smoothly, trigger pop reaction if tapped (not long-pressed)
                scope.launch {
                    touchEyeX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
                scope.launch {
                    touchEyeY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
                scope.launch {
                    dragTiltDeg.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }

                if (!didTriggerLongPress && maxTravel < viewConfiguration.touchSlop * 2.5f) {
                    workspaceHaptics.tap()
                    triggerReactionBurst()
                    onAvatarTap?.invoke()
                } else if (!didTriggerLongPress) {
                    scope.launch {
                        pressScaleX.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                    }
                    scope.launch {
                        pressScaleY.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                    }
                }
            }
        }
    } else {
        Modifier
    }

    val bodyScaleBase = if (showSelectionRing) 0.76f else 0.88f
    val canvasPx = remember(size, density) { with(density) { size.toPx().coerceAtLeast(1f) } }
    val cachedCorePath = remember(shape, canvasPx, bodyScaleBase) {
        val coreSize = canvasPx * bodyScaleBase
        buildAvatarPath(shape = shape, width = coreSize, height = coreSize).apply {
            translate(Offset((canvasPx - coreSize) / 2f, (canvasPx - coreSize) / 2f))
        }
    }
    val cachedOuterPath = remember(shape, canvasPx, showSelectionRing) {
        if (showSelectionRing) {
            val outerSize = canvasPx * 0.94f
            buildAvatarPath(shape = shape, width = outerSize, height = outerSize).apply {
                translate(Offset((canvasPx - outerSize) / 2f, (canvasPx - outerSize) / 2f))
            }
        } else {
            null
        }
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(interactionModifier)
    ) {
        val (phase, slowPhase, auraPulse) = idleClock
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        val breath = if (animated) {
            1f + sin(phase) * (if (isThinking) 0.048f else 0.028f)
        } else 1f
        val bobY = if (animated) {
            -sin(phase) * h * (if (isThinking) 0.052f else 0.032f)
        } else 0f
        val idleTilt = if (animated) {
            sin(slowPhase) * (if (isThinking) 9.5f else 4.6f)
        } else 0f
        val idleEyeX = if (animated) {
            if (isThinking) sin(phase * 1.3f) * 0.085f else sin(slowPhase + 0.6f) * 0.042f
        } else 0f
        val idleEyeY = if (animated) {
            -sin(phase + 0.4f) * (if (isThinking) 0.038f else 0.024f)
        } else 0f

        // Optional pulsing neon glow behind Plush heroes
        if (style == BotAvatarStyle.PLUSH && showAmbientGlow) {
            val neonPulse = if (effectiveAnimated) {
                (sin(phase) * 0.5f + 0.5f)
            } else {
                0.55f
            }
            drawPlushAmbientGlow(
                accentHex = accentHex,
                center = Offset(cx, cy),
                glowRadius = w * 0.94f,
                pulse = neonPulse,
                intensity = if (isThinking) 1.32f else 1.0f,
                showNeonRing = true
            )
        }

        // Thinking aura pulse ring
        if (animated && isThinking) {
            val r = (w * 0.44f) + auraPulse * (w * 0.16f)
            val alpha = (1f - auraPulse) * 0.45f
            drawCircle(
                color = fillColor.copy(alpha = alpha),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = (w * 0.045f).coerceAtLeast(1.5f))
            )
        }

        // Tap / bounce expanding ring ripple
        val rp = rippleProgress.value
        if (rp < 0.99f) {
            val r = (w * 0.36f) + rp * (w * 0.24f)
            val alpha = (1f - rp) * 0.65f
            drawCircle(
                color = fillColor.copy(alpha = alpha),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = (w * 0.05f).coerceAtLeast(1.5f))
            )
        }

        val totalAngle = baseAngle + idleTilt + wiggleDeg.value + dragTiltDeg.value
        val sx = breath * pressScaleX.value
        val sy = breath * pressScaleY.value

        translate(left = touchEyeX.value * w * 0.22f, top = bobY + touchEyeY.value * h * 0.18f) {
            scale(scaleX = sx, scaleY = sy, pivot = Offset(cx, cy)) {
                rotate(degrees = totalAngle, pivot = Offset(cx, cy)) {
                    val path = cachedCorePath

                    if (cachedOuterPath != null) {
                        drawPath(
                            path = cachedOuterPath,
                            color = fillColor,
                            style = Stroke(width = w * 0.055f)
                        )
                    }

                    val useHappyArch = eyeStyleArch || isHappyReacting

                    if (style == BotAvatarStyle.PLUSH) {
                        val coreDrawSize = w * bodyScaleBase
                        val plushDrawSize = coreDrawSize * PlushAvatarCache.paddingRatio
                        val plushImage = cachedPlushBitmap
                        if (plushImage != null) {
                            drawImage(
                                image = plushImage,
                                dstOffset = IntOffset(
                                    (cx - plushDrawSize / 2f).roundToInt(),
                                    (cy - plushDrawSize / 2f).roundToInt()
                                ),
                                dstSize = IntSize(
                                    plushDrawSize.roundToInt().coerceAtLeast(1),
                                    plushDrawSize.roundToInt().coerceAtLeast(1)
                                )
                            )
                        } else {
                            // Crisp silhouette fallback for the few ms while background cache warms
                            drawPath(path = path, color = fillColor)
                        }

                        val (plushEyeBaseX, plushEyeBaseY, plushEyeTilt) = when (shape) {
                            BotAvatarShape.TRIANGLE, BotAvatarShape.DROPLET -> Triple(0.025f, -0.02f, -6f)
                            BotAvatarShape.ROUNDED_SQUARE -> Triple(0.065f, -0.13f, -8f)
                            BotAvatarShape.BELL, BotAvatarShape.GHOST -> Triple(0.045f, -0.07f, -8f)
                            BotAvatarShape.STAR, BotAvatarShape.FLOWER -> Triple(0.04f, -0.09f, -8f)
                            else -> Triple(0.088f, -0.145f, -12f)
                        }
                        val combinedPlushEyeX = (plushEyeBaseX + idleEyeX + touchEyeX.value) * bodyScaleBase
                        val combinedPlushEyeY = (plushEyeBaseY + idleEyeY + touchEyeY.value) * bodyScaleBase

                        clipPath(path = path) {
                            if (useHappyArch && isHappyReacting) {
                                drawPlushArchEyes(
                                    eyeWidthRatio = 0.21f * bodyScaleBase,
                                    eyeHeightRatio = 0.145f * bodyScaleBase * blinkAnim.value.coerceAtLeast(0.28f),
                                    eyeYOffsetRatio = combinedPlushEyeY,
                                    eyeXOffsetRatio = combinedPlushEyeX,
                                    eyeStrokeScale = bodyScaleBase,
                                    tiltDegrees = plushEyeTilt,
                                    accentHex = accentHex
                                )
                            } else {
                                drawPlushCreamEyes(
                                    eyeWidthRatio = 0.088f * bodyScaleBase,
                                    eyeHeightRatio = 0.205f * bodyScaleBase,
                                    eyeYOffsetRatio = combinedPlushEyeY,
                                    eyeXOffsetRatio = combinedPlushEyeX,
                                    gapRatio = 0.092f * bodyScaleBase,
                                    eyeOpenness = blinkAnim.value,
                                    tiltDegrees = plushEyeTilt,
                                    accentHex = accentHex
                                )
                            }
                        }
                    } else {
                        drawPath(path = path, color = fillColor)

                        val eyeYOffset = when (shape) {
                            BotAvatarShape.DROPLET, BotAvatarShape.TRIANGLE -> 0.08f
                            BotAvatarShape.BELL, BotAvatarShape.GHOST -> 0.05f
                            BotAvatarShape.CLOUD -> 0.04f
                            else -> 0.0f
                        } * bodyScaleBase

                        val combinedEyeX = (idleEyeX + touchEyeX.value) * bodyScaleBase
                        val combinedEyeY = eyeYOffset + (idleEyeY + touchEyeY.value) * bodyScaleBase

                        clipPath(path = path) {
                            if (useHappyArch) {
                                drawArchEyes(
                                    eyeWidthRatio = 0.24f * bodyScaleBase,
                                    eyeHeightRatio = 0.16f * bodyScaleBase * blinkAnim.value.coerceAtLeast(0.25f),
                                    eyeYOffsetRatio = combinedEyeY,
                                    eyeXOffsetRatio = combinedEyeX,
                                    eyeStrokeScale = bodyScaleBase
                                )
                            } else {
                                drawPillEyes(
                                    eyeWidthRatio = 0.12f * bodyScaleBase,
                                    eyeHeightRatio = 0.26f * bodyScaleBase,
                                    eyeYOffsetRatio = combinedEyeY,
                                    eyeXOffsetRatio = combinedEyeX,
                                    gapRatio = 0.11f * bodyScaleBase,
                                    eyeOpenness = blinkAnim.value
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun buildAvatarPath(shape: BotAvatarShape, width: Float, height: Float): Path {
    val w = width
    val h = height
    return Path().apply {
        when (shape) {
            BotAvatarShape.CIRCLE -> {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        left = w * 0.06f,
                        top = h * 0.06f,
                        right = w * 0.94f,
                        bottom = h * 0.94f
                    )
                )
            }

            BotAvatarShape.ROUNDED_SQUARE -> {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = w * 0.08f,
                        top = h * 0.08f,
                        right = w * 0.92f,
                        bottom = h * 0.92f,
                        cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
                    )
                )
            }

            BotAvatarShape.BEAN -> {
                moveTo(w * 0.50f, h * 0.08f)
                cubicTo(w * 0.78f, h * 0.08f, w * 0.90f, h * 0.28f, w * 0.84f, h * 0.54f)
                cubicTo(w * 0.80f, h * 0.78f, w * 0.68f, h * 0.94f, w * 0.44f, h * 0.92f)
                cubicTo(w * 0.18f, h * 0.90f, w * 0.10f, h * 0.68f, w * 0.16f, h * 0.44f)
                cubicTo(w * 0.20f, h * 0.22f, w * 0.28f, h * 0.08f, w * 0.50f, h * 0.08f)
                close()
            }

            BotAvatarShape.CAPSULE -> {
                moveTo(w * 0.12f, h * 0.36f)
                cubicTo(w * 0.12f, h * 0.16f, w * 0.34f, h * 0.10f, w * 0.52f, h * 0.18f)
                cubicTo(w * 0.70f, h * 0.10f, w * 0.90f, h * 0.18f, w * 0.90f, h * 0.42f)
                cubicTo(w * 0.90f, h * 0.68f, w * 0.74f, h * 0.88f, w * 0.50f, h * 0.86f)
                cubicTo(w * 0.24f, h * 0.86f, w * 0.12f, h * 0.62f, w * 0.12f, h * 0.36f)
                close()
            }

            BotAvatarShape.CLOUD -> {
                moveTo(w * 0.26f, h * 0.82f)
                cubicTo(w * 0.08f, h * 0.82f, w * 0.06f, h * 0.56f, w * 0.20f, h * 0.46f)
                cubicTo(w * 0.22f, h * 0.18f, w * 0.48f, h * 0.10f, w * 0.62f, h * 0.26f)
                cubicTo(w * 0.78f, h * 0.16f, w * 0.94f, h * 0.34f, w * 0.88f, h * 0.56f)
                cubicTo(w * 0.96f, h * 0.72f, w * 0.86f, h * 0.84f, w * 0.68f, h * 0.84f)
                lineTo(w * 0.26f, h * 0.82f)
                close()
            }

            BotAvatarShape.DROPLET -> {
                moveTo(w * 0.50f, h * 0.06f)
                cubicTo(w * 0.50f, h * 0.06f, w * 0.14f, h * 0.42f, w * 0.14f, h * 0.64f)
                cubicTo(w * 0.14f, h * 0.84f, w * 0.30f, h * 0.94f, w * 0.50f, h * 0.94f)
                cubicTo(w * 0.70f, h * 0.94f, w * 0.86f, h * 0.84f, w * 0.86f, h * 0.64f)
                cubicTo(w * 0.86f, h * 0.42f, w * 0.50f, h * 0.06f, w * 0.50f, h * 0.06f)
                close()
            }

            BotAvatarShape.TRIANGLE -> {
                moveTo(w * 0.50f, h * 0.08f)
                cubicTo(w * 0.62f, h * 0.08f, w * 0.84f, h * 0.50f, w * 0.90f, h * 0.70f)
                cubicTo(w * 0.96f, h * 0.86f, w * 0.82f, h * 0.92f, w * 0.50f, h * 0.92f)
                cubicTo(w * 0.18f, h * 0.92f, w * 0.04f, h * 0.86f, w * 0.10f, h * 0.70f)
                cubicTo(w * 0.16f, h * 0.50f, w * 0.38f, h * 0.08f, w * 0.50f, h * 0.08f)
                close()
            }

            BotAvatarShape.GHOST -> {
                moveTo(w * 0.50f, h * 0.08f)
                cubicTo(w * 0.78f, h * 0.08f, w * 0.90f, h * 0.28f, w * 0.88f, h * 0.56f)
                lineTo(w * 0.88f, h * 0.78f)
                cubicTo(w * 0.88f, h * 0.90f, w * 0.76f, h * 0.92f, w * 0.66f, h * 0.84f)
                cubicTo(w * 0.58f, h * 0.92f, w * 0.42f, h * 0.92f, w * 0.34f, h * 0.84f)
                cubicTo(w * 0.24f, h * 0.92f, w * 0.12f, h * 0.90f, w * 0.12f, h * 0.78f)
                lineTo(w * 0.12f, h * 0.56f)
                cubicTo(w * 0.10f, h * 0.28f, w * 0.22f, h * 0.08f, w * 0.50f, h * 0.08f)
                close()
            }

            BotAvatarShape.FLOWER -> {
                val cx = w / 2f
                val cy = h / 2f
                val outerR = w * 0.44f
                val innerR = w * 0.33f
                val lobes = 5
                val step = (Math.PI * 2.0 / (lobes * 2)).toFloat()
                for (i in 0 until lobes * 2) {
                    val angle = i * step - (Math.PI / 2.0).toFloat()
                    val r = if (i % 2 == 0) outerR else innerR
                    val x = cx + cos(angle) * r
                    val y = cy + sin(angle) * r
                    if (i == 0) {
                        moveTo(x, y)
                    } else {
                        val prevAngle = (i - 1) * step - (Math.PI / 2.0).toFloat()
                        val midAngle = (prevAngle + angle) / 2f
                        val ctrlR = outerR * 1.05f
                        quadraticTo(
                            cx + cos(midAngle) * ctrlR,
                            cy + sin(midAngle) * ctrlR,
                            x,
                            y
                        )
                    }
                }
                close()
            }

            BotAvatarShape.BLOB -> {
                moveTo(w * 0.50f, h * 0.08f)
                cubicTo(w * 0.72f, h * 0.08f, w * 0.92f, h * 0.26f, w * 0.90f, h * 0.50f)
                cubicTo(w * 0.94f, h * 0.74f, w * 0.78f, h * 0.92f, w * 0.50f, h * 0.90f)
                cubicTo(w * 0.22f, h * 0.92f, w * 0.08f, h * 0.72f, w * 0.11f, h * 0.48f)
                cubicTo(w * 0.09f, h * 0.24f, w * 0.28f, h * 0.08f, w * 0.50f, h * 0.08f)
                close()
            }

            BotAvatarShape.BELL -> {
                moveTo(w * 0.50f, h * 0.10f)
                cubicTo(w * 0.28f, h * 0.10f, w * 0.20f, h * 0.30f, w * 0.14f, h * 0.54f)
                cubicTo(w * 0.08f, h * 0.78f, w * 0.12f, h * 0.90f, w * 0.30f, h * 0.90f)
                lineTo(w * 0.70f, h * 0.90f)
                cubicTo(w * 0.88f, h * 0.90f, w * 0.92f, h * 0.78f, w * 0.86f, h * 0.54f)
                cubicTo(w * 0.80f, h * 0.30f, w * 0.72f, h * 0.10f, w * 0.50f, h * 0.10f)
                close()
            }

            BotAvatarShape.STAR -> {
                val cx = w / 2f
                val cy = h / 2f
                val outerR = w * 0.46f
                val innerR = w * 0.30f
                val points = 6
                val step = (Math.PI * 2.0 / (points * 2)).toFloat()
                for (i in 0 until points * 2) {
                    val angle = i * step - (Math.PI / 2.0).toFloat()
                    val r = if (i % 2 == 0) outerR else innerR
                    val nextAngle = (i + 1) * step - (Math.PI / 2.0).toFloat()
                    val midAngle = (angle + nextAngle) / 2f
                    val x = cx + cos(angle) * r
                    val y = cy + sin(angle) * r
                    if (i == 0) {
                        moveTo(x, y)
                    }
                    val nextR = if ((i + 1) % 2 == 0) outerR else innerR
                    val nx = cx + cos(nextAngle) * nextR
                    val ny = cy + sin(nextAngle) * nextR
                    quadraticTo(
                        cx + cos(midAngle) * ((outerR + innerR) * 0.54f),
                        cy + sin(midAngle) * ((outerR + innerR) * 0.54f),
                        nx,
                        ny
                    )
                }
                close()
            }

            BotAvatarShape.HEXAGON -> {
                val cx = w / 2f
                val cy = h / 2f
                val r = w * 0.44f
                val sides = 6
                val step = (Math.PI * 2.0 / sides).toFloat()
                val pts = (0 until sides).map { i ->
                    val a = i * step - (Math.PI / 6.0).toFloat()
                    Offset(cx + cos(a) * r, cy + sin(a) * r)
                }
                val startMid = Offset(
                    (pts.last().x + pts.first().x) / 2f,
                    (pts.last().y + pts.first().y) / 2f
                )
                moveTo(startMid.x, startMid.y)
                for (i in pts.indices) {
                    val curr = pts[i]
                    val next = pts[(i + 1) % pts.size]
                    val midX = (curr.x + next.x) / 2f
                    val midY = (curr.y + next.y) / 2f
                    quadraticTo(curr.x, curr.y, midX, midY)
                }
                close()
            }

            BotAvatarShape.GROUP_CLUSTER -> Unit
        }
    }
}

private fun DrawScope.drawPillEyes(
    eyeWidthRatio: Float,
    eyeHeightRatio: Float,
    eyeYOffsetRatio: Float,
    eyeXOffsetRatio: Float = 0f,
    gapRatio: Float = 0.13f,
    eyeOpenness: Float = 1f
) {
    val w = size.width
    val h = size.height
    val eyeW = w * eyeWidthRatio
    val fullEyeH = h * eyeHeightRatio
    val eyeH = (fullEyeH * eyeOpenness).coerceAtLeast(eyeW * 0.28f)
    val gap = w * gapRatio
    val centerY = h / 2f + h * eyeYOffsetRatio
    val topY = centerY - eyeH / 2f
    val centerX = w / 2f + w * eyeXOffsetRatio
    val leftX = centerX - gap / 2f - eyeW
    val rightX = centerX + gap / 2f
    val r = eyeW / 2f

    drawRoundRect(
        color = SurfaceBase,
        topLeft = Offset(leftX, topY),
        size = Size(eyeW, eyeH),
        cornerRadius = CornerRadius(r, r)
    )
    drawRoundRect(
        color = SurfaceBase,
        topLeft = Offset(rightX, topY),
        size = Size(eyeW, eyeH),
        cornerRadius = CornerRadius(r, r)
    )
}

internal fun DrawScope.drawArchEyes(
    eyeWidthRatio: Float,
    eyeHeightRatio: Float,
    eyeYOffsetRatio: Float,
    eyeXOffsetRatio: Float = 0f,
    eyeScaleX: Float = 1f,
    eyeStrokeScale: Float = 1f
) {
    val w = size.width
    val h = size.height
    val eyeW = w * eyeWidthRatio * eyeScaleX
    val eyeH = h * eyeHeightRatio
    val centerY = h / 2f + h * eyeYOffsetRatio
    val strokeW = w * 0.088f * eyeStrokeScale * (0.45f + 0.55f * eyeScaleX)
    val gap = w * 0.058f * eyeScaleX
    val centerX = w / 2f + w * eyeXOffsetRatio

    val leftCenterX = centerX - gap / 2f - eyeW / 2f
    val rightCenterX = centerX + gap / 2f + eyeW / 2f

    val leftPath = Path().apply {
        moveTo(leftCenterX - eyeW * 0.36f, centerY + eyeH * 0.28f)
        quadraticTo(leftCenterX, centerY - eyeH * 0.72f, leftCenterX + eyeW * 0.36f, centerY + eyeH * 0.28f)
    }
    val rightPath = Path().apply {
        moveTo(rightCenterX - eyeW * 0.36f, centerY + eyeH * 0.28f)
        quadraticTo(rightCenterX, centerY - eyeH * 0.72f, rightCenterX + eyeW * 0.36f, centerY + eyeH * 0.28f)
    }
    val eyeStroke = Stroke(
        width = strokeW,
        cap = StrokeCap.Round
    )
    drawPath(path = leftPath, color = SurfaceBase, style = eyeStroke)
    drawPath(path = rightPath, color = SurfaceBase, style = eyeStroke)
}

@Composable
internal fun GroupClusterAvatar(
    size: Dp,
    style: BotAvatarStyle,
    animated: Boolean,
    isThinking: Boolean,
    externalReactionTrigger: Int,
    modifier: Modifier = Modifier
) {
    val primarySize = size * 0.58f
    val miniSize = size * 0.48f
    Box(
        modifier = modifier.size(width = size + 4.dp, height = size),
        contentAlignment = Alignment.TopCenter
    ) {
        BotAvatar(
            shape = BotAvatarShape.CIRCLE,
            accentHex = 0xFFFF3B4E,
            size = primarySize,
            style = style,
            animated = animated,
            isThinking = isThinking,
            externalReactionTrigger = externalReactionTrigger
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 1.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(miniSize)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.5.dp, SurfaceContainer, RoundedCornerShape(6.dp))
            ) {
                BotAvatar(
                    shape = BotAvatarShape.ROUNDED_SQUARE,
                    accentHex = 0xFFFF7A1A,
                    size = miniSize,
                    style = style,
                    animated = animated,
                    isThinking = isThinking,
                    externalReactionTrigger = externalReactionTrigger
                )
            }
            Box(
                modifier = Modifier
                    .offset(x = (-4).dp)
                    .size(miniSize)
                    .clip(CircleShape)
                    .background(SurfaceContainerHighest)
                    .border(1.5.dp, SurfaceContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+2",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun HeaderAvatarStack(
    isGroup: Boolean,
    shape: BotAvatarShape,
    accentHex: Long,
    modifier: Modifier = Modifier,
    style: BotAvatarStyle = BotAvatarStyle.PLUSH
) {
    if (!isGroup) {
        BotAvatar(
            shape = shape,
            accentHex = accentHex,
            size = 22.dp,
            style = style,
            animated = true,
            modifier = modifier
        )
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dots = listOf(
                PrimaryCrimson to CircleShape,
                BotOrange to RoundedCornerShape(5.dp),
                BotBlue to CircleShape,
                Color(0xFF10B981) to CircleShape
            )
            dots.forEachIndexed { idx, (color, dotShape) ->
                Box(
                    modifier = Modifier
                        .offset(x = (-6 * idx).dp)
                        .size(18.dp)
                        .clip(dotShape)
                        .background(color)
                        .border(1.5.dp, SurfaceContainer, dotShape)
                )
            }
        }
    }
}

@Composable
internal fun rememberCustomAvatarBitmap(path: String?): androidx.compose.runtime.State<ImageBitmap?> {
    val state = remember(path) {
        mutableStateOf(CustomAvatarStorage.getCachedBitmap(path))
    }
    LaunchedEffect(path) {
        if (!path.isNullOrBlank() && state.value == null) {
            state.value = CustomAvatarStorage.loadBitmap(path)
        } else if (path.isNullOrBlank()) {
            state.value = null
        }
    }
    return state
}

@Composable
internal fun CustomAvatarPhoto(
    bitmap: ImageBitmap,
    accentHex: Long,
    size: Dp,
    shape: BotAvatarShape,
    showSelectionRing: Boolean = false,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = Color(accentHex)
    val clipShape = when (shape) {
        BotAvatarShape.ROUNDED_SQUARE, BotAvatarShape.HEXAGON -> RoundedCornerShape(size * 0.28f)
        else -> CircleShape
    }
    val ringWidth = when {
        showSelectionRing -> 2.5.dp
        isThinking -> 2.dp
        else -> 1.5.dp
    }
    val ringColor = when {
        showSelectionRing || isThinking -> accent
        else -> accent.copy(alpha = 0.55f)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(clipShape)
            .background(SurfaceContainer)
            .border(ringWidth, ringColor, clipShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "Custom agent avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

