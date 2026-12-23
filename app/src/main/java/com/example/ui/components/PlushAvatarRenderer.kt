package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import com.example.domain.model.BotAvatarShape
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val PLUSH_PADDING_RATIO = 1.26f

private data class PlushBitmapKey(
    val shape: BotAvatarShape,
    val accentHex: Long,
    val bucketPx: Int
)

/**
 * Generates and caches tactile 3D furry "Plush" pom-pom avatar bodies at bucketed pixel sizes.
 * Rendering fur strands into an offscreen cached bitmap keeps Compose animations (breathing,
 * blinking, tilting, and finger eye-tracking) running smoothly at 60fps across pickers & lists.
 */
object PlushAvatarCache {

    private val cache = object : LruCache<PlushBitmapKey, ImageBitmap>(140) {}
    private val renderLock = Any()

    fun resolveBucketPx(targetBodyPx: Float): Int {
        val safeTargetPx = if (targetBodyPx.isFinite()) targetBodyPx else 112f
        return when {
            safeTargetPx <= 115f -> 112
            safeTargetPx <= 220f -> 208
            else -> 360
        }
    }

    fun getCachedPlushBody(
        shape: BotAvatarShape,
        accentHex: Long,
        targetBodyPx: Float
    ): ImageBitmap? {
        val bucketPx = resolveBucketPx(targetBodyPx)
        val effectiveShape = if (shape == BotAvatarShape.GROUP_CLUSTER) {
            BotAvatarShape.CIRCLE
        } else {
            shape
        }
        val key = PlushBitmapKey(shape = effectiveShape, accentHex = accentHex, bucketPx = bucketPx)
        return cache.get(key)
    }

    fun prewarmPlushBody(
        shape: BotAvatarShape,
        accentHex: Long,
        targetBodyPx: Float
    ): ImageBitmap = getOrCreatePlushBody(
        shape = shape,
        accentHex = accentHex,
        targetBodyPx = targetBodyPx
    )

    fun getOrCreatePlushBody(
        shape: BotAvatarShape,
        accentHex: Long,
        targetBodyPx: Float
    ): ImageBitmap {
        val bucketPx = resolveBucketPx(targetBodyPx)
        val effectiveShape = if (shape == BotAvatarShape.GROUP_CLUSTER) {
            BotAvatarShape.CIRCLE
        } else {
            shape
        }
        val key = PlushBitmapKey(shape = effectiveShape, accentHex = accentHex, bucketPx = bucketPx)
        cache.get(key)?.let { return it }

        synchronized(renderLock) {
            cache.get(key)?.let { return it }
            val generated = renderPlushBodyBitmap(
                shape = effectiveShape,
                accentHex = accentHex,
                bitmapSize = bucketPx
            )
            cache.put(key, generated)
            return generated
        }
    }

    /** Exposed for deterministic unit/Robolectric tests without leaking Compose runtime assumptions. */
    internal fun renderPlushBodyBitmap(
        shape: BotAvatarShape,
        accentHex: Long,
        bitmapSize: Int
    ): ImageBitmap {
        val size = bitmapSize.coerceAtLeast(48)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)

        val coreSize = size / PLUSH_PADDING_RATIO
        val offset = (size - coreSize) / 2f
        val cx = size / 2f
        val cy = size / 2f

        val effectiveShape = if (shape == BotAvatarShape.GROUP_CLUSTER) {
            BotAvatarShape.CIRCLE
        } else {
            shape
        }
        val coreComposePath = buildAvatarPath(shape = effectiveShape, width = coreSize, height = coreSize)
        val coreAndroidPath = AndroidPath(coreComposePath.asAndroidPath()).apply {
            offset(offset, offset)
        }

        val baseColor = Color(accentHex)
        val brightTint = blendArgb(baseColor, Color.White, 0.36f)
        val midTint = blendArgb(baseColor, Color.White, 0.12f)
        val baseArgb = baseColor.toArgb()
        val deepShadow = blendArgb(baseColor, Color(0xFF140D0B), 0.52f)
        val undercoatArgb = blendArgb(baseColor, Color(0xFF0E0908), 0.62f)
        val softEdgeGlow = blendArgb(baseColor, Color.White, 0.46f)

