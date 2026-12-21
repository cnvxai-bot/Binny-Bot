package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BotAvatarShape
import com.example.ui.theme.BotBlue
import com.example.ui.theme.BotOrange
import com.example.ui.theme.PrimaryCrimson
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHighest

@Composable
fun BotAvatar(
    shape: BotAvatarShape,
    accentHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tiltInPicker: Boolean = false,
    showSelectionRing: Boolean = false,
    eyeStyleArch: Boolean = false
) {
    val fillColor = Color(accentHex)
    if (shape == BotAvatarShape.GROUP_CLUSTER) {
        GroupClusterAvatar(size = size, modifier = modifier)
        return
    }

    val angle = if (tiltInPicker) {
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

    Canvas(modifier = modifier.size(size)) {
        val scale = if (showSelectionRing) 0.78f else 0.92f
        val ringColor = fillColor
        rotate(degrees = angle) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val path = buildAvatarPath(shape = shape, width = w * scale, height = h * scale)
            path.translate(Offset(cx - (w * scale) / 2f, cy - (h * scale) / 2f))

            if (showSelectionRing) {
                val outerPath = buildAvatarPath(shape = shape, width = w * 0.94f, height = h * 0.94f)
                outerPath.translate(Offset(cx - (w * 0.94f) / 2f, cy - (h * 0.94f) / 2f))
                drawPath(
                    path = outerPath,
                    color = ringColor,
                    style = Stroke(width = w * 0.055f)
                )
            }

            drawPath(path = path, color = fillColor)

            val eyeYOffset = when (shape) {
                BotAvatarShape.DROPLET, BotAvatarShape.TRIANGLE -> 0.08f
                BotAvatarShape.BELL, BotAvatarShape.GHOST -> 0.05f
                BotAvatarShape.CLOUD -> 0.04f
                else -> 0.0f
            } * scale

            if (eyeStyleArch) {
                drawArchEyes(
                    eyeWidthRatio = 0.24f * scale,
                    eyeHeightRatio = 0.16f * scale,
                    eyeYOffsetRatio = eyeYOffset
                )
            } else {
                drawPillEyes(
                    eyeWidthRatio = 0.12f * scale,
                    eyeHeightRatio = 0.26f * scale,
                    eyeYOffsetRatio = eyeYOffset,
                    gapRatio = 0.11f * scale
                )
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
                    val x = cx + kotlin.math.cos(angle) * r
                    val y = cy + kotlin.math.sin(angle) * r
                    if (i == 0) {
                        moveTo(x, y)
                    } else {
                        val prevAngle = (i - 1) * step - (Math.PI / 2.0).toFloat()
                        val midAngle = (prevAngle + angle) / 2f
                        val ctrlR = outerR * 1.05f
                        quadraticTo(
                            cx + kotlin.math.cos(midAngle) * ctrlR,
                            cy + kotlin.math.sin(midAngle) * ctrlR,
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
                    val x = cx + kotlin.math.cos(angle) * r
                    val y = cy + kotlin.math.sin(angle) * r
                    if (i == 0) {
                        moveTo(x, y)
                    }
                    val nextR = if ((i + 1) % 2 == 0) outerR else innerR
                    val nx = cx + kotlin.math.cos(nextAngle) * nextR
                    val ny = cy + kotlin.math.sin(nextAngle) * nextR
                    quadraticTo(
                        cx + kotlin.math.cos(midAngle) * ((outerR + innerR) * 0.54f),
                        cy + kotlin.math.sin(midAngle) * ((outerR + innerR) * 0.54f),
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
                    Offset(cx + kotlin.math.cos(a) * r, cy + kotlin.math.sin(a) * r)
                }
                val startMid = Offset((pts.last().x + pts.first().x) / 2f, (pts.last().y + pts.first().y) / 2f)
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
    gapRatio: Float = 0.13f
) {
    val w = size.width
    val h = size.height
    val eyeW = w * eyeWidthRatio
    val eyeH = h * eyeHeightRatio
    val gap = w * gapRatio
    val topY = (h - eyeH) / 2f + h * eyeYOffsetRatio
    val leftX = w / 2f - gap / 2f - eyeW
    val rightX = w / 2f + gap / 2f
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
        cap = androidx.compose.ui.graphics.StrokeCap.Round
    )
    drawPath(path = leftPath, color = SurfaceBase, style = eyeStroke)
    drawPath(path = rightPath, color = SurfaceBase, style = eyeStroke)
}

@Composable
private fun GroupClusterAvatar(
    size: Dp,
    modifier: Modifier = Modifier
) {
    val primarySize = size * 0.58f
    val miniSize = size * 0.48f
    Box(
        modifier = modifier.size(width = size + 4.dp, height = size),
        contentAlignment = Alignment.TopCenter
    ) {
        // Top Crimson Grok mini avatar
        BotAvatar(
            shape = BotAvatarShape.CIRCLE,
            accentHex = 0xFFFF3B4E,
            size = primarySize
        )
        // Bottom row: Orange Chief + "+2" badge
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
                    size = miniSize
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
    modifier: Modifier = Modifier
) {
    if (!isGroup) {
        BotAvatar(
            shape = shape,
            accentHex = accentHex,
            size = 22.dp,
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
