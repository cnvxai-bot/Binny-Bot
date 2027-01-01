package com.example

import com.example.domain.model.BotAvatarShape
import com.example.ui.components.PlushAvatarCache
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlushAvatarBenchmarkTest {

    @Test
    fun benchmarkPlushRendering() {
        val shapes = listOf(
            BotAvatarShape.CIRCLE,
            BotAvatarShape.ROUNDED_SQUARE,
            BotAvatarShape.BEAN,
            BotAvatarShape.CLOUD
        )
        val sizes = listOf(112, 208, 360)

        // Warmup
        repeat(5) {
            PlushAvatarCache.renderPlushBodyBitmap(BotAvatarShape.CIRCLE, 0xFF007AFF, 112)
        }

        // 1. Cold raw synthesis across shapes & sizes
        val iterations = 30
        val coldTimes = mutableListOf<Double>()
        for (i in 0 until iterations) {
            val shape = shapes[i % shapes.size]
            val size = sizes[i % sizes.size]
            val start = System.nanoTime()
            val bitmap = PlushAvatarCache.renderPlushBodyBitmap(shape, 0xFF007AFF + i, size)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
            coldTimes.add(elapsedMs)
            assertNotNull(bitmap)
        }
        coldTimes.sort()
        val coldMedian = coldTimes[coldTimes.size / 2]
        val coldP10 = coldTimes[(coldTimes.size * 0.1).toInt()]
        val coldP90 = coldTimes[(coldTimes.size * 0.9).toInt()]

        // 2. Cached retrieval benchmark (simulates 60fps / 120fps UI render passes)
        val cachedTimes = mutableListOf<Double>()
        for (i in 0 until 50) {
            val start = System.nanoTime()
            val bitmap = PlushAvatarCache.getOrCreatePlushBody(BotAvatarShape.CIRCLE, 0xFF007AFF, 112f)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
            cachedTimes.add(elapsedMs)
            assertNotNull(bitmap)
        }
        cachedTimes.sort()
        val cachedMedian = cachedTimes[cachedTimes.size / 2]

        println("===== PLUSH AVATAR RENDER BENCHMARK =====")
        println(String.format(Locale.US, "Cold Synthesis Median: %.3f ms | P10: %.3f ms | P90: %.3f ms", coldMedian, coldP10, coldP90))
        println(String.format(Locale.US, "Cached UI Retrieval  : %.3f ms", cachedMedian))
        println("=========================================")

        assertTrue("Cold median should be fast (< 12ms)", coldMedian < 12.0)
        assertTrue("Cached retrieval should be near-instant (< 0.1ms)", cachedMedian < 0.1)
    }
}