        val bounds = RectF()
        coreAndroidPath.computeBounds(bounds, true)
        if (bounds.width() <= 0f || bounds.height() <= 0f) {
            coreAndroidPath.reset()
            coreAndroidPath.set(
                buildAvatarPath(shape = BotAvatarShape.CIRCLE, width = coreSize, height = coreSize).asAndroidPath()
            )
            coreAndroidPath.offset(offset, offset)
            coreAndroidPath.computeBounds(bounds, true)
        }
        val rawRadius = maxOf(bounds.width(), bounds.height()) * 0.55f
        val radius = rawRadius.takeIf { it.isFinite() && it > 0f } ?: (coreSize * 0.44f).coerceAtLeast(1f)

        val seed = shape.ordinal * 4999 + (accentHex xor (accentHex ushr 32)).toInt()
        val rng = Random(seed)

        // 1. Soft feathered under-aura fur fringe so silhouette reads organic & fluffy
        val fringePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val pathMeasure = PathMeasure(coreAndroidPath, true)
        val pathLen = pathMeasure.length
        val pos = FloatArray(2)
        val tan = FloatArray(2)

        // Soft outer down halo
        val fringeSamples = (size * 0.95f).toInt().coerceIn(90, 260)
        if (pathLen > 0f) {
            for (i in 0 until fringeSamples) {
                val dist = pathLen * (i.toFloat() / fringeSamples)
                pathMeasure.getPosTan(dist, pos, tan)
                // Outward normal: assuming clockwise-ish contour, also verify against centroid
                var nx = tan[1]
                var ny = -tan[0]
                val toCenterX = pos[0] - cx
                val toCenterY = pos[1] - cy
                if (nx * toCenterX + ny * toCenterY < 0f) {
                    nx = -nx
                    ny = -ny
                }
                val nLen = hypot(nx, ny).coerceAtLeast(1e-4f)
                nx /= nLen
                ny /= nLen

                val baseAngle = atan2(ny, nx)
                val jitter = (rng.nextFloat() - 0.5f) * 0.72f
                val angle = baseAngle + jitter

                // Upper-left lighting factor (light comes from top-left ~ -125 deg)
                val lit = ((cos(angle + 2.15f) + 1f) * 0.5f).coerceIn(0f, 1f)
                val hairLen = coreSize * (0.042f + rng.nextFloat() * 0.068f)
                val startInset = coreSize * (0.015f + rng.nextFloat() * 0.03f)

                val sx = pos[0] - cos(angle) * startInset
                val sy = pos[1] - sin(angle) * startInset
                val ex = pos[0] + cos(angle) * hairLen
                val ey = pos[1] + sin(angle) * hairLen

                fringePaint.color = when {
                    lit > 0.68f -> withAlpha(softEdgeGlow, (72 + rng.nextInt(70)))
                    lit < 0.28f -> withAlpha(deepShadow, (95 + rng.nextInt(80)))
                    else -> withAlpha(baseArgb, (95 + rng.nextInt(85)))
                }
                fringePaint.strokeWidth = (size * (0.0055f + rng.nextFloat() * 0.0065f)).coerceAtLeast(0.8f)
                canvas.drawLine(sx, sy, ex, ey, fringePaint)
            }
        }

