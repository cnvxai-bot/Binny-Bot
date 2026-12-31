package com.example

import com.example.data.ai.AgentToolProtocol
import com.example.data.computer.BotFileWorkspace
import com.example.domain.model.FileScope
import com.example.domain.model.MarkdownParser
import com.example.domain.model.MessageThinkingHelper
import com.example.ui.components.CodeLanguage
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.components.SyntaxPalette
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale

class PerformanceBenchmarkTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildRealisticKotlinSample(repeats: Int = 28): String = buildString {
        appendLine("package com.example.ui.screens")
        appendLine()
        appendLine("import androidx.compose.runtime.Composable")
        appendLine("import androidx.compose.ui.Modifier")
        appendLine()
        repeat(repeats) { idx ->
            appendLine("/** Documentation block for component $idx with val keyword inside comment */")
            appendLine("@Composable")
            appendLine("fun FeatureCard$idx(title: String, count: Int, modifier: Modifier = Modifier): Boolean {")
            appendLine("    // Inline comment: class fun return val var 0xFF")
            appendLine("    val label = \"Item #$idx: class value = \\\"true\\\"\"")
            appendLine("    val threshold = ${100 + idx} + 0x1A")
            appendLine("    val status = if (count >= threshold) \"ready\" else 'p'")
            appendLine("    return label.isNotEmpty() && status != null")
            appendLine("}")
            appendLine()
        }
    }

    private fun buildRealisticMarkdownSample(repeats: Int = 18): String = buildString {
        appendLine("# Architecture Plan")
        appendLine()
        appendLine("> Keep functions small, immutable, and easy to test across layers.")
        appendLine()
        repeat(repeats) { idx ->
            appendLine("## Section $idx: State Management")
            appendLine("Use **StateFlow** with *immutable* snapshots and `collectAsStateWithLifecycle()`.")
            appendLine("- Validate input parameters for step $idx")
            appendLine("1. Emit `UiState.Success` after loading items")
            appendLine("---")
            appendLine("```kotlin")
            appendLine("fun loadItems$idx(limit: Int = 20): List<String> {")
            appendLine("    // Sample snippet $idx")
            appendLine("    return List(limit) { \"item-\$it\" }")
            appendLine("}")
            appendLine("```")
            appendLine()
        }
    }

    private fun measureMedianMs(warmup: Int = 3, iterations: Int = 10, block: () -> Unit): Double {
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
    fun benchmark_hotPaths() {
        val kotlinCode = buildRealisticKotlinSample(28)
        val kotlinVariants = List(20) { i -> "$kotlinCode\n// variant $i\n" }
        val jsonSample = buildString {
            appendLine("{")
            repeat(120) { i ->
                val comma = if (i < 119) "," else ""
                appendLine("""  "field_$i": {"enabled": true, "count": $i, "label": "Value $i"}$comma""")
            }
            appendLine("}")
        }
        val markdownSample = buildRealisticMarkdownSample(18)
        val streamingChunks = List(220) { n ->
            buildString {
                if (n < 40) {
                    append("<think>")
                    repeat(n + 1) { append("checking state ") }
                } else {
                    append("<think>verified state transitions and recomposition safety</think>\n")
                    repeat(n - 39) { append("Step $it: update Compose card layout with **clean** spacing and `dp` units. ") }
                }
            }
        }

        // Workspace with 150 nested files
        val wsDir = tempFolder.newFolder("bench_ws")
        val workspace = BotFileWorkspace(wsDir)
        for (i in 0 until 150) {
            val sub = "src/module_${i % 10}"
            workspace.writeFile(
                threadId = "bench-bot",
                relativePath = "$sub/file_$i.kt",
                content = "package bench\nval x$i = $i\n",
                scope = FileScope.BOT
            )
        }

        // 1. True cold uncached Syntax Highlighting (20 distinct ~12 KB Kotlin files)
        var totalSpans = 0
        val syntaxColdUncachedMs = measureMedianMs(warmup = 2, iterations = 7) {
            SyntaxHighlighter.clearCache()
            kotlinVariants.forEach { src ->
                totalSpans += SyntaxHighlighter.highlight(src, CodeLanguage.KOTLIN, SyntaxPalette.Dark).spanStyles.size
            }
        }

        // 2. Repeated Syntax Highlighting (same file, simulating cursor blink / recomposition)
        val syntaxRepeatMs = measureMedianMs(warmup = 3, iterations = 10) {
            repeat(40) {
                totalSpans += SyntaxHighlighter.highlight(kotlinCode, CodeLanguage.KOTLIN, SyntaxPalette.Dark).spanStyles.size
            }
        }

        // 3. True cold uncached JSON Highlighting (30 runs)
        val jsonColdUncachedMs = measureMedianMs(warmup = 2, iterations = 8) {
            repeat(30) {
                SyntaxHighlighter.clearCache()
                totalSpans += SyntaxHighlighter.highlight(jsonSample, CodeLanguage.JSON, SyntaxPalette.Dark).spanStyles.size
            }
        }

        // 4. True cold uncached Markdown parsing (40 ~10 KB documents)
        val mdVariants = List(40) { i -> "$markdownSample\nParagraph update $i." }
        var totalBlocks = 0
        val markdownColdUncachedMs = measureMedianMs(warmup = 2, iterations = 8) {
            MarkdownParser.clearCache()
            mdVariants.forEach { md ->
                totalBlocks += MarkdownParser.parse(md).size
            }
        }

        // 4b. Cached Markdown parsing (same 40 docs on recomposition)
        val markdownCachedMs = measureMedianMs(warmup = 2, iterations = 8) {
            mdVariants.forEach { md ->
                totalBlocks += MarkdownParser.parse(md).size
            }
        }

        // 5. Streaming pipeline (stripToolCallTags + extractThinkingFromRaw over 220 growing chunks)
        var totalVisibleChars = 0
        val streamPipelineMs = measureMedianMs(warmup = 2, iterations = 8) {
            streamingChunks.forEach { partial ->
                val stripped = AgentToolProtocol.stripToolCallTags(partial)
                val parsed = MessageThinkingHelper.extractThinkingFromRaw(stripped)
                totalVisibleChars += parsed.visibleContent.length
            }
        }

        // 6. Workspace listFiles (150 nested files, 20 calls) — cold uncached vs cached
        var totalEntries = 0
        val listFilesColdMs = measureMedianMs(warmup = 2, iterations = 7) {
            repeat(20) {
                workspace.invalidateListingCache("bench-bot", FileScope.BOT)
                totalEntries += workspace.listFiles("bench-bot", ".", FileScope.BOT, recursive = true).size
            }
        }
        val listFilesCachedMs = measureMedianMs(warmup = 2, iterations = 7) {
            repeat(20) {
                totalEntries += workspace.listFiles("bench-bot", ".", FileScope.BOT, recursive = true).size
            }
        }

        println("===== BENCHMARK RESULTS (HONEST COLD + CACHED) =====")
        println(String.format(Locale.US, "syntax_kotlin_cold_uncached_20x : %.3f ms (spans=%d)", syntaxColdUncachedMs, totalSpans))
        println(String.format(Locale.US, "syntax_kotlin_repeat_40x        : %.3f ms", syntaxRepeatMs))
        println(String.format(Locale.US, "syntax_json_cold_uncached_30x   : %.3f ms", jsonColdUncachedMs))
        println(String.format(Locale.US, "markdown_parse_cold_40x         : %.3f ms (blocks=%d)", markdownColdUncachedMs, totalBlocks))
        println(String.format(Locale.US, "markdown_parse_cached_40x       : %.3f ms", markdownCachedMs))
        println(String.format(Locale.US, "stream_think_strip_220x         : %.3f ms (chars=%d)", streamPipelineMs, totalVisibleChars))
        println(String.format(Locale.US, "workspace_list_cold_150f_20x    : %.3f ms (entries=%d)", listFilesColdMs, totalEntries))
        println(String.format(Locale.US, "workspace_list_cached_150f_20x  : %.3f ms", listFilesCachedMs))
        println("====================================================")

        assertTrue(totalSpans > 0)
        assertTrue(totalBlocks > 0)
        assertTrue(totalEntries > 0)
    }
}
