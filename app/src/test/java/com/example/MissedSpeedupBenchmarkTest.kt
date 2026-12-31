package com.example

import com.example.data.computer.SafeWebBrowserService
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.CodeSnippetAnalyzer
import com.example.ui.components.PlushAvatarCache
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MissedSpeedupBenchmarkTest {

    private fun buildLargeHtmlSample(): String = buildString(180_000) {
        appendLine("<!DOCTYPE html><html><head><title>OpenCode Docs &amp; Benchmarks</title>")
        appendLine("<style>.card { color: #fff; background: #111; } /* comment */</style>")
        appendLine("<script>window.__DATA__ = {" + "\"k\":\"v\",".repeat(600) + "\"ok\":true};</script>")
        appendLine("</head><body>")
        appendLine("<!-- header navigation comment spanning multiple words -->")
        repeat(180) { i ->
            appendLine("<div class=\"section\" id=\"s$i\">")
            appendLine("<h2>Section $i &mdash; Architecture &amp; Performance</h2>")
            appendLine("<p>Explore <a href=\"https://example.com/docs/$i\">module $i guide</a> with &lt;fast&gt; single-pass parsing and &quot;zero-copy&quot; buffers.</p>")
            appendLine("<svg viewBox=\"0 0 24 24\"><path d=\"M0 0 L24 24\"/></svg>")
            appendLine("<script>console.log('tracking $i');</script>")
            appendLine("<ul><li>Check item $i</li><li>Verify latency &lt; 10ms</li></ul>")
            appendLine("</div>")
        }
        appendLine("</body></html>")
    }

    private fun buildPathologicalUnclosedScriptHtml(): String = buildString(120_000) {
        appendLine("<html><head><title>Pathological</title></head><body>")
        append("<script>var a = 1;")
        repeat(4_000) { append(" var x$it = '<script>'; ") }
        append("<p>Safe body text after scripts.</p></body></html>")
    }

    private fun buildLargeKotlinSnippet(repeats: Int = 55): String = buildString {
        appendLine("package com.example.feature")
        appendLine("import okhttp3.OkHttpClient")
        appendLine("import kotlinx.coroutines.flow.StateFlow")
        appendLine("import androidx.compose.runtime.Composable")
        appendLine()
        repeat(repeats) { i ->
            appendLine("/* Block comment for class $i */")
            appendLine("class ServiceModule$i(private val client: OkHttpClient) {")
            appendLine("    // Fetch endpoint $i")
            appendLine("    suspend fun loadData$i(url: String = \"https://api.example.com/v1/items/$i\"): String {")
            appendLine("        val mask = 0x1F4A + $i")
            appendLine("        val token = \"demo_value_123456_$i\"")
            appendLine("        return if (url.isNotEmpty() && mask > 0) {")
            appendLine("            when (mask % 3) { 0 -> \"ok\"; 1 -> \"warn\"; else -> \"err\" }")
            appendLine("        } else { \"\" }")
            appendLine("    }")
            appendLine("}")
            appendLine()
        }
    }

    private fun measureMedianMs(warmup: Int = 2, iterations: Int = 9, block: () -> Unit): Double {
        repeat(warmup) { block() }
        val samples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val start = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - start) / 1_000_000.0
        }
        samples.sort()
        return samples[samples.size / 2]
    }

    @Test
    fun benchmark_missedHotPaths() {
        val html = buildLargeHtmlSample()
        val pathologicalHtml = buildPathologicalUnclosedScriptHtml()
        val snippet = buildLargeKotlinSnippet(55)
        val snippetVariants = List(20) { i -> "$snippet\n// variant $i\n" }
        val shapes = listOf(
            BotAvatarShape.CIRCLE,
            BotAvatarShape.CLOUD,
            BotAvatarShape.ROUNDED_SQUARE,
            BotAvatarShape.BELL,
            BotAvatarShape.DROPLET,
            BotAvatarShape.FLOWER,
            BotAvatarShape.STAR
        )
        val colors = listOf(0xFFFF3B4E, 0xFF0A84FF, 0xFFFF7A1A, 0xFFF43F8E, 0xFF10B981)

        var sink = 0

        // 1. HTML -> readable text (20x on ~130KB real-world HTML)
        val htmlReadableMs = measureMedianMs(warmup = 2, iterations = 7) {
            repeat(20) {
                sink += SafeWebBrowserService.htmlToReadableText(html).length
            }
        }

        // 2. HTML extractTitle + extractLinks (20x on ~130KB HTML)
        val htmlTitleLinksMs = measureMedianMs(warmup = 2, iterations = 7) {
            repeat(20) {
                sink += SafeWebBrowserService.extractTitle(html).length
                sink += SafeWebBrowserService.extractLinks(html, "https://example.com/", limit = 18).size
            }
        }

        // 3. Pathological unclosed <script> HTML (5x on ~120KB)
        val htmlPathologicalMs = measureMedianMs(warmup = 1, iterations = 5) {
            repeat(5) {
                sink += SafeWebBrowserService.htmlToReadableText(pathologicalHtml).length
            }
        }

        // 4. CodeSnippetAnalyzer cold (20 distinct ~25KB files, uncached)
        val analyzerColdMs = measureMedianMs(warmup = 2, iterations = 7) {
            CodeSnippetAnalyzer.clearCache()
            snippetVariants.forEach { src ->
                sink += CodeSnippetAnalyzer.analyze("kotlin", src).symbols.size
            }
        }

        // 5. CodeSnippetAnalyzer repeat (40x same file — sheet recomposition / reopen)
        val analyzerRepeatMs = measureMedianMs(warmup = 2, iterations = 7) {
            repeat(40) {
                sink += CodeSnippetAnalyzer.analyze("kotlin", snippet).symbols.size
            }
        }

        // 6. Plush avatar bitmap generation (35 shape x color bodies at 208px)
        val plushRenderMs = measureMedianMs(warmup = 1, iterations = 5) {
            for (shape in shapes) {
                for (color in colors) {
                    sink += PlushAvatarCache.renderPlushBodyBitmap(shape, color, 208).width
                }
            }
        }

        println("===== MISSED SPEEDUP BENCHMARK =====")
        println(String.format(Locale.US, "html_to_readable_20x        : %.3f ms", htmlReadableMs))
        println(String.format(Locale.US, "html_title_links_20x        : %.3f ms", htmlTitleLinksMs))
        println(String.format(Locale.US, "html_pathological_5x        : %.3f ms", htmlPathologicalMs))
        println(String.format(Locale.US, "snippet_analyze_cold_20x    : %.3f ms", analyzerColdMs))
        println(String.format(Locale.US, "snippet_analyze_repeat_40x  : %.3f ms", analyzerRepeatMs))
        println(String.format(Locale.US, "plush_render_35x_208px      : %.3f ms", plushRenderMs))
        println(String.format(Locale.US, "sink                        : %d", sink))
        println("====================================")
        assertTrue(sink > 0)
    }
}