        // 2. Volumetric 3D sphere/shape fill with upper-left highlight & plush shadow base
        val lightCx = cx - coreSize * 0.14f
        val lightCy = cy - coreSize * 0.17f
        val bodyGradientRadius = (radius * 1.15f).coerceAtLeast(1f)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                lightCx,
                lightCy,
                bodyGradientRadius,
                intArrayOf(brightTint, midTint, baseArgb, deepShadow),
                floatArrayOf(0f, 0.34f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(coreAndroidPath, bodyPaint)

        // 3. Multi-layered interior fur wisps clipped inside core + slight soft rim
        canvas.save()
        canvas.clipPath(coreAndroidPath)

        val wispCount = (size * 1.9f).toInt().coerceIn(140, 540)
        val wispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        for (i in 0 until wispCount) {
            val px = bounds.left + rng.nextFloat() * bounds.width()
            val py = bounds.top + rng.nextFloat() * bounds.height()
            val dx = px - cx
            val dy = py - cy
            val radialDist = hypot(dx, dy).coerceAtLeast(1f)
            val normDist = (radialDist / (coreSize * 0.5f)).coerceIn(0f, 1.2f)

            // Fur flows organically outward from face/top-center with micro-swirl
            val baseFlowAngle = atan2(dy + coreSize * 0.06f, dx - coreSize * 0.04f)
            val hairAngle = baseFlowAngle + (rng.nextFloat() - 0.5f) * 0.85f
            val hairLen = coreSize * (0.045f + rng.nextFloat() * 0.065f)

            // Shading based on distance from top-left highlight spot
            val lightDist = hypot(px - lightCx, py - lightCy) / radius
            val isUndercoat = rng.nextFloat() < 0.36f
            val isHighlight = !isUndercoat && lightDist < 0.72f && rng.nextFloat() < 0.58f

            wispPaint.color = when {
                isUndercoat -> withAlpha(undercoatArgb, 60 + rng.nextInt(70))
                isHighlight -> withAlpha(brightTint, 85 + rng.nextInt(95))
                normDist > 0.75f -> withAlpha(deepShadow, 75 + rng.nextInt(80))
                else -> withAlpha(midTint, 70 + rng.nextInt(75))
            }
            wispPaint.strokeWidth = (size * (0.0045f + rng.nextFloat() * 0.0055f)).coerceAtLeast(0.75f)

            val hx = cos(hairAngle) * hairLen * 0.5f
            val hy = sin(hairAngle) * hairLen * 0.5f
            canvas.drawLine(px - hx, py - hy, px + hx, py + hy, wispPaint)
        }

        // Soft velvet specular sheen near top-left crown
        val sheenRadius = (coreSize * 0.42f).coerceAtLeast(1f)
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx - coreSize * 0.16f,
                cy - coreSize * 0.22f,
                sheenRadius,
                intArrayOf(
                    withAlpha(Color.White.toArgb(), 52),
                    withAlpha(brightTint, 18),
                    withAlpha(baseArgb, 0)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx - coreSize * 0.16f, cy - coreSize * 0.22f, sheenRadius, sheenPaint)
        canvas.restore()

        // 4. Crisp wispy topcoat edge hairs over the boundary for plush pom-pom softness
        if (pathLen > 0f) {
            val edgeTufts = (size * 1.15f).toInt().coerceIn(100, 340)
            for (i in 0 until edgeTufts) {
                val dist = pathLen * (i.toFloat() / edgeTufts) + (rng.nextFloat() - 0.5f) * (pathLen / edgeTufts)
                pathMeasure.getPosTan(((dist % pathLen) + pathLen) % pathLen, pos, tan)
                var nx = tan[1]
                var ny = -tan[0]
                if (nx * (pos[0] - cx) + ny * (pos[1] - cy) < 0f) {
                    nx = -nx
                    ny = -ny
                }
                val nLen = hypot(nx, ny).coerceAtLeast(1e-4f)
                nx /= nLen
                ny /= nLen

                val baseAngle = atan2(ny, nx)
                val angle = baseAngle + (rng.nextFloat() - 0.5f) * 0.58f
                val lit = ((cos(angle + 2.15f) + 1f) * 0.5f).coerceIn(0f, 1f)

                val inward = coreSize * (0.025f + rng.nextFloat() * 0.035f)
                val outward = coreSize * (0.028f + rng.nextFloat() * 0.056f)

                val sx = pos[0] - cos(angle) * inward
                val sy = pos[1] - sin(angle) * inward
                val ex = pos[0] + cos(angle) * outward
                val ey = pos[1] + sin(angle) * outward

                fringePaint.color = when {
                    lit > 0.65f -> withAlpha(softEdgeGlow, 95 + rng.nextInt(90))
                    lit > 0.35f -> withAlpha(midTint, 90 + rng.nextInt(95))
                    else -> withAlpha(deepShadow, 85 + rng.nextInt(90))
                }
                fringePaint.strokeWidth = (size * (0.0042f + rng.nextFloat() * 0.0048f)).coerceAtLeast(0.7f)
                canvas.drawLine(sx, sy, ex, ey, fringePaint)
            }
        }

        // 5. Fine subtle velvet rim light at very top edge
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.012f).coerceAtLeast(1f)
            val rimBottom = if (bounds.bottom > bounds.top) bounds.bottom else bounds.top + 1f
            shader = LinearGradient(
                cx,
                bounds.top,
                cx,
                rimBottom,
                intArrayOf(
                    withAlpha(Color.White.toArgb(), 38),
                    withAlpha(baseArgb, 0)
                ),
                floatArrayOf(0f, 0.45f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(coreAndroidPath, rimPaint)

        return bitmap.asImageBitmap()
    }

    internal const val paddingRatio: Float = PLUSH_PADDING_RATIO
}

internal fun DrawScope.drawPlushAmbientGlow(
    accentHex: Long,
    center: Offset = Offset(size.width / 2f, size.height / 2f),
    glowRadius: Float = size.minDimension * 0.72f
) {
    if (!glowRadius.isFinite() || glowRadius <= 0f) return
    val accent = Color(accentHex)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to accent.copy(alpha = 0.34f),
                0.38f to accent.copy(alpha = 0.16f),
                0.72f to accent.copy(alpha = 0.05f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = glowRadius
        ),
        radius = glowRadius,
        center = center
    )
}

