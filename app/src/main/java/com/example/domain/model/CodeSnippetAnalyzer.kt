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

    private const val MAX_CACHE_ENTRIES = 64

    private data class AnalyzeCacheKey(
        val languageTag: String,
        val code: String
    )

    private val analyzeCache = object : LinkedHashMap<AnalyzeCacheKey, SnippetAnalysisReport>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AnalyzeCacheKey, SnippetAnalysisReport>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private val IMPORT_REGEX = Regex("""^\s*(?:import|from|using|#include)\s+([^\r\n;]+)""")
    private val TYPE_DECL_REGEX = Regex("""\b(class|interface|object|struct|enum\s+class|sealed\s+(?:class|interface))\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val FUNC_DECL_REGEX = Regex("""\b(?:fun|def|function|func)\s+([A-Za-z_][A-Za-z0-9_]*)\s*[<(]""")
    private val JAVA_METHOD_REGEX = Regex("""^\s*(?:public|private|protected|static|final|synchronized|\s)+[A-Za-z0-9_<>,\[\]]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    private val SECRET_HINT_REGEX = Regex("""(?i)\b(?:api[_-]?key|secret|token|password|passwd|private[_-]?key)\s*[:=]\s*["'][^"']{6,}["']""")
    private val SANITIZE_FILE_REGEX = Regex("[^A-Za-z0-9_\\-]")

    private val BRANCH_KEYWORDS = hashSetOf(
        "if", "else", "when", "switch", "case", "for", "while", "catch", "try", "except", "elif"
    )
    private val JAVA_SKIP_METHODS = hashSetOf("if", "for", "while", "switch", "catch")

    private val IMPORT_KEYWORDS = hashSetOf("import", "from", "using")
    private val TYPE_KEYWORDS = hashSetOf("class", "interface", "object", "struct")
    private val FUNC_KEYWORDS = hashSetOf("fun", "def", "function", "func")
    private val ASYNC_WORDS = hashSetOf("coroutine", "suspend", "launch", "async", "await", "stateflow", "thread")
    private val NETWORK_WORDS = hashSetOf("okhttp", "retrofit", "httpurlconnection", "fetch", "curl", "requests")
    private val CRYPTO_WORDS = hashSetOf("base64", "sha256", "cipher", "aes", "hmac", "hashlib", "messagedigest")
    private val FILE_WORDS = hashSetOf("file", "open", "readtext", "writetext", "inputstream", "sharedpreferences", "datastore")
    private val DB_WORDS = hashSetOf("select", "insert", "update", "roomdatabase", "dao", "entity")
    private val JSON_WORDS = hashSetOf("jsonobject", "serializable", "gson", "moshi", "loads", "dumps")
    private val EXEC_WORDS = hashSetOf("processbuilder", "subprocess", "eval", "exec", "getruntime", "forname", "getdeclaredmethod")
    private val SECRET_WORDS = hashSetOf("apikey", "api_key", "secret", "token", "password", "passwd", "privatekey", "private_key")
    private val COMPOSE_WORDS = hashSetOf("composable", "scaffold", "lazycolumn", "remember", "modifier")
    private val TLS_WORDS = hashSetOf("trustmanager", "allowallhostnameverifier", "verify")

    fun clearCache() {
        synchronized(analyzeCache) { analyzeCache.clear() }
    }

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
        val funcMatch = if (typeMatch == null) FUNC_DECL_REGEX.find(code)?.groupValues?.getOrNull(1) else null
        return formatSuggestedFileName(typeMatch ?: funcMatch, ext)
    }

    private fun formatSuggestedFileName(symbolName: String?, ext: String): String {
        val baseRaw = symbolName ?: "snippet"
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
        val normTag = normalizeTag(languageTag)
        val cacheKey = AnalyzeCacheKey(normTag, code)
        synchronized(analyzeCache) {
            analyzeCache[cacheKey]?.let { return it }
        }

        val ext = resolveExtension(normTag)
        val mime = resolveMimeType(ext)
        val label = resolveLanguageLabel(normTag)
        val codeLen = code.length

        var lineCount = 0
        var nonEmptyLines = 0
        var commentLines = 0
        var inBlockComment = false
        var complexityScore = 1

        val imports = LinkedHashSet<String>()
        val symbols = ArrayList<SnippetSymbol>(16)
        val urls = LinkedHashSet<String>()
        val constants = LinkedHashSet<String>()
        val isJavaLike = ext == "java" || ext == "js" || ext == "ts"

        var hasSecretHint = false
        var hasNetwork = false
        var hasAsync = false
        var hasCompose = false
        var hasCrypto = false
        var hasFileIo = false
        var hasDatabase = false
        var hasJson = false
        var hasDynamicExec = false
        var hasTlsBypass = false
        var hasSqlInterpolation = false
        var sawDollarOrConcat = false
        var sawSelectOrDeleteFrom = false

        var pos = 0
        var lineIndex = 0
        while (pos < codeLen) {
            val nl = code.indexOf('\n', pos)
            val rawLineEnd = if (nl >= 0) nl else codeLen
            val lineEnd = if (rawLineEnd > pos && code[rawLineEnd - 1] == '\r') rawLineEnd - 1 else rawLineEnd
            val nextPos = if (nl >= 0) nl + 1 else codeLen
            lineCount++

            var trimStart = pos
            while (trimStart < lineEnd && (code[trimStart] == ' ' || code[trimStart] == '\t')) trimStart++
            var trimEnd = lineEnd
            while (trimEnd > trimStart && (code[trimEnd - 1] == ' ' || code[trimEnd - 1] == '\t')) trimEnd--

            val trimmedLen = trimEnd - trimStart
            var isCommentLine = false
            if (trimmedLen > 0) {
                nonEmptyLines++
                val first = code[trimStart]
                val second = if (trimStart + 1 < trimEnd) code[trimStart + 1] else '\u0000'
                isCommentLine = when {
                    inBlockComment -> {
                        if (indexOfCloseBlockComment(code, trimStart, trimEnd) >= 0) inBlockComment = false
                        true
                    }
                    first == '/' && second == '*' -> {
                        if (indexOfCloseBlockComment(code, trimStart + 2, trimEnd) < 0) inBlockComment = true
                        true
                    }
                    (first == '/' && second == '/') ||
                        first == '#' ||
                        (first == '<' && code.regionMatches(trimStart, "<!--", 0, 4, false)) ||
                        (first == '-' && second == '-' && trimStart + 2 < trimEnd && code[trimStart + 2] == ' ') -> true
                    else -> false
                }
                if (isCommentLine) commentLines++
            }

            // Single-pass scan for imports, declarations, branches, hex constants, URLs, and pattern keywords
            var lineHasAssign = false
            var lineHasQuote = false
            var lineMayHaveSecret = false
            var lineHasParen = false
            var lineHadSymbol = false

            var i = trimStart
            val lineNum = lineIndex + 1
            while (i < trimEnd) {
                val c = code[i]
                when {
                    c == '$' -> {
                        sawDollarOrConcat = true
                        i++
                    }
                    c == '=' || c == ':' -> {
                        lineHasAssign = true
                        i++
                    }
                    c == '"' || c == '\'' -> {
                        lineHasQuote = true
                        i++
                    }
                    c == '(' -> {
                        lineHasParen = true
                        i++
                    }
                    c == '+' && i + 1 < trimEnd && code[i + 1] == ' ' && i > trimStart && code[i - 1] == ' ' -> {
                        sawDollarOrConcat = true
                        i++
                    }
                    c == '%' && i + 1 < trimEnd && code[i + 1] == 's' -> {
                        sawDollarOrConcat = true
                        i += 2
                    }
                    c == '0' && i + 3 < trimEnd && (code[i + 1] == 'x' || code[i + 1] == 'X') &&
                        (i == trimStart || !isIdentPart(code[i - 1])) -> {
                        var end = i + 2
                        while (end < trimEnd && isHexOrUnderscore(code[end])) end++
                        if (end - (i + 2) >= 2 && (end >= trimEnd || !isIdentPart(code[end]))) {
                            if (constants.size < 12) constants.add(code.substring(i, end))
                        }
                        i = end
                    }
                    c == '&' && i + 1 < trimEnd && code[i + 1] == '&' -> {
                        complexityScore++
                        i += 2
                    }
                    c == '|' && i + 1 < trimEnd && code[i + 1] == '|' -> {
                        complexityScore++
                        i += 2
                    }
                    (c == 'h' || c == 'H') &&
                        (code.regionMatches(i, "https://", 0, 8, ignoreCase = true) ||
                            code.regionMatches(i, "http://", 0, 7, ignoreCase = true)) -> {
                        var end = i
                        while (end < trimEnd && !isUrlStopChar(code[end])) end++
                        if (urls.size < 12) urls.add(code.substring(i, end))
                        hasNetwork = true
                        i = end
                    }
                    isIdentStart(c) -> {
                        var end = i + 1
                        while (end < trimEnd && isIdentPart(code[end])) end++
                        val wordLen = end - i
                        if (wordLen in 2..24) {
                            val word = code.substring(i, end)
                            // Fast exact-case branch + declaration check
                            if (wordLen <= 6 && word in BRANCH_KEYWORDS) {
                                complexityScore++
                            }
                            if (!isCommentLine) {
                                if (i == trimStart && imports.size < 25 && word in IMPORT_KEYWORDS) {
                                    var impStart = end
                                    while (impStart < trimEnd && (code[impStart] == ' ' || code[impStart] == '\t')) impStart++
                                    var impEnd = impStart
                                    while (impEnd < trimEnd && code[impEnd] != ';') impEnd++
                                    while (impEnd > impStart && code[impEnd - 1].isWhitespace()) impEnd--
                                    if (impEnd > impStart) {
                                        imports.add(code.substring(impStart, minOf(impEnd, impStart + 80)))
                                    }
                                }
                                if (symbols.size < 40) {
                                    if (word in TYPE_KEYWORDS || (word == "enum" && code.regionMatches(end, " class", 0, 6, false))) {
                                        val isEnumClass = word == "enum"
                                        val kind = if (isEnumClass) "Enum class" else word.replaceFirstChar { it.uppercaseChar() }
                                        var ns = if (isEnumClass) end + 6 else end
                                        while (ns < trimEnd && (code[ns] == ' ' || code[ns] == '\t')) ns++
                                        if (ns < trimEnd && isIdentStart(code[ns])) {
                                            var ne = ns + 1
                                            while (ne < trimEnd && isIdentPart(code[ne])) ne++
                                            symbols.add(SnippetSymbol(kind = kind, name = code.substring(ns, ne), line = lineNum))
                                        }
                                    } else if (word in FUNC_KEYWORDS) {
                                        var ns = end
                                        while (ns < trimEnd && (code[ns] == ' ' || code[ns] == '\t')) ns++
                                        if (ns < trimEnd && isIdentStart(code[ns])) {
                                            var ne = ns + 1
                                            while (ne < trimEnd && isIdentPart(code[ne])) ne++
                                            var afterName = ne
                                            while (afterName < trimEnd && (code[afterName] == ' ' || code[afterName] == '\t')) afterName++
                                            if (afterName < trimEnd && (code[afterName] == '(' || code[afterName] == '<')) {
                                                symbols.add(SnippetSymbol(kind = "Function", name = code.substring(ns, ne), line = lineNum))
                                                lineHadSymbol = true
                                            }
                                        }
                                    }
                                }
                            }

                            // Lowercase once only when needed for pattern/security keyword sets
                            val lowerWord = if (hasUppercaseAscii(code, i, end)) word.lowercase(Locale.ROOT) else word
                            if (!hasNetwork && lowerWord in NETWORK_WORDS) hasNetwork = true
                            if (!hasAsync && lowerWord in ASYNC_WORDS) hasAsync = true
                            if (!hasCompose && lowerWord in COMPOSE_WORDS) hasCompose = true
                            if (!hasCrypto && lowerWord in CRYPTO_WORDS) hasCrypto = true
                            if (!hasFileIo && lowerWord in FILE_WORDS) hasFileIo = true
                            if (!hasDatabase && lowerWord in DB_WORDS) {
                                hasDatabase = true
                                if (lowerWord == "select") sawSelectOrDeleteFrom = true
                            }
                            if (lowerWord == "delete" && code.regionMatches(end, " from", 0, 5, true)) {
                                hasDatabase = true
                                sawSelectOrDeleteFrom = true
                            }
                            if (!hasJson && lowerWord in JSON_WORDS) hasJson = true
                            if (!hasDynamicExec && lowerWord in EXEC_WORDS) hasDynamicExec = true
                            if (!hasTlsBypass && lowerWord in TLS_WORDS) {
                                if (lowerWord != "verify" || code.regionMatches(end, "=false", 0, 6, true)) {
                                    hasTlsBypass = true
                                }
                            }
                            if (!hasSecretHint && !lineMayHaveSecret && lowerWord in SECRET_WORDS) {
                                lineMayHaveSecret = true
                            }
                        }
                        i = end
                    }
                    else -> i++
                }
            }

            if (!isCommentLine && isJavaLike && !lineHadSymbol && lineHasParen && symbols.size < 40) {
                val lineStr = code.substring(pos, lineEnd)
                JAVA_METHOD_REGEX.find(lineStr)?.let { m ->
                    val name = m.groupValues[1]
                    if (name !in JAVA_SKIP_METHODS) {
                        symbols.add(SnippetSymbol(kind = "Method", name = name, line = lineNum))
                    }
                }
            }

            if (!hasSecretHint && lineMayHaveSecret && lineHasAssign && lineHasQuote) {
                if (SECRET_HINT_REGEX.containsMatchIn(code.substring(trimStart, trimEnd))) {
                    hasSecretHint = true
                }
            }

            pos = nextPos
            lineIndex++
        }

        if (sawSelectOrDeleteFrom && sawDollarOrConcat) {
            hasSqlInterpolation = true
        }

        val complexityLabel = when {
            complexityScore <= 5 -> "Low"
            complexityScore <= 14 -> "Moderate"
            else -> "High"
        }

        val patterns = ArrayList<String>(8)
        if (hasNetwork) patterns.add("Network / HTTP")
        if (hasAsync) patterns.add("Async / Concurrency")
        if (hasCompose) patterns.add("Compose UI")
        if (hasCrypto) patterns.add("Crypto / Encoding")
        if (hasFileIo) patterns.add("File / Storage I/O")
        if (hasDatabase) patterns.add("Database / SQL")
        if (hasJson) patterns.add("JSON / Serialization")
        if (hasDynamicExec) patterns.add("Dynamic Exec / Reflection")

        val securityHints = ArrayList<String>(5)
        if (hasSecretHint) {
            securityHints.add("Possible hardcoded secret/token literal detected.")
        }
        if (urls.any { it.startsWith("http://", ignoreCase = true) && !it.contains("127.0.0.1") && !it.contains("localhost") }) {
            securityHints.add("Plaintext HTTP endpoint detected (prefer HTTPS).")
        }
        if (hasDynamicExec) {
            securityHints.add("Dynamic execution call found — validate untrusted inputs.")
        }
        if (hasSqlInterpolation) {
            securityHints.add("Check dynamic SQL queries for parameterization.")
        }
        if (hasTlsBypass) {
            securityHints.add("Possible TLS certificate verification bypass.")
        }

        // Reuse extracted symbols for suggestedFileName to eliminate duplicate regex scans
        val preferredSymbol = symbols.firstOrNull { it.kind != "Function" && it.kind != "Method" }?.name
            ?: symbols.firstOrNull { it.kind == "Function" }?.name
        val suggestedName = formatSuggestedFileName(preferredSymbol, ext)

        val report = SnippetAnalysisReport(
            languageLabel = label,
            fileExtension = ext,
            mimeType = mime,
            suggestedFileName = suggestedName,
            lineCount = lineCount,
            nonEmptyLines = nonEmptyLines,
            commentLines = commentLines,
            charCount = codeLen,
            complexityScore = complexityScore,
            complexityLabel = complexityLabel,
            imports = imports.toList(),
            symbols = symbols,
            urls = urls.toList(),
            constants = constants.toList(),
            detectedPatterns = patterns,
            securityHints = securityHints
        )

        synchronized(analyzeCache) {
            analyzeCache[cacheKey] = report
        }
        return report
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

    private fun indexOfCloseBlockComment(text: String, start: Int, end: Int): Int {
        var i = start
        val limit = end - 1
        while (i < limit) {
            if (text[i] == '*' && text[i + 1] == '/') return i
            i++
        }
        return -1
    }

    private fun hasUppercaseAscii(text: String, start: Int, end: Int): Boolean {
        var i = start
        while (i < end) {
            if (text[i] in 'A'..'Z') return true
            i++
        }
        return false
    }

    private fun isIdentStart(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z') || c == '_'
    private fun isIdentPart(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c == '_'
    private fun isHexOrUnderscore(c: Char): Boolean =
        (c in '0'..'9') || (c in 'a'..'f') || (c in 'A'..'F') || c == '_'
    private fun isUrlStopChar(c: Char): Boolean =
        c <= ' ' || c == '"' || c == '\'' || c == '`' || c == '<' || c == '>' || c == ')' || c == ']'

    private fun normalizeTag(languageTag: String?): String =
        languageTag?.trim()?.lowercase(Locale.ROOT).orEmpty()
}
