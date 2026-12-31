package com.example.ui.components

import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MORPH_SAMPLES = 72
private const val DOT_PHASE_END = 0.56f
private const val SPHERE_INFLATE_END = 0.68f
private const val MORPH_SETTLE_END = 1.0f

private val MorphOvershootEasing = CubicBezierEasing(0.22f, 1.28f, 0.36f, 1.0f)

/**
 * Reproduces the 4-phase Grok Bot creation animation observed in the reference recording:
 * 1. Small pulsing center droplet with 3 tiny orbiting satellite dots that swirl in and coalesce.
 * 2. Pure featureless solid circle rapidly inflates (no eyes yet).
 * 3. Smooth vertex morph from circle into the target shape while clipped arch eyes turn in from
 *    the left edge with horizontal foreshortening (3D head-turn feel).
 * 4. Alive idle loop with gentle bobbing, head tilt, eye parallax, periodic blink,
 *    and interactive finger eye-tracking, squash-pop bounce, wiggle, and ripple burst.
 */
@Composable
fun AnimatedBotPreview(
    shape: BotAvatarShape,
    accentHex: Long,
    triggerKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    style: BotAvatarStyle = BotAvatarStyle.PLUSH,
    showAmbientGlow: Boolean = false,
    interactive: Boolean = true,
    isThinking: Boolean = false,
    customAvatarPath: String? = null,
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null
) {
    if (!customAvatarPath.isNullOrBlank()) {
        val loadedPhoto by rememberCustomAvatarBitmap(customAvatarPath)
        val photoBitmap = loadedPhoto
        if (photoBitmap != null) {
            CustomAvatarPhoto(
                bitmap = photoBitmap,
                accentHex = accentHex,
                size = size,
                shape = shape,
                showSelectionRing = true,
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
            animated = true,
            isThinking = isThinking,
            externalReactionTrigger = triggerKey,
            modifier = modifier
        )
        return
    }
    val fillColor = Color(accentHex)
    val workspaceHaptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val steadyPlushPx = remember(size, density) {
        with(density) { (size.toPx() * 0.78f * PlushAvatarCache.paddingRatio).coerceAtLeast(48f) }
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
    val scope = rememberCoroutineScope()
    val timeline = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(triggerKey, reducedMotion) {
        if (reducedMotion) {
            timeline.snapTo(1f)
            return@LaunchedEffect
        }
        timeline.snapTo(0f)
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 820,
                easing = LinearEasing
            )
        )
    }

    // Continuous alive idle motion (Phase 4)
    val idleTransition = if (!reducedMotion) rememberInfiniteTransition(label = "bot_idle") else null
    val idlePhase by if (idleTransition != null) {
        idleTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isThinking) 1800 else 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bot_idle_phase"
        )
    } else remember { mutableStateOf(0f) }
    val tiltPhase by if (idleTransition != null) {
        idleTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isThinking) 2500 else 4600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bot_tilt_phase"
        )
    } else remember { mutableStateOf(0f) }
    val auraPulse by if (idleTransition != null) {
        idleTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bot_preview_aura"
        )
    } else remember { mutableStateOf(0f) }

    // Natural periodic blink in Phase 4
    val blinkAnim = remember { Animatable(1f) }
    LaunchedEffect(shape, reducedMotion) {
        if (reducedMotion) {
            blinkAnim.snapTo(1f)
            return@LaunchedEffect
        }
        delay(2200L)
        while (true) {
            blinkAnim.animateTo(0.22f, animationSpec = tween(80))
            blinkAnim.animateTo(1f, animationSpec = tween(120))
            delay(3700L)
        }
    }

    // Interactive touch / drag / bounce states
    val pressScaleX = remember { Animatable(1f) }
    val pressScaleY = remember { Animatable(1f) }
    val wiggleDeg = remember { Animatable(0f) }
    val touchEyeX = remember { Animatable(0f) }
    val touchEyeY = remember { Animatable(0f) }
    val dragTiltDeg = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(1f) }
    var isHappyReacting by remember { mutableStateOf(false) }

    val interactionModifier = if (interactive) {
        Modifier.pointerInput(onTap, onLongPress, workspaceHaptics) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var maxTravel = 0f
                var didTriggerLongPress = false
                val radius = (this.size.width.coerceAtLeast(1)) / 2f

                workspaceHaptics.selectionTick()
                scope.launch { pressScaleX.animateTo(1.12f, spring(stiffness = Spring.StiffnessMedium)) }
                scope.launch { pressScaleY.animateTo(0.88f, spring(stiffness = Spring.StiffnessMedium)) }

                val dx0 = ((down.position.x - radius) / radius).coerceIn(-1f, 1f)
                val dy0 = ((down.position.y - radius) / radius).coerceIn(-1f, 1f)
                scope.launch { touchEyeX.snapTo(dx0 * 0.14f) }
                scope.launch { touchEyeY.snapTo(dy0 * 0.10f) }
                scope.launch { dragTiltDeg.snapTo(dx0 * 14f) }

                val holdJob = scope.launch {
                    delay(175L)
                    if (maxTravel < viewConfiguration.touchSlop * 2.2f) {
                        workspaceHaptics.holdPulse()
                        rippleProgress.snapTo(0.18f)
                        pressScaleX.animateTo(1.18f, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                    delay(220L)
                    if (maxTravel < viewConfiguration.touchSlop * 2.2f) {
                        didTriggerLongPress = true
                        workspaceHaptics.longPressConfirm()
                        launch {
                            pressScaleX.snapTo(0.84f)
                            pressScaleX.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            pressScaleY.snapTo(1.20f)
                            pressScaleY.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            wiggleDeg.snapTo(0f)
                            wiggleDeg.animateTo(16f, tween(70))
                            wiggleDeg.animateTo(-14f, tween(85))
                            wiggleDeg.animateTo(7f, tween(80))
                            wiggleDeg.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            rippleProgress.snapTo(0f)
                            rippleProgress.animateTo(1f, tween(520))
                        }
                        launch {
                            isHappyReacting = true
                            delay(950L)
                            isHappyReacting = false
                        }
                        onLongPress?.invoke()
                    }
                }

                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                    if (dist > maxTravel) maxTravel = dist
                    if (dist > viewConfiguration.touchSlop * 2.2f && holdJob.isActive) {
                        holdJob.cancel()
                    }

                    val nx = ((change.position.x - radius) / radius).coerceIn(-1f, 1f)
                    val ny = ((change.position.y - radius) / radius).coerceIn(-1f, 1f)
                    scope.launch { touchEyeX.snapTo(nx * 0.15f) }
                    scope.launch { touchEyeY.snapTo(ny * 0.11f) }
                    scope.launch { dragTiltDeg.snapTo(nx * 15f) }
                    if (change.pressed) change.consume()
                } while (event.changes.any { it.pressed })

                holdJob.cancel()

                scope.launch { touchEyeX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                scope.launch { touchEyeY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                scope.launch { dragTiltDeg.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }

                if (!didTriggerLongPress && maxTravel < viewConfiguration.touchSlop * 2.5f) {
                    workspaceHaptics.tap()
                    scope.launch {
                        launch {
                            pressScaleX.snapTo(0.86f)
                            pressScaleX.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            pressScaleY.snapTo(1.18f)
                            pressScaleY.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            wiggleDeg.snapTo(0f)
                            wiggleDeg.animateTo(14f, tween(70))
                            wiggleDeg.animateTo(-12f, tween(90))
                            wiggleDeg.animateTo(6f, tween(80))
                            wiggleDeg.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        launch {
                            rippleProgress.snapTo(0f)
                            rippleProgress.animateTo(1f, tween(520))
                        }
                        launch {
                            isHappyReacting = true
                            delay(850L)
                            isHappyReacting = false
                        }
                    }
                    onTap?.invoke()
                } else if (!didTriggerLongPress) {
                    scope.launch { pressScaleX.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                    scope.launch { pressScaleY.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                }
            }
        }
    } else {
        Modifier
    }

    val unitTargetPoints = remember(shape) {
        sampleUnitShapePoints(shape = shape, sampleCount = MORPH_SAMPLES)
    }
    val morphedPath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(size)
            .then(interactionModifier)
    ) {
        val t = timeline.value
        val boxMin = this.size.minDimension
        if (!boxMin.isFinite() || boxMin <= 0f) return@Canvas
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val bodyBox = boxMin * 0.78f

        if (style == BotAvatarStyle.PLUSH && showAmbientGlow && t >= DOT_PHASE_END) {
            val neonPulse = if (!reducedMotion) {
                (sin(idlePhase) * 0.5f + 0.5f)
            } else {
                0.55f
            }
            drawPlushAmbientGlow(
                accentHex = accentHex,
                center = Offset(cx, cy),
                glowRadius = boxMin * 0.98f,
                pulse = neonPulse,
                intensity = if (isThinking) 1.32f else 1.0f,
                showNeonRing = true
            )
        }

        if (isThinking) {
            val r = (boxMin * 0.38f) + auraPulse * (boxMin * 0.14f)
            drawCircle(
                color = fillColor.copy(alpha = (1f - auraPulse) * 0.42f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = (boxMin * 0.03f).coerceAtLeast(2f))
            )
        }

        val rp = rippleProgress.value
        if (rp < 0.99f) {
            val r = (boxMin * 0.34f) + rp * (boxMin * 0.16f)
            drawCircle(
                color = fillColor.copy(alpha = (1f - rp) * 0.58f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = (boxMin * 0.035f).coerceAtLeast(2f))
            )
        }

        if (t < DOT_PHASE_END) {
            val p = (t / DOT_PHASE_END).coerceIn(0f, 1f)
            val pulse = 0.105f - 0.032f * sin(p * PI.toFloat())
            val centerRadius = bodyBox * pulse * (0.85f + 0.30f * p * p)
            val envelope = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            val orbitSpecs = listOf(
                Triple(0.18f, 0.32f, 0.017f),
                Triple(2.55f, 1.05f, 0.022f),
                Triple(4.45f, 1.80f, 0.014f)
            )
            orbitSpecs.forEach { (startAngle, speedFactor, baseDotSize) ->
                val angle = startAngle - p * PI.toFloat() * 2.15f * speedFactor
                val dist = bodyBox * (0.065f + 0.088f * envelope)
                val dotRadius = bodyBox * baseDotSize * (0.35f + 0.85f * envelope)
                drawCircle(
                    color = fillColor,
                    radius = dotRadius,
                    center = Offset(
                        x = cx + cos(angle) * dist,
                        y = cy + sin(angle) * dist
                    )
                )
            }
            drawCircle(color = fillColor, radius = centerRadius, center = Offset(cx, cy))
            return@Canvas
        }

        if (t < SPHERE_INFLATE_END) {
            val p = ((t - DOT_PHASE_END) / (SPHERE_INFLATE_END - DOT_PHASE_END)).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(p)
            val radius = bodyBox * (0.115f + eased * 0.255f)
            drawCircle(color = fillColor, radius = radius, center = Offset(cx, cy))
            return@Canvas
        }

        val rawMorphP = ((t - SPHERE_INFLATE_END) / (MORPH_SETTLE_END - SPHERE_INFLATE_END))
            .coerceIn(0f, 1f)
        val shapeMorph = FastOutSlowInEasing.transform((rawMorphP * 1.18f).coerceIn(0f, 1f))
        val bodyScale = 0.74f + 0.26f * MorphOvershootEasing.transform(rawMorphP)

        val idleWeight = ((rawMorphP - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val bobY = (-sin(idlePhase) * bodyBox * 0.055f) * idleWeight
        val tiltDeg = (sin(tiltPhase) * 9.5f + sin(idlePhase * 0.5f) * 3.0f) * idleWeight +
            wiggleDeg.value + dragTiltDeg.value
        val idleEyeX = (sin(tiltPhase + 0.5f) * 0.048f) * idleWeight + touchEyeX.value
        val idleEyeY = (-sin(idlePhase + 0.4f) * 0.036f) * idleWeight + touchEyeY.value

        val eyeTurn = FastOutSlowInEasing.transform((rawMorphP / 0.85f).coerceIn(0f, 1f))
        val eyeEnterOffsetX = -0.34f * (1f - eyeTurn)
        val eyeScaleX = 0.28f + 0.72f * eyeTurn

        val drawSize = bodyBox * bodyScale
        val circleRadiusRatio = 0.46f

        morphedPath.reset()
        for (i in unitTargetPoints.indices) {
            val targetPt = unitTargetPoints[i]
            val dx = targetPt.x - 0.5f
            val dy = targetPt.y - 0.5f
            val angle = atan2(dy, dx)
            val circleX = 0.5f + cos(angle) * circleRadiusRatio
            val circleY = 0.5f + sin(angle) * circleRadiusRatio

            val lx = cx + ((circleX + (targetPt.x - circleX) * shapeMorph) - 0.5f) * drawSize
            val ly = cy + ((circleY + (targetPt.y - circleY) * shapeMorph) - 0.5f) * drawSize
            if (i == 0) {
                morphedPath.moveTo(lx, ly)
            } else {
                morphedPath.lineTo(lx, ly)
            }
        }
        morphedPath.close()

        val baseEyeYOffset = when (shape) {
            BotAvatarShape.DROPLET, BotAvatarShape.TRIANGLE -> 0.07f
            BotAvatarShape.BELL, BotAvatarShape.GHOST -> 0.04f
            BotAvatarShape.CLOUD -> 0.03f
            else -> 0.0f
        } * shapeMorph

        translate(left = touchEyeX.value * boxMin * 0.20f, top = bobY + touchEyeY.value * boxMin * 0.16f) {
            scale(scaleX = pressScaleX.value, scaleY = pressScaleY.value, pivot = Offset(cx, cy)) {
                rotate(degrees = tiltDeg, pivot = Offset(cx, cy)) {
                    val eyeRatioScale = drawSize / boxMin
                    if (style == BotAvatarStyle.PLUSH) {
                        val plushImage = cachedPlushBitmap
                        val plushAlpha = if (plushImage != null) {
                            ((rawMorphP - 0.12f) / 0.35f).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        if (plushAlpha < 0.99f) {
                            drawPath(path = morphedPath, color = fillColor.copy(alpha = 1f - plushAlpha * 0.45f))
                        }
                        if (plushImage != null && plushAlpha > 0.01f) {
                            val plushDrawSize = drawSize * PlushAvatarCache.paddingRatio
                            if (plushDrawSize.isFinite() && plushDrawSize > 0f) {
                                drawImage(
                                    image = plushImage,
                                    dstOffset = IntOffset(
                                        (cx - plushDrawSize / 2f).roundToInt(),
                                        (cy - plushDrawSize / 2f).roundToInt()
                                    ),
                                    dstSize = IntSize(
                                        plushDrawSize.roundToInt().coerceAtLeast(1),
                                        plushDrawSize.roundToInt().coerceAtLeast(1)
                                    ),
                                    alpha = plushAlpha
                                )
                            }
                        }

                        val (plushEyeBaseX, plushEyeBaseY, plushEyeTilt) = when (shape) {
                            BotAvatarShape.TRIANGLE, BotAvatarShape.DROPLET -> Triple(0.025f, -0.02f, -6f)
                            BotAvatarShape.ROUNDED_SQUARE -> Triple(0.065f, -0.13f, -8f)
                            BotAvatarShape.BELL, BotAvatarShape.GHOST -> Triple(0.045f, -0.07f, -8f)
                            BotAvatarShape.STAR, BotAvatarShape.FLOWER -> Triple(0.04f, -0.09f, -8f)
                            else -> Triple(0.088f, -0.145f, -12f)
                        }
                        val plushEyeX = (plushEyeBaseX * shapeMorph + eyeEnterOffsetX + idleEyeX) * eyeRatioScale
                        val plushEyeY = (plushEyeBaseY * shapeMorph + idleEyeY) * eyeRatioScale

                        clipPath(path = morphedPath) {
                            if (isHappyReacting) {
                                drawPlushArchEyes(
                                    eyeWidthRatio = 0.21f * eyeRatioScale,
                                    eyeHeightRatio = 0.15f * eyeRatioScale * blinkAnim.value.coerceAtLeast(0.28f),
                                    eyeYOffsetRatio = plushEyeY,
                                    eyeXOffsetRatio = plushEyeX,
                                    eyeScaleX = eyeScaleX,
                                    eyeStrokeScale = eyeRatioScale,
                                    tiltDegrees = plushEyeTilt,
                                    accentHex = accentHex
                                )
                            } else {
                                drawPlushCreamEyes(
                                    eyeWidthRatio = 0.088f * eyeRatioScale * (0.45f + 0.55f * eyeScaleX),
                                    eyeHeightRatio = 0.205f * eyeRatioScale,
                                    eyeYOffsetRatio = plushEyeY,
                                    eyeXOffsetRatio = plushEyeX,
                                    gapRatio = 0.092f * eyeRatioScale * eyeScaleX,
                                    eyeOpenness = blinkAnim.value,
                                    tiltDegrees = plushEyeTilt,
                                    accentHex = accentHex
                                )
                            }
                        }
                    } else {
                        drawPath(path = morphedPath, color = fillColor)

                        clipPath(path = morphedPath) {
                            drawArchEyes(
                                eyeWidthRatio = 0.23f * eyeRatioScale,
                                eyeHeightRatio = 0.165f * eyeRatioScale * blinkAnim.value,
                                eyeYOffsetRatio = (baseEyeYOffset + idleEyeY) * eyeRatioScale,
                                eyeXOffsetRatio = (eyeEnterOffsetX + idleEyeX) * eyeRatioScale,
                                eyeScaleX = eyeScaleX,
                                eyeStrokeScale = eyeRatioScale
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun sampleUnitShapePoints(
    shape: BotAvatarShape,
    sampleCount: Int
): List<Offset> {
    val unitPath = buildAvatarPath(shape = shape, width = 100f, height = 100f).asAndroidPath()
    val measure = PathMeasure(unitPath, true)
    val length = measure.length
    if (length <= 0f) {
        return List(sampleCount) { i ->
            val a = (2.0 * PI * i / sampleCount).toFloat()
            Offset(0.5f + cos(a) * 0.45f, 0.5f + sin(a) * 0.45f)
        }
    }
    val pos = FloatArray(2)
    val rawPoints = ArrayList<Offset>(sampleCount)
    for (i in 0 until sampleCount) {
        val dist = length * i / sampleCount
        measure.getPosTan(dist, pos, null)
        rawPoints.add(Offset(pos[0] / 100f, pos[1] / 100f))
    }
    return rawPoints.sortedBy { pt -> atan2(pt.y - 0.5f, pt.x - 0.5f) }
}