internal fun DrawScope.drawPlushCreamEyes(
    eyeWidthRatio: Float,
    eyeHeightRatio: Float,
    eyeYOffsetRatio: Float,
    eyeXOffsetRatio: Float = 0f,
    gapRatio: Float = 0.105f,
    eyeOpenness: Float = 1f,
    tiltDegrees: Float = -12f,
    accentHex: Long = 0xFFFF3B30
) {
    val w = size.width
    val h = size.height
    val eyeW = (w * eyeWidthRatio).coerceAtLeast(1.4f)
    val fullEyeH = (h * eyeHeightRatio).coerceAtLeast(2.2f)
    val eyeH = (fullEyeH * eyeOpenness).coerceAtLeast(eyeW * 0.32f)
    val gap = w * gapRatio
    val centerY = h / 2f + h * eyeYOffsetRatio
    val centerX = w / 2f + w * eyeXOffsetRatio
    val topY = centerY - eyeH / 2f
    val leftX = centerX - gap / 2f - eyeW
    val rightX = centerX + gap / 2f
    val corner = eyeW / 2f

    val shadowColor = Color(blendArgb(Color(accentHex), Color(0xFF0A0504), 0.78f)).copy(alpha = 0.62f)
    val creamTop = Color(0xFFF6EFE4)
    val creamMid = Color(0xFFEBE0D0)
    val creamBottom = Color(0xFFCFC1AE)

    val eyeBrush = Brush.verticalGradient(
        colors = listOf(creamTop, creamMid, creamBottom),
        startY = topY,
        endY = topY + eyeH
    )

    rotate(degrees = tiltDegrees, pivot = Offset(centerX, centerY)) {
        // Recessed shadow in the plush fur under each cream pill
        val shadowOffset = Offset(-eyeW * 0.18f, eyeW * 0.22f)
        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(leftX + shadowOffset.x, topY + shadowOffset.y),
            size = Size(eyeW * 1.14f, eyeH * 1.06f),
            cornerRadius = CornerRadius(corner * 1.1f, corner * 1.1f)
        )
        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(rightX + shadowOffset.x, topY + shadowOffset.y),
            size = Size(eyeW * 1.14f, eyeH * 1.06f),
            cornerRadius = CornerRadius(corner * 1.1f, corner * 1.1f)
        )

        // Cream 3D pills
        drawRoundRect(
            brush = eyeBrush,
            topLeft = Offset(leftX, topY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            brush = eyeBrush,
            topLeft = Offset(rightX, topY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Subtle highlight sheen on upper edge of each pill
        if (eyeH > 4f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.42f),
                topLeft = Offset(leftX + eyeW * 0.20f, topY + eyeH * 0.08f),
                size = Size(eyeW * 0.45f, eyeH * 0.26f),
                cornerRadius = CornerRadius(corner * 0.5f, corner * 0.5f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.42f),
                topLeft = Offset(rightX + eyeW * 0.20f, topY + eyeH * 0.08f),
                size = Size(eyeW * 0.45f, eyeH * 0.26f),
                cornerRadius = CornerRadius(corner * 0.5f, corner * 0.5f)
            )
        }
    }
}

