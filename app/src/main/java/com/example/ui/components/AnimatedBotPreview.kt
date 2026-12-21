package com.example.ui.components

import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.BotAvatarShape
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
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
 * 4. Alive idle loop with gentle bobbing, head tilt, and subtle eye parallax.
 */
@Composable
fun AnimatedBotPreview(
    shape: BotAvatarShape,
    accentHex: Long,
    triggerKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp
) {
    val fillColor = Color(accentHex)
    // Master timeline 0f -> 1f over ~980ms for phases 1..3
    val timeline = remember { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        timeline.snapTo(0f)
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 980,
                easing = LinearEasing
            )
        )
    }

    // Continuous alive idle motion (Phase 4)
    val idleTransition = rememberInfiniteTransition(label = "bot_idle")
    val idlePhase by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bot_idle_phase"
    )
    val tiltPhase by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bot_tilt_phase"
    )

    // Precompute normalized target path vertices (in 0..1 unit space) whenever shape changes
    val unitTargetPoints = remember(shape) {
        sampleUnitShapePoints(shape = shape, sampleCount = MORPH_SAMPLES)
    }
    val morphedPath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val t = timeline.value
        val boxMin = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        // Body nominal size leaves room inside the Canvas for idle bob & tilt without clipping
        val bodyBox = boxMin * 0.78f

        if (t < DOT_PHASE_END) {
            // Phase 1: Small pulsing droplet + 3 closely orbiting satellite dots coalescing inward
            val p = (t / DOT_PHASE_END).coerceIn(0f, 1f)
            val pulse = 0.105f - 0.032f * sin(p * PI.toFloat())
            val centerRadius = bodyBox * pulse * (0.85f + 0.30f * p * p)

            // Draw the 3 orbiting satellite dots swirling counter-clockwise & merging inward
            val envelope = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            val orbitSpecs = listOf(
                Triple(0.18f, 0.32f, 0.017f), // bottom-right tiny dot
                Triple(2.55f, 1.05f, 0.022f), // left / top-left dot
                Triple(4.45f, 1.80f, 0.014f)  // top-right / trailing dot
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

            // Center dot
            drawCircle(
                color = fillColor,
                radius = centerRadius,
                center = Offset(cx, cy)
            )
            return@Canvas
        }

        if (t < SPHERE_INFLATE_END) {
            // Phase 2: Pure solid featureless circle rapidly inflates (no eyes yet!)
            val p = ((t - DOT_PHASE_END) / (SPHERE_INFLATE_END - DOT_PHASE_END)).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(p)
            val radius = bodyBox * (0.115f + eased * 0.255f)
            drawCircle(
                color = fillColor,
                radius = radius,
                center = Offset(cx, cy)
            )
            return@Canvas
        }

        // Phase 3 (morph + eyes turning in from left) smoothly blends into Phase 4 (alive idle)
        val rawMorphP = ((t - SPHERE_INFLATE_END) / (MORPH_SETTLE_END - SPHERE_INFLATE_END))
            .coerceIn(0f, 1f)
        val shapeMorph = FastOutSlowInEasing.transform((rawMorphP * 1.18f).coerceIn(0f, 1f))
        val bodyScale = 0.74f + 0.26f * MorphOvershootEasing.transform(rawMorphP)

        // Blend idle motion gently in as Phase 3 completes so there is zero snap
        val idleWeight = ((rawMorphP - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val bobY = (-sin(idlePhase) * bodyBox * 0.055f) * idleWeight
        val tiltDeg = (sin(tiltPhase) * 9.5f + sin(idlePhase * 0.5f) * 3.0f) * idleWeight
        val idleEyeX = (sin(tiltPhase + 0.5f) * 0.048f) * idleWeight
        val idleEyeY = (-sin(idlePhase + 0.4f) * 0.036f) * idleWeight

        // Eyes rotate in from the far left edge, starting horizontally foreshortened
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

        translate(left = 0f, top = bobY) {
            rotate(degrees = tiltDeg, pivot = Offset(cx, cy)) {
                drawPath(path = morphedPath, color = fillColor)

                // Clip arch eyes inside the morphed silhouette so they wrap naturally during turn-in
                clipPath(path = morphedPath) {
                    val eyeRatioScale = drawSize / boxMin
                    drawArchEyes(
                        eyeWidthRatio = 0.23f * eyeRatioScale,
                        eyeHeightRatio = 0.165f * eyeRatioScale,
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
    // Sort by polar angle around center so vertex pairing with circle stays completely untwisted
    return rawPoints.sortedBy { pt -> atan2(pt.y - 0.5f, pt.x - 0.5f) }
}
