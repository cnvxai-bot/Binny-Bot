package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.PlushAvatarCache
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Immutable
private data class SplashPlushSpec(
    val shape: BotAvatarShape,
    val accentHex: Long,
    val rotationDeg: Float = 0f
)

private val DefaultHeroPlush = SplashPlushSpec(
    shape = BotAvatarShape.CIRCLE,
    accentHex = 0xFFFF3B4E,
    rotationDeg = 0f
)

private val DefaultCornerPlushSpecs = listOf(
    // Top-left (Code Architect — blue plush cloud)
    SplashPlushSpec(shape = BotAvatarShape.CLOUD, accentHex = 0xFF0A84FF, rotationDeg = -10f),
    // Top-right (Chief — orange plush squircle)
    SplashPlushSpec(shape = BotAvatarShape.ROUNDED_SQUARE, accentHex = 0xFFFF7A1A, rotationDeg = 18f),
    // Bottom-left (testbot — pink plush bell)
    SplashPlushSpec(shape = BotAvatarShape.BELL, accentHex = 0xFFF43F8E, rotationDeg = 14f),
    // Bottom-right (Prompt Builder — teal emerald plush droplet)
    SplashPlushSpec(shape = BotAvatarShape.DROPLET, accentHex = 0xFF10B981, rotationDeg = -16f)
)

/**
 * Full-bleed dark animated startup/loading screen showcasing the user's plush avatars
 * peeking in playfully from all four corners around the centerpiece mascot and app title.
 */
