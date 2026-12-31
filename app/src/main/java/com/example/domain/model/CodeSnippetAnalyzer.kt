package com.example.domain.model

import java.util.Locale

data class CodeSnippetPayload(
    val languageTag: String?,
    val code: String
)

data class SnippetSymbol(
    val kind: String,
    val name: String,
    val line: Int
)

data class SnippetAnalysisReport(
    val languageLabel: String,
    val fileExtension: String,
    val mimeType: String,
    val suggestedFileName: String,
    val lineCount: Int,
    val nonEmptyLines: Int,
    val commentLines: Int,
    val charCount: Int,
    val complexityScore: Int,
    val complexityLabel: String,
    val imports: List<String>,
    val symbols: List<SnippetSymbol>,
    val urls: List<String>,
    val constants: List<String>,
    val detectedPatterns: List<String>,
    val securityHints: List<String>
)

/**
 * Pure-Kotlin static analyzer and export helper for generated code snippets.
 * Produces deterministic structural breakdowns, smart filenames, share text,
 * and structured prompts for deeper AI-assisted reverse engineering.
 */
object CodeSnippetAnalyzer {

    private val IMPORT_REGEX = Regex("""^\s*(?:import|from|using|#include)\s+([^\r\n;]+)""")
    private val TYPE_DECL_REGEX = Regex("""\b(class|interface|object|struct|enum\s+class|sealed\s+(?:class|interface))\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val FUNC_DECL_REGEX = Regex("""\b(?:fun|def|function|func)\s+([A-Za-z_][A-Za-z0-9_]*)\s*[<(]""")
    private val JAVA_METHOD_REGEX = Regex("""^\s*(?:public|private|protected|static|final|synchronized|\s)+[A-Za-z0-9_<>,\[\]]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    private val URL_REGEX = Regex("""https?://[^\s"'`<>)\]]+""")
    private val HEX_CONST_REGEX = Regex("""\b0x[0-9a-fA-F_]{2,}\b""")
    private val BRANCH_TOKEN_REGEX = Regex("""\b(?:if|else|when|switch|case|for|while|catch|try|except|elif)\b|&&|\|\|""")
    private val SECRET_HINT_REGEX = Regex("""(?i)\b(?:api[_-]?key|secret|token|password|passwd|private[_-]?key)\s*[:=]\s*["'][^"']{6,}["']""")
    private val SANITIZE_FILE_REGEX = Regex("[^A-Za-z0-9_\\-]")

    fun resolveExtension(languageTag: String?): String = when (normalizeTag(languageTag)) {
        "kt", "kotlin", "kts" -> "kt"
        "java" -> "java"
        "js", "javascript", "mjs" -> "js"
        "ts", "typescript" -> "ts"
        "py", "python" -> "py"
        "json", "jsonl" -> "json"
        "xml", "manifest" -> "xml"
        "html", "htm" -> "html"
        "svg" -> "svg"
        "sh", "bash", "zsh", "shell", "console" -> "sh"
        "c" -> "c"
        "h", "hpp" -> "h"
        "cpp", "cc", "cxx" -> "cpp"
        "md", "markdown" -> "md"
        "sql" -> "sql"
        "yaml", "yml" -> "yml"
        "gradle" -> "gradle"
        else -> "txt"
    }

    fun resolveMimeType(extension: String): String = when (extension.lowercase(Locale.ROOT)) {
        "json" -> "application/json"
        "xml", "svg" -> "text/xml"
        "html" -> "text/html"
        "md" -> "text/markdown"
        else -> "text/plain"
    }

    fun resolveLanguageLabel(languageTag: String?): String {
        val norm = normalizeTag(languageTag)
        return when (norm) {
            "kt", "kotlin", "kts" -> "Kotlin"
            "java" -> "Java"
            "js", "javascript", "mjs" -> "JavaScript"
            "ts", "typescript" -> "TypeScript"
            "py", "python" -> "Python"
            "json", "jsonl" -> "JSON"
            "xml", "manifest" -> "XML"
            "html", "htm" -> "HTML"
            "svg" -> "SVG"
            "sh", "bash", "zsh", "shell", "console" -> "Shell"
            "c", "cpp", "cc", "cxx", "h", "hpp" -> "C/C++"
            "md", "markdown" -> "Markdown"
            "sql" -> "SQL"
            "yaml", "yml" -> "YAML"
            else -> if (norm.isNotBlank()) norm.uppercase(Locale.ROOT) else "Text"
        }
    }

    fun suggestFileName(languageTag: String?, code: String): String {
        val ext = resolveExtension(languageTag)
        val typeMatch = TYPE_DECL_REGEX.find(code)?.groupValues?.getOrNull(2)
        val funcMatch = FUNC_DECL_REGEX.find(code)?.groupValues?.getOrNull(1)
        val baseRaw = typeMatch ?: funcMatch ?: "snippet"
        val safeBase = baseRaw
            .replace(SANITIZE_FILE_REGEX, "_")
            .trim('_')
            .take(40)
            .ifBlank { "snippet" }
        return "$safeBase.$ext"
    }

    fun formatForShare(
        languageTag: String?,
        code: String,
        includeMarkdownFence: Boolean
    ): String {
        if (!includeMarkdownFence) return code
        val fenceTag = normalizeTag(languageTag)
        return "```$fenceTag\n$code\n```"
    }

    fun analyze(languageTag: String?, code: String): SnippetAnalysisReport {
        val ext = resolveExtension(languageTag)
        val mime = resolveMimeType(ext)
        val label = resolveLanguageLabel(languageTag)
        val lines = if (code.isEmpty()) emptyList() else code.replace("\r\n", "\n").split('\n')
        val lineCount = lines.size
        var nonEmptyLines = 0
        var commentLines = 0
        var inBlockComment = false

        val imports = LinkedHashSet<String>()
        val symbols = mutableListOf<SnippetSymbol>()
        val isJavaLike = ext == "java" || ext == "js" || ext == "ts"

        for ((index, rawLine) in lines.withIndex()) {
            val trimmed = rawLine.trim()
            if (trimmed.isNotEmpty()) nonEmptyLines++

            if (inBlockComment) {
                commentLines++
                if ("*/" in trimmed) inBlockComment = false
                continue
            }
            if (trimmed.startsWith("/*")) {
                commentLines++
                if ("*/" !in trimmed) inBlockComment = true
                continue
            }
            if (trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("<!--") || trimmed.startsWith("-- ")) {
                commentLines++
                continue
            }

            if (imports.size < 25) {
                IMPORT_REGEX.find(rawLine)?.groupValues?.getOrNull(1)?.trim()?.let { imp ->
                    if (imp.isNotEmpty()) imports.add(imp.take(80))
                }
            }

            if (symbols.size < 40) {
                TYPE_DECL_REGEX.find(rawLine)?.let { m ->
                    val kind = m.groupValues[1].replaceFirstChar { it.uppercaseChar() }
                    symbols.add(SnippetSymbol(kind = kind, name = m.groupValues[2], line = index + 1))
                }
                FUNC_DECL_REGEX.find(rawLine)?.let { m ->
                    symbols.add(SnippetSymbol(kind = "Function", name = m.groupValues[1], line = index + 1))
                } ?: if (isJavaLike) {
                    JAVA_METHOD_REGEX.find(rawLine)?.let { m ->
                        val name = m.groupValues[1]
                        if (name !in setOf("if", "for", "while", "switch", "catch")) {
                            symbols.add(SnippetSymbol(kind = "Method", name = name, line = index + 1))
                        }
                    }
                } else {
                    Unit
                }
            }
        }

        val complexityScore = 1 + BRANCH_TOKEN_REGEX.findAll(code).count()
        val complexityLabel = when {
            complexityScore <= 5 -> "Low"
            complexityScore <= 14 -> "Moderate"
            else -> "High"
        }

        val urls = URL_REGEX.findAll(code).map { it.value }.distinct().take(12).toList()
        val constants = HEX_CONST_REGEX.findAll(code).map { it.value }.distinct().take(12).toList()

        val lower = code.lowercase(Locale.ROOT)
        val patterns = buildList {
            if (anyContains(lower, "okhttp", "retrofit", "httpurlconnection", "fetch(", "curl ", "requests.", "https://", "http://")) {
                add("Network / HTTP")
            }
            if (anyContains(lower, "coroutine", "suspend ", "launch(", "async", "await ", "flow<", "stateflow", "thread(")) {
                add("Async / Concurrency")
            }
            if (anyContains(lower, "@composable", "scaffold(", "lazycolumn", "remember(", "modifier.")) {
                add("Compose UI")
            }
            if (anyContains(lower, "base64", "sha256", "sha-256", "cipher", "aes", "hmac", "hashlib", "messagedigest")) {
                add("Crypto / Encoding")
            }
            if (anyContains(lower, "file(", "open(", "readtext", "writetext", "inputstream", "sharedpreferences", "datastore")) {
                add("File / Storage I/O")
            }
            if (anyContains(lower, "select ", "insert ", "update ", "delete from", "roomdatabase", "@dao", "@entity")) {
                add("Database / SQL")
            }
            if (anyContains(lower, "jsonobject", "json.loads", "json.dumps", "@serializable", "gson", "moshi")) {
                add("JSON / Serialization")
            }
            if (anyContains(lower, "runtime.getruntime", "processbuilder", "subprocess", "eval(", "exec(", "class.forname", "getdeclaredmethod")) {
                add("Dynamic Exec / Reflection")
            }
        }

        val securityHints = buildList {
            if (SECRET_HINT_REGEX.containsMatchIn(code)) {
                add("Possible hardcoded secret/token literal detected.")
            }
            if (urls.any { it.startsWith("http://") && !it.contains("127.0.0.1") && !it.contains("localhost") }) {
                add("Plaintext HTTP endpoint detected (prefer HTTPS).")
            }
            if (anyContains(lower, "runtime.getruntime", "processbuilder", "subprocess", "eval(", "exec(")) {
                add("Dynamic execution call found — validate untrusted inputs.")
            }
            if (anyContains(lower, "select ", "delete from") && anyContains(code, "\$", "%s", " + ")) {
                add("Check dynamic SQL queries for parameterization.")
            }
            if (anyContains(lower, "trustmanager", "allowallhostnameverifier", "verify=false")) {
                add("Possible TLS certificate verification bypass.")
            }
        }

        return SnippetAnalysisReport(
            languageLabel = label,
            fileExtension = ext,
            mimeType = mime,
            suggestedFileName = suggestFileName(languageTag, code),
            lineCount = lineCount,
            nonEmptyLines = nonEmptyLines,
            commentLines = commentLines,
            charCount = code.length,
            complexityScore = complexityScore,
            complexityLabel = complexityLabel,
            imports = imports.toList(),
            symbols = symbols,
            urls = urls,
            constants = constants,
            detectedPatterns = patterns,
            securityHints = securityHints
        )
    }

    fun buildReverseEngineerPrompt(
        languageTag: String?,
        code: String,
        report: SnippetAnalysisReport
    ): String {
        val fenceTag = normalizeTag(languageTag)
        return buildString {
            appendLine("Reverse engineer and explain this ${report.languageLabel} snippet thoroughly:")
            appendLine("1. High-level purpose and step-by-step control flow")
            appendLine("2. Key inputs, outputs, state transitions, and dependencies")
            appendLine("3. Potential edge cases, bugs, performance bottlenecks, or security risks")
            appendLine("4. Concrete refactoring or improvement suggestions")
            if (report.detectedPatterns.isNotEmpty()) {
                appendLine()
                appendLine("Detected patterns: ${report.detectedPatterns.joinToString(", ")}")
            }
            appendLine()
            appendLine("```$fenceTag")
            appendLine(code)
            append("```")
        }
    }

    private fun anyContains(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }

    private fun normalizeTag(languageTag: String?): String =
        languageTag?.trim()?.lowercase(Locale.ROOT).orEmpty()
}
