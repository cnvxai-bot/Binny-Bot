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

    private data class ContourSampleKey(
        val shape: BotAvatarShape,
        val bucketPx: Int
    )

    private class CachedShapeContour(
        val corePath: AndroidPath,
        val bounds: RectF,
        val radius: Float,
        val fringeCount: Int,
        val fringePts: FloatArray, // [px, py, nx, ny, ...]
        val tuftCount: Int,
        val tuftPts: FloatArray    // [px, py, nx, ny, ...]
    )

    private val contourCache = object : LruCache<ContourSampleKey, CachedShapeContour>(32) {}

    private const val TRIG_LUT_SIZE = 256
    private const val TRIG_LUT_MASK = TRIG_LUT_SIZE - 1
    private val COS_LUT = FloatArray(TRIG_LUT_SIZE) { i ->
        cos((i.toDouble() / TRIG_LUT_SIZE) * 2.0 * PI).toFloat()
    }
    private val SIN_LUT = FloatArray(TRIG_LUT_SIZE) { i ->
        sin((i.toDouble() / TRIG_LUT_SIZE) * 2.0 * PI).toFloat()
    }

    private fun getOrCreateContour(shape: BotAvatarShape, size: Int): CachedShapeContour {
        val key = ContourSampleKey(shape, size)
        contourCache.get(key)?.let { return it }

        val coreSize = size / PLUSH_PADDING_RATIO
        val offset = (size - coreSize) / 2f
        val cx = size / 2f
        val cy = size / 2f

        val coreComposePath = buildAvatarPath(shape = shape, width = coreSize, height = coreSize)
        val coreAndroidPath = AndroidPath(coreComposePath.asAndroidPath()).apply {
            offset(offset, offset)
        }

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

        val pathMeasure = PathMeasure(coreAndroidPath, true)
        val pathLen = pathMeasure.length
        val pos = FloatArray(2)
        val tan = FloatArray(2)

        val fringeSamples = if (pathLen > 0f) (size * 0.95f).toInt().coerceIn(90, 260) else 0
        val fringePts = FloatArray(fringeSamples * 4)
        for (i in 0 until fringeSamples) {
            val dist = pathLen * (i.toFloat() / fringeSamples)
            pathMeasure.getPosTan(dist, pos, tan)
            var nx = tan[1]
            var ny = -tan[0]
            if (nx * (pos[0] - cx) + ny * (pos[1] - cy) < 0f) {
                nx = -nx
                ny = -ny
            }
            val nLen = hypot(nx, ny).coerceAtLeast(1e-4f)
            val base = i * 4
            fringePts[base] = pos[0]
            fringePts[base + 1] = pos[1]
            fringePts[base + 2] = nx / nLen
            fringePts[base + 3] = ny / nLen
        }

        val edgeTufts = if (pathLen > 0f) (size * 1.15f).toInt().coerceIn(100, 340) else 0
        val tuftPts = FloatArray(edgeTufts * 4)
        val step = if (edgeTufts > 0) pathLen / edgeTufts else 0f
        for (i in 0 until edgeTufts) {
            val dist = step * i
            pathMeasure.getPosTan(((dist % pathLen) + pathLen) % pathLen, pos, tan)
            var nx = tan[1]
            var ny = -tan[0]
            if (nx * (pos[0] - cx) + ny * (pos[1] - cy) < 0f) {
                nx = -nx
                ny = -ny
            }
            val nLen = hypot(nx, ny).coerceAtLeast(1e-4f)
            val base = i * 4
            tuftPts[base] = pos[0]
            tuftPts[base + 1] = pos[1]
            tuftPts[base + 2] = nx / nLen
            tuftPts[base + 3] = ny / nLen
        }

        return CachedShapeContour(
            corePath = coreAndroidPath,
            bounds = bounds,
            radius = radius,
            fringeCount = fringeSamples,
            fringePts = fringePts,
            tuftCount = edgeTufts,
            tuftPts = tuftPts
        ).also { contourCache.put(key, it) }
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
        val cx = size / 2f
        val cy = size / 2f

        val effectiveShape = if (shape == BotAvatarShape.GROUP_CLUSTER) {
            BotAvatarShape.CIRCLE
        } else {
            shape
        }

        // Reuse cached contour samples (PathMeasure runs at most once per shape + bucket size)
        val contour = getOrCreateContour(effectiveShape, size)
        val coreAndroidPath = contour.corePath
        val bounds = contour.bounds
        val radius = contour.radius

        val baseColor = Color(accentHex)
        val brightTint = blendArgb(baseColor, Color.White, 0.36f)
        val midTint = blendArgb(baseColor, Color.White, 0.12f)
        val baseArgb = baseColor.toArgb()
        val deepShadow = blendArgb(baseColor, Color(0xFF140D0B), 0.52f)
        val undercoatArgb = blendArgb(baseColor, Color(0xFF0E0908), 0.62f)
        val softEdgeGlow = blendArgb(baseColor, Color.White, 0.46f)

        val seed = effectiveShape.ordinal * 4999 + (accentHex xor (accentHex ushr 32)).toInt()
        val rng = Random(seed)

        // Upper-left light direction unit vector (-125 deg)
        val lightDirX = -0.547f
        val lightDirY = -0.837f

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        // 1. Batched soft feathered under-aura fur fringe (3 drawLines calls instead of ~260 drawLine JNI calls)
        val fringeCount = contour.fringeCount
        val fringePts = contour.fringePts
        if (fringeCount > 0) {
            val litBuf = FloatArray(fringeCount * 4)
            val midBuf = FloatArray(fringeCount * 4)
            val shdBuf = FloatArray(fringeCount * 4)
            var litN = 0
            var midN = 0
            var shdN = 0

            for (i in 0 until fringeCount) {
                val base = i * 4
                val px = fringePts[base]
                val py = fringePts[base + 1]
                val nx = fringePts[base + 2]
                val ny = fringePts[base + 3]

                val lutIdx = ((rng.nextInt(32) - 16) and TRIG_LUT_MASK)
                val cj = COS_LUT[lutIdx]
                val sj = SIN_LUT[lutIdx]
                val dx = nx * cj - ny * sj
                val dy = nx * sj + ny * cj

                val lit = ((dx * lightDirX + dy * lightDirY) + 1f) * 0.5f
                val hairLen = coreSize * (0.042f + rng.nextFloat() * 0.068f)
                val startInset = coreSize * (0.015f + rng.nextFloat() * 0.03f)

                val sx = px - dx * startInset
                val sy = py - dy * startInset
                val ex = px + dx * hairLen
                val ey = py + dy * hairLen

                when {
                    lit > 0.68f -> {
                        litBuf[litN++] = sx; litBuf[litN++] = sy; litBuf[litN++] = ex; litBuf[litN++] = ey
                    }
                    lit < 0.28f -> {
                        shdBuf[shdN++] = sx; shdBuf[shdN++] = sy; shdBuf[shdN++] = ex; shdBuf[shdN++] = ey
                    }
                    else -> {
                        midBuf[midN++] = sx; midBuf[midN++] = sy; midBuf[midN++] = ex; midBuf[midN++] = ey
                    }
                }
            }

            linePaint.strokeWidth = (size * 0.0086f).coerceAtLeast(0.85f)
            if (shdN > 0) {
                linePaint.color = withAlpha(deepShadow, 132)
                canvas.drawLines(shdBuf, 0, shdN, linePaint)
            }
            if (midN > 0) {
                linePaint.color = withAlpha(baseArgb, 136)
                canvas.drawLines(midBuf, 0, midN, linePaint)
            }
            if (litN > 0) {
                linePaint.color = withAlpha(softEdgeGlow, 108)
                canvas.drawLines(litBuf, 0, litN, linePaint)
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

        // 3. Batched interior fur wisps clipped inside core (4 drawLines calls instead of ~540 drawLine JNI calls)
        canvas.save()
        canvas.clipPath(coreAndroidPath)

        val wispCount = (size * 1.9f).toInt().coerceIn(140, 540)
        val bLeft = bounds.left
        val bTop = bounds.top
        val bWidth = bounds.width()
        val bHeight = bounds.height()
        val invCoreHalf = 2f / coreSize
        val invRadius = 1f / radius
        val flowOffsetX = -coreSize * 0.04f
        val flowOffsetY = coreSize * 0.06f

        val uBuf = FloatArray(wispCount * 4)
        val hBuf = FloatArray(wispCount * 4)
        val dBuf = FloatArray(wispCount * 4)
        val mBuf = FloatArray(wispCount * 4)
        var uN = 0
        var hN = 0
        var dN = 0
        var mN = 0

        for (i in 0 until wispCount) {
            val px = bLeft + rng.nextFloat() * bWidth
            val py = bTop + rng.nextFloat() * bHeight
            val dx = px - cx
            val dy = py - cy
            val fx = dx + flowOffsetX
            val fy = dy + flowOffsetY
            val fLen = hypot(fx, fy).coerceAtLeast(1f)
            val invFLen = 1f / fLen
            val bx = fx * invFLen
            val by = fy * invFLen

            val lutIdx = ((rng.nextInt(36) - 18) and TRIG_LUT_MASK)
            val cj = COS_LUT[lutIdx]
            val sj = SIN_LUT[lutIdx]
            val rx = bx * cj - by * sj
            val ry = bx * sj + by * cj

            val halfLen = coreSize * (0.0225f + rng.nextFloat() * 0.0325f)
            val hx = rx * halfLen
            val hy = ry * halfLen
            val sx = px - hx
            val sy = py - hy
            val ex = px + hx
            val ey = py + hy

            val rDistSq = dx * dx + dy * dy
            val lDistSq = (px - lightCx) * (px - lightCx) + (py - lightCy) * (py - lightCy)
            val isUndercoat = rng.nextFloat() < 0.36f
            val isHighlight = !isUndercoat && lDistSq * invRadius * invRadius < 0.52f && rng.nextFloat() < 0.58f

            when {
                isUndercoat -> {
                    uBuf[uN++] = sx; uBuf[uN++] = sy; uBuf[uN++] = ex; uBuf[uN++] = ey
                }
                isHighlight -> {
                    hBuf[hN++] = sx; hBuf[hN++] = sy; hBuf[hN++] = ex; hBuf[hN++] = ey
                }
                rDistSq * invCoreHalf * invCoreHalf > 0.56f -> {
                    dBuf[dN++] = sx; dBuf[dN++] = sy; dBuf[dN++] = ex; dBuf[dN++] = ey
                }
                else -> {
                    mBuf[mN++] = sx; mBuf[mN++] = sy; mBuf[mN++] = ex; mBuf[mN++] = ey
                }
            }
        }

        linePaint.strokeWidth = (size * 0.0072f).coerceAtLeast(0.8f)
        if (uN > 0) {
            linePaint.color = withAlpha(undercoatArgb, 96)
            canvas.drawLines(uBuf, 0, uN, linePaint)
        }
        if (dN > 0) {
            linePaint.color = withAlpha(deepShadow, 114)
            canvas.drawLines(dBuf, 0, dN, linePaint)
        }
        if (mN > 0) {
            linePaint.color = withAlpha(midTint, 108)
            canvas.drawLines(mBuf, 0, mN, linePaint)
        }
        if (hN > 0) {
            linePaint.color = withAlpha(brightTint, 130)
            canvas.drawLines(hBuf, 0, hN, linePaint)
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

        // 4. Batched wispy topcoat edge hairs (3 drawLines calls instead of ~340 drawLine JNI calls)
        val tuftCount = contour.tuftCount
        val tuftPts = contour.tuftPts
        if (tuftCount > 0) {
            val tLitBuf = FloatArray(tuftCount * 4)
            val tMidBuf = FloatArray(tuftCount * 4)
            val tShdBuf = FloatArray(tuftCount * 4)
            var tLitN = 0
            var tMidN = 0
            var tShdN = 0

            for (i in 0 until tuftCount) {
                val base = i * 4
                val px = tuftPts[base]
                val py = tuftPts[base + 1]
                val nx = tuftPts[base + 2]
                val ny = tuftPts[base + 3]

                val lutIdx = ((rng.nextInt(26) - 13) and TRIG_LUT_MASK)
                val cj = COS_LUT[lutIdx]
                val sj = SIN_LUT[lutIdx]
                val dx = nx * cj - ny * sj
                val dy = nx * sj + ny * cj

                val lit = ((dx * lightDirX + dy * lightDirY) + 1f) * 0.5f
                val inward = coreSize * (0.025f + rng.nextFloat() * 0.035f)
                val outward = coreSize * (0.028f + rng.nextFloat() * 0.056f)

                val sx = px - dx * inward
                val sy = py - dy * inward
                val ex = px + dx * outward
                val ey = py + dy * outward

                when {
                    lit > 0.65f -> {
                        tLitBuf[tLitN++] = sx; tLitBuf[tLitN++] = sy; tLitBuf[tLitN++] = ex; tLitBuf[tLitN++] = ey
                    }
                    lit > 0.35f -> {
                        tMidBuf[tMidN++] = sx; tMidBuf[tMidN++] = sy; tMidBuf[tMidN++] = ex; tMidBuf[tMidN++] = ey
                    }
                    else -> {
                        tShdBuf[tShdN++] = sx; tShdBuf[tShdN++] = sy; tShdBuf[tShdN++] = ex; tShdBuf[tShdN++] = ey
                    }
                }
            }

            linePaint.strokeWidth = (size * 0.0066f).coerceAtLeast(0.75f)
            if (tShdN > 0) {
                linePaint.color = withAlpha(deepShadow, 128)
                canvas.drawLines(tShdBuf, 0, tShdN, linePaint)
            }
            if (tMidN > 0) {
                linePaint.color = withAlpha(midTint, 136)
                canvas.drawLines(tMidBuf, 0, tMidN, linePaint)
            }
            if (tLitN > 0) {
                linePaint.color = withAlpha(softEdgeGlow, 142)
                canvas.drawLines(tLitBuf, 0, tLitN, linePaint)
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
    glowRadius: Float = size.minDimension * 0.72f,
    pulse: Float = 0.5f,
    intensity: Float = 1f,
    showNeonRing: Boolean = true
) {
    if (!glowRadius.isFinite() || glowRadius <= 0f) return
    val p = pulse.coerceIn(0f, 1f)
    val k = intensity.coerceIn(0.4f, 1.8f)
    val accent = Color(accentHex)
    val neonCore = blendColor(accent, Color.White, 0.36f + 0.12f * p)
    val neonMid = blendColor(accent, Color.White, 0.14f)

    // Wide outer breathing neon bloom
    val outerRadius = glowRadius * (0.94f + 0.18f * p)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to neonMid.copy(alpha = (0.34f + 0.16f * p) * k).coerceAlpha(),
                0.34f to accent.copy(alpha = (0.24f + 0.14f * p) * k).coerceAlpha(),
                0.62f to accent.copy(alpha = (0.10f + 0.08f * p) * k).coerceAlpha(),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = outerRadius
        ),
        radius = outerRadius,
        center = center
    )

    // Tighter inner luminous neon corona right behind the plush fur
    val innerRadius = glowRadius * (0.58f + 0.10f * p)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to neonCore.copy(alpha = (0.28f + 0.18f * p) * k).coerceAlpha(),
                0.55f to accent.copy(alpha = (0.22f + 0.16f * p) * k).coerceAlpha(),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = innerRadius
        ),
        radius = innerRadius,
        center = center
    )

    // Soft pulsing neon halo ring framing the silhouette
    if (showNeonRing) {
        val ringRadius = glowRadius * (0.48f + 0.055f * p)
        val strokeBase = (glowRadius * 0.022f).coerceAtLeast(1.4f)
        // Soft diffused outer rim
        drawCircle(
            color = accent.copy(alpha = (0.16f + 0.16f * p) * k).coerceAlpha(),
            radius = ringRadius,
            center = center,
            style = Stroke(width = strokeBase * 3.1f)
        )
        // Crisp bright neon filament
        drawCircle(
            color = neonCore.copy(alpha = (0.28f + 0.28f * p) * k).coerceAlpha(),
            radius = ringRadius,
            center = center,
            style = Stroke(width = strokeBase)
        )
    }
}

private fun blendColor(from: Color, to: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = from.alpha + (to.alpha - from.alpha) * t
    )
}

private fun Color.coerceAlpha(): Color = copy(alpha = alpha.coerceIn(0f, 1f))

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