internal fun DrawScope.drawPlushArchEyes(
    eyeWidthRatio: Float,
    eyeHeightRatio: Float,
    eyeYOffsetRatio: Float,
    eyeXOffsetRatio: Float = 0f,
    eyeScaleX: Float = 1f,
    eyeStrokeScale: Float = 1f,
    tiltDegrees: Float = -10f,
    accentHex: Long = 0xFFFF3B30
) {
    val w = size.width
    val h = size.height
    val eyeW = w * eyeWidthRatio * eyeScaleX
    val eyeH = h * eyeHeightRatio
    val centerY = h / 2f + h * eyeYOffsetRatio
    val strokeW = (w * 0.078f * eyeStrokeScale * (0.45f + 0.55f * eyeScaleX)).coerceAtLeast(1.4f)
    val gap = w * 0.055f * eyeScaleX
    val centerX = w / 2f + w * eyeXOffsetRatio

    val leftCenterX = centerX - gap / 2f - eyeW / 2f
    val rightCenterX = centerX + gap / 2f + eyeW / 2f

    val leftPath = Path().apply {
        moveTo(leftCenterX - eyeW * 0.35f, centerY + eyeH * 0.28f)
        quadraticTo(leftCenterX, centerY - eyeH * 0.72f, leftCenterX + eyeW * 0.35f, centerY + eyeH * 0.28f)
    }
    val rightPath = Path().apply {
        moveTo(rightCenterX - eyeW * 0.35f, centerY + eyeH * 0.28f)
        quadraticTo(rightCenterX, centerY - eyeH * 0.72f, rightCenterX + eyeW * 0.35f, centerY + eyeH * 0.28f)
    }
    val shadowColor = Color(blendArgb(Color(accentHex), Color(0xFF0A0504), 0.78f)).copy(alpha = 0.52f)
    val creamColor = Color(0xFFF3EADC)

    rotate(degrees = tiltDegrees, pivot = Offset(centerX, centerY)) {
        drawPath(
            path = leftPath,
            color = shadowColor,
            style = Stroke(width = strokeW * 1.28f, cap = StrokeCap.Round)
        )
        drawPath(
            path = rightPath,
            color = shadowColor,
            style = Stroke(width = strokeW * 1.28f, cap = StrokeCap.Round)
        )
        drawPath(
            path = leftPath,
            color = creamColor,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
        drawPath(
            path = rightPath,
            color = creamColor,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
    }
}

private fun blendArgb(from: Color, to: Color, fraction: Float): Int {
    val t = fraction.coerceIn(0f, 1f)
    val r = from.red + (to.red - from.red) * t
    val g = from.green + (to.green - from.green) * t
    val b = from.blue + (to.blue - from.blue) * t
    val a = from.alpha + (to.alpha - from.alpha) * t
    return Color(red = r, green = g, blue = b, alpha = a).toArgb()
}

private fun withAlpha(argb: Int, alpha: Int): Int {
    val clamped = alpha.coerceIn(0, 255)
    return (argb and 0x00FFFFFF) or (clamped shl 24)
}
