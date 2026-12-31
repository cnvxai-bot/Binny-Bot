package com.example

import com.example.domain.model.CodeSnippetAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeSnippetAnalyzerTest {

    @Test
    fun suggestFileName_usesPrimaryTypeOrFunctionAndMapsExtension() {
        val kotlinCode = """
            package com.example
            class OrderService {
                fun submit(): Boolean = true
            }
        """.trimIndent()
        assertEquals("OrderService.kt", CodeSnippetAnalyzer.suggestFileName("kotlin", kotlinCode))

        val pythonCode = """
            def parse_payload(raw):
                return raw.strip()
        """.trimIndent()
        assertEquals("parse_payload.py", CodeSnippetAnalyzer.suggestFileName("py", pythonCode))
        assertEquals("snippet.json", CodeSnippetAnalyzer.suggestFileName("json", """{"ok": true}"""))
    }

    @Test
    fun formatForShare_supportsRawAndMarkdownFenced() {
        val raw = "val x = 42"
        assertEquals(raw, CodeSnippetAnalyzer.formatForShare("kt", raw, includeMarkdownFence = false))
        assertEquals("```kt\nval x = 42\n```", CodeSnippetAnalyzer.formatForShare("kt", raw, includeMarkdownFence = true))
    }

    @Test
    fun analyze_extractsSymbolsImportsUrlsPatternsAndSecurityHints() {
        val sample = """
            import okhttp3.OkHttpClient
            // Fetch user profile
            suspend fun fetchProfile(url: String): String {
                val apiKey = "supersecret12345"
                val endpoint = "http://insecure.example.com/profile"
                val flag = 0x1F4A
                return if (url.isNotEmpty() && flag > 0) endpoint else url
            }
        """.trimIndent()

        val report = CodeSnippetAnalyzer.analyze("kotlin", sample)
        assertEquals("Kotlin", report.languageLabel)
        assertEquals("kt", report.fileExtension)
        assertEquals(1, report.commentLines)
        assertTrue(report.imports.contains("okhttp3.OkHttpClient"))
        assertTrue(report.symbols.any { it.name == "fetchProfile" && it.kind == "Function" })
        assertTrue(report.urls.contains("http://insecure.example.com/profile"))
        assertTrue(report.constants.contains("0x1F4A"))
        assertTrue(report.detectedPatterns.contains("Network / HTTP"))
        assertTrue(report.detectedPatterns.contains("Async / Concurrency"))
        assertTrue(report.securityHints.any { it.contains("secret", ignoreCase = true) })
        assertTrue(report.securityHints.any { it.contains("HTTP", ignoreCase = true) })
        assertTrue(report.complexityScore >= 3)
    }

    @Test
    fun buildReverseEngineerPrompt_includesLanguagePatternsAndCodeBlock() {
        val code = "def add(a, b):\n    return a + b"
        val report = CodeSnippetAnalyzer.analyze("python", code)
        val prompt = CodeSnippetAnalyzer.buildReverseEngineerPrompt("python", code, report)
        assertTrue(prompt.contains("Python"))
        assertTrue(prompt.contains("```python"))
        assertTrue(prompt.contains("def add(a, b):"))
    }
}