@Composable
fun StartupSplashOverlay(
    threads: List<BotThread>,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val appTitle = stringResource(R.string.app_name)
    val splashDescription = stringResource(R.string.cd_startup_splash, appTitle)

    // Snapshot the plush roster once threads load (matching seeded defaults on frame 1 so there is zero flash).
    val hasThreads = threads.isNotEmpty()
    val plushCast = remember(hasThreads) {
        resolveSplashPlushCast(threads)
    }
    val hero = plushCast.first
    val corners = plushCast.second

    // Prewarm high-res hero/corner and compact list plush fur bitmaps in parallel off the main thread.
    LaunchedEffect(plushCast) {
        withContext(Dispatchers.Default) {
            val heroPx = with(density) { 180.dp.toPx() * PlushAvatarCache.paddingRatio }
            val thumbPx = with(density) { 44.dp.toPx() * PlushAvatarCache.paddingRatio }
            launch { PlushAvatarCache.prewarmPlushBody(hero.shape, hero.accentHex, heroPx) }
            launch { PlushAvatarCache.prewarmPlushBody(hero.shape, hero.accentHex, thumbPx) }
            corners.forEach { spec ->
                launch { PlushAvatarCache.prewarmPlushBody(spec.shape, spec.accentHex, heroPx) }
                launch { PlushAvatarCache.prewarmPlushBody(spec.shape, spec.accentHex, thumbPx) }
            }
        }
    }

    val overlayAlpha = remember { Animatable(1f) }
    val heroScale = remember { Animatable(if (reducedMotion) 1f else 0.55f) }
    val heroAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val titleAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val titleOffsetY = remember { Animatable(if (reducedMotion) 0f else 18f) }

    val cornerProgress = remember {
        List(4) { Animatable(if (reducedMotion) 1f else 0f) }
    }
    val isExiting = remember { Animatable(0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            delay(520L)
            overlayAlpha.animateTo(0f, tween(220))
            onFinished()
            return@LaunchedEffect
        }

        // Phase 1: Hero mascot springs in & app title fades up
        launch {
            heroAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            heroScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.60f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            delay(140L)
            titleAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        launch {
            delay(140L)
            titleOffsetY.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        }

        // Phase 2: Corner plushies peek in with staggered playful bounces
        val staggerMs = listOf(80L, 160L, 230L, 300L)
        cornerProgress.forEachIndexed { index, anim ->
            launch {
                delay(staggerMs[index])
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.64f,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
        }

        // Hold for playful idle breathing & blinking
        delay(1900L)

        // Phase 3: Smooth choreographed exit
        launch {
            isExiting.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
        launch {
            heroScale.animateTo(1.08f, tween(340, easing = FastOutSlowInEasing))
        }
        overlayAlpha.animateTo(0f, tween(340, easing = FastOutSlowInEasing))
        onFinished()
    }

    val skipInteraction = remember { MutableInteractionSource() }
    val pulseTransition = if (!reducedMotion) {
        rememberInfiniteTransition(label = "splash_neon_pulse")
    } else {
        null
    }

    val neonPulse = if (pulseTransition != null) {
        val anim by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1450, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "splash_neon_breath"
        )
        anim
    } else {
        0.55f
    }

    val ripplePhase = if (pulseTransition != null) {
        val anim by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splash_neon_ripple"
        )
        anim
    } else {
        0f
    }

    val orbitAngle = if (pulseTransition != null) {
        val anim by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splash_neon_orbit"
        )
        anim
    } else {
        0f
    }

    val heroAccentColor = remember(hero.accentHex) { Color(hero.accentHex) }
    val cornerAccentColors = remember(corners) { corners.map { Color(it.accentHex) } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("startup_splash_overlay")
            .semantics { contentDescription = splashDescription }
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0A0A0D),
                        Color(0xFF030304),
                        Color(0xFF000000)
                    )
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                val heroGlowCenter = Offset(w * 0.5f, h * 0.46f)
                val ambientRadius = maxOf(w, h) * (0.48f + 0.10f * neonPulse)

                // Breathing center neon backdrop wash keyed to the hero plush mascot
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to heroAccentColor.copy(alpha = (0.18f + 0.12f * neonPulse) * heroAlpha.value),
                            0.38f to heroAccentColor.copy(alpha = (0.09f + 0.06f * neonPulse) * heroAlpha.value),
                            1.0f to Color.Transparent
                        ),
                        center = heroGlowCenter,
                        radius = ambientRadius
                    ),
                    radius = ambientRadius,
                    center = heroGlowCenter
                )

                // Subtle corner neon washes that brighten as each plush peeks onto the dark stage
                val cornerCenters = arrayOf(
                    Offset(w * 0.05f, h * 0.145f),
                    Offset(w * 0.94f, h * 0.125f),
                    Offset(w * 0.02f, h * 0.90f),
                    Offset(w * 0.93f, h * 0.87f)
                )
                val exitFade = 1f - isExiting.value * 0.7f
                cornerCenters.forEachIndexed { idx, center ->
                    val entry = cornerProgress[idx].value.coerceIn(0f, 1f)
                    if (entry > 0.02f) {
                        val cRadius = minOf(w, h) * (0.40f + 0.06f * neonPulse)
                        val cColor = cornerAccentColors[idx]
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to cColor.copy(alpha = (0.14f + 0.08f * neonPulse) * entry * exitFade),
                                    0.55f to cColor.copy(alpha = (0.05f + 0.03f * neonPulse) * entry * exitFade),
                                    1.0f to Color.Transparent
                                ),
                                center = center,
                                radius = cRadius
                            ),
                            radius = cRadius,
                            center = center
                        )
                    }
                }
            }
            .clickable(
                interactionSource = skipInteraction,
                indication = null,
                onClick = onFinished
            )
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val minDimDp = minOf(maxWidth, maxHeight)

        val heroSize = (minDimDp * 0.36f).coerceIn(124.dp, 168.dp)
        val topLeftSize = (minDimDp * 0.45f).coerceIn(156.dp, 224.dp)
        val topRightSize = (minDimDp * 0.35f).coerceIn(122.dp, 178.dp)
        val bottomLeftSize = (minDimDp * 0.40f).coerceIn(138.dp, 200.dp)
        val bottomRightSize = (minDimDp * 0.48f).coerceIn(168.dp, 236.dp)

        val exitVal = isExiting.value

        // Top-Left peeking plush avatar
        CornerPeekingPlush(
            spec = corners[0],
            size = topLeftSize,
            anchorCenterX = widthPx * 0.05f,
            anchorCenterY = heightPx * 0.145f,
            slideOffsetX = -widthPx * 0.32f,
            slideOffsetY = -heightPx * 0.22f,
            enterProgress = cornerProgress[0].value,
            exitProgress = exitVal,
            animated = !reducedMotion
        )

        // Top-Right peeking plush avatar
        CornerPeekingPlush(
            spec = corners[1],
            size = topRightSize,
            anchorCenterX = widthPx * 0.94f,
            anchorCenterY = heightPx * 0.125f,
            slideOffsetX = widthPx * 0.30f,
            slideOffsetY = -heightPx * 0.20f,
            enterProgress = cornerProgress[1].value,
            exitProgress = exitVal,
            animated = !reducedMotion
        )

        // Bottom-Left peeking plush avatar
        CornerPeekingPlush(
            spec = corners[2],
            size = bottomLeftSize,
            anchorCenterX = widthPx * 0.02f,
            anchorCenterY = heightPx * 0.90f,
            slideOffsetX = -widthPx * 0.30f,
            slideOffsetY = heightPx * 0.22f,
            enterProgress = cornerProgress[2].value,
            exitProgress = exitVal,
            animated = !reducedMotion
        )

        // Bottom-Right peeking plush avatar
        CornerPeekingPlush(
            spec = corners[3],
            size = bottomRightSize,
            anchorCenterX = widthPx * 0.93f,
            anchorCenterY = heightPx * 0.87f,
            slideOffsetX = widthPx * 0.34f,
            slideOffsetY = heightPx * 0.24f,
            enterProgress = cornerProgress[3].value,
            exitProgress = exitVal,
            animated = !reducedMotion
        )

        // Center Hero Plush + App Name + Minimal Loading Dots
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-24).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = heroAlpha.value
                        scaleX = heroScale.value
                        scaleY = heroScale.value
                    }
                    .drawBehind {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseR = size.minDimension * 0.46f
                        val neonCore = Color(
                            red = (heroAccentColor.red + (1f - heroAccentColor.red) * 0.38f),
                            green = (heroAccentColor.green + (1f - heroAccentColor.green) * 0.38f),
                            blue = (heroAccentColor.blue + (1f - heroAccentColor.blue) * 0.38f),
                            alpha = 1f
                        )

                        // Deep pulsing neon bloom right behind the hero mascot
                        val bloomR = baseR * (1.72f + 0.30f * neonPulse)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to neonCore.copy(alpha = 0.28f + 0.16f * neonPulse),
                                    0.42f to heroAccentColor.copy(alpha = 0.20f + 0.14f * neonPulse),
                                    0.72f to heroAccentColor.copy(alpha = 0.06f + 0.06f * neonPulse),
                                    1.0f to Color.Transparent
                                ),
                                center = center,
                                radius = bloomR
                            ),
                            radius = bloomR,
                            center = center
                        )

                        // Staggered expanding neon ripple waves radiating outward while loading
                        if (!reducedMotion) {
                            repeat(2) { waveIdx ->
                                val wPhase = (ripplePhase + waveIdx * 0.5f) % 1f
                                val waveR = baseR * (1.02f + wPhase * 0.88f)
                                val waveAlpha = (1f - wPhase) * (1f - wPhase) * 0.42f
                                val waveStroke = (size.minDimension * 0.018f).coerceAtLeast(1.8f)
                                drawCircle(
                                    color = heroAccentColor.copy(alpha = waveAlpha * 0.55f),
                                    radius = waveR,
                                    center = center,
                                    style = Stroke(width = waveStroke * 3.0f)
                                )
                                drawCircle(
                                    color = neonCore.copy(alpha = waveAlpha),
                                    radius = waveR,
                                    center = center,
                                    style = Stroke(width = waveStroke)
                                )
                            }

                            // Sleek rotating luminous neon loading arc orbiting the plush mascot
                            val arcRadius = baseR * (1.14f + 0.04f * neonPulse)
                            val arcDiameter = arcRadius * 2f
                            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                            val arcSize = Size(arcDiameter, arcDiameter)
                            val arcWidth = (size.minDimension * 0.016f).coerceAtLeast(2.0f)

                            // Soft glow track behind the arc
                            drawArc(
                                color = heroAccentColor.copy(alpha = 0.22f + 0.14f * neonPulse),
                                startAngle = orbitAngle,
                                sweepAngle = 86f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = arcWidth * 3.4f, cap = StrokeCap.Round)
                            )
                            // Crisp neon arc filament
                            drawArc(
                                color = neonCore.copy(alpha = 0.72f + 0.24f * neonPulse),
                                startAngle = orbitAngle,
                                sweepAngle = 86f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = arcWidth, cap = StrokeCap.Round)
                            )
                            // Opposite subtle counter-arc for balance
                            drawArc(
                                color = heroAccentColor.copy(alpha = 0.36f + 0.18f * neonPulse),
                                startAngle = orbitAngle + 180f,
                                sweepAngle = 38f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = arcWidth * 0.85f, cap = StrokeCap.Round)
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                BotAvatar(
                    shape = hero.shape,
                    accentHex = hero.accentHex,
                    size = heroSize,
                    style = BotAvatarStyle.PLUSH,
                    showAmbientGlow = true,
                    animated = !reducedMotion,
                    interactive = false,
                    customAvatarPath = null
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = appTitle,
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                letterSpacing = (-0.8).sp,
                color = Color(0xFFB4B4BE),
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = with(density) { titleOffsetY.value.dp.toPx() }
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(titleAlpha.value * (1f - exitVal))
            ) {
                val heroAccent = Color(hero.accentHex)
                repeat(3) { index ->
                    val dotAlpha = if (pulseTransition != null) {
                        val anim by pulseTransition.animateFloat(
                            initialValue = 0.28f,
                            targetValue = 0.95f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(
                                    durationMillis = 620,
                                    delayMillis = index * 140,
                                    easing = LinearEasing
                                ),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "splash_dot_$index"
                        )
                        anim
                    } else {
                        0.6f
                    }
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .drawBehind {
                                val dotColor = if (index == 1) heroAccent else Color(0xFFB8B8C8)
                                val glowR = size.minDimension * (1.8f + dotAlpha * 0.9f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            dotColor.copy(alpha = dotAlpha * 0.55f),
                                            Color.Transparent
                                        ),
                                        radius = glowR
                                    ),
                                    radius = glowR
                                )
                            }
                            .graphicsLayer {
                                alpha = dotAlpha
                                val s = 0.88f + dotAlpha * 0.28f
                                scaleX = s
                                scaleY = s
                            }
                            .background(
                                color = if (index == 1) heroAccent else Color(0xFF9C9CA8),
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun CornerPeekingPlush(
    spec: SplashPlushSpec,
    size: androidx.compose.ui.unit.Dp,
    anchorCenterX: Float,
    anchorCenterY: Float,
    slideOffsetX: Float,
    slideOffsetY: Float,
    enterProgress: Float,
    exitProgress: Float,
    animated: Boolean
) {
    val density = LocalDensity.current
    val halfPx = with(density) { (size / 2f).toPx() }
    val travelFactor = (1f - enterProgress) + (exitProgress * 0.85f)
    val currentX = anchorCenterX - halfPx + slideOffsetX * travelFactor
    val currentY = anchorCenterY - halfPx + slideOffsetY * travelFactor

    Box(
        modifier = Modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .graphicsLayer {
                rotationZ = spec.rotationDeg + (1f - enterProgress) * 14f
                alpha = (enterProgress * 1.4f).coerceIn(0f, 1f) * (1f - exitProgress * 0.65f)
                val s = 0.82f + 0.18f * enterProgress
                scaleX = s
                scaleY = s
            }
    ) {
        BotAvatar(
            shape = spec.shape,
            accentHex = spec.accentHex,
            size = size,
            style = BotAvatarStyle.PLUSH,
            showAmbientGlow = true,
            animated = animated,
            interactive = false,
            customAvatarPath = null
        )
    }
}

private fun resolveSplashPlushCast(
    threads: List<BotThread>
): Pair<SplashPlushSpec, List<SplashPlushSpec>> {
    val singleBots = threads.filter {
        !it.isGroup && it.avatarShape != BotAvatarShape.GROUP_CLUSTER
    }
    if (singleBots.isEmpty()) {
        return DefaultHeroPlush to DefaultCornerPlushSpecs
    }

    val heroBot = singleBots.firstOrNull { it.isFeatured }
        ?: singleBots.firstOrNull { it.id == "assistant" }
        ?: singleBots.first()

    val heroSpec = SplashPlushSpec(
        shape = heroBot.avatarShape,
        accentHex = heroBot.accentHex,
        rotationDeg = 0f
    )

    val others = singleBots.filter { it.id != heroBot.id }
    val cornerRotations = listOf(-10f, 18f, 14f, -16f)

    // Prioritize distinct colorful bots across the 4 corners, filling missing slots with defaults.
    val pickedCorners = mutableListOf<SplashPlushSpec>()
    val preferredIds = listOf("code-architect", "chief", "testbot", "prompt-builder")
    preferredIds.forEachIndexed { idx, preferredId ->
        val match = others.firstOrNull { it.id == preferredId }
        if (match != null) {
            pickedCorners.add(
                SplashPlushSpec(
                    shape = match.avatarShape,
                    accentHex = match.accentHex,
                    rotationDeg = cornerRotations[idx]
                )
            )
        }
    }

    if (pickedCorners.size < 4) {
        others.forEach { candidate ->
            if (pickedCorners.size >= 4) return@forEach
            val alreadyPicked = pickedCorners.any {
                it.shape == candidate.avatarShape && it.accentHex == candidate.accentHex
            }
            if (!alreadyPicked) {
                val rot = cornerRotations[pickedCorners.size]
                pickedCorners.add(
                    SplashPlushSpec(
                        shape = candidate.avatarShape,
                        accentHex = candidate.accentHex,
                        rotationDeg = rot
                    )
                )
            }
        }
    }

    while (pickedCorners.size < 4) {
        val fallback = DefaultCornerPlushSpecs[pickedCorners.size]
        pickedCorners.add(fallback)
    }

    return heroSpec to pickedCorners
}
