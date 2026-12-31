package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.util.LinkedHashMap
import java.util.Locale

enum class CodeLanguage(val label: String) {
    PLAIN("Text"),
    KOTLIN("Kotlin"),
    JAVA("Java"),
    JSON("JSON"),
    XML("XML"),
    SHELL("Shell"),
    PYTHON("Python"),
    C_CPP("C/C++"),
    SQL("SQL"),
    MARKDOWN("Markdown")
}

data class SyntaxPalette(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val type: Color,
    val annotation: Color,
    val key: Color,
    val tag: Color
) {
    companion object {
        val Dark = SyntaxPalette(
            keyword = Color(0xFFFF7B72),
            string = Color(0xFFA5D6FF),
            comment = Color(0xFF8B949E),
            number = Color(0xFF79C0FF),
            type = Color(0xFFFFA657),
            annotation = Color(0xFFD2A8FF),
            key = Color(0xFF7EE787),
            tag = Color(0xFF7EE787)
        )

        val Light = SyntaxPalette(
            keyword = Color(0xFFCF222E),
            string = Color(0xFF0A3069),
            comment = Color(0xFF6E7781),
            number = Color(0xFF0550AE),
            type = Color(0xFF953800),
            annotation = Color(0xFF8250DF),
            key = Color(0xFF116329),
            tag = Color(0xFF116329)
        )
    }
}

private class SyntaxStyleSet(palette: SyntaxPalette) {
    val keyword = SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
    val string = SpanStyle(color = palette.string)
    val comment = SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
    val number = SpanStyle(color = palette.number)
    val type = SpanStyle(color = palette.type)
    val annotation = SpanStyle(color = palette.annotation)
    val key = SpanStyle(color = palette.key, fontWeight = FontWeight.Medium)
    val tag = SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium)
    val mdHeading = SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold)
    val mdBold = SpanStyle(color = palette.type, fontWeight = FontWeight.SemiBold)
    val mdComment = SpanStyle(color = palette.comment)
}

private data class HighlightCacheKey(
    val code: String,
    val language: CodeLanguage,
    val palette: SyntaxPalette
)

/**
 * High-performance single-pass O(N) syntax highlighter with zero regex backtracking,
 * non-overlapping SpanStyles (keywords inside strings/comments stay accurately colored),
 * pre-allocated SpanStyle instances, and a bounded LRU cache.
 */
object SyntaxHighlighter {

    private const val MAX_HIGHLIGHT_CHARS = 32_000
    private const val MAX_CACHE_ENTRIES = 64

    private val styleCache = object : LinkedHashMap<SyntaxPalette, SyntaxStyleSet>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SyntaxPalette, SyntaxStyleSet>?): Boolean =
            size > 8
    }

    private val highlightCache = object : LinkedHashMap<HighlightCacheKey, AnnotatedString>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<HighlightCacheKey, AnnotatedString>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private fun stylesFor(palette: SyntaxPalette): SyntaxStyleSet = synchronized(styleCache) {
        styleCache.getOrPut(palette) { SyntaxStyleSet(palette) }
    }

    fun detectLanguage(filePath: String?): CodeLanguage {
        val ext = filePath
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return when (ext) {
            "kt", "kts" -> CodeLanguage.KOTLIN
            "java" -> CodeLanguage.JAVA
            "json", "jsonl" -> CodeLanguage.JSON
            "xml", "html", "svg", "manifest" -> CodeLanguage.XML
            "sh", "bash", "zsh", "env", "conf", "cfg" -> CodeLanguage.SHELL
            "py" -> CodeLanguage.PYTHON
            "c", "h", "cpp", "cc", "hpp", "cxx" -> CodeLanguage.C_CPP
            "md", "markdown" -> CodeLanguage.MARKDOWN
            "sql", "sqlite" -> CodeLanguage.SQL
            "js", "ts", "mjs" -> CodeLanguage.JAVA
            else -> CodeLanguage.PLAIN
        }
    }

    /**
     * Lightweight heuristic language detector for untagged code blocks
     * (e.g. blocks pasted with ''' ... ''' or ``` ... ``` without a language tag).
     */
    fun detectLanguageFromContent(code: String): CodeLanguage {
        val sample = code.trim()
        if (sample.isEmpty()) return CodeLanguage.PLAIN
        val first = sample[0]
        // JSON object or array
        if ((first == '{' || first == '[') &&
            (sample.endsWith("}") || sample.endsWith("]")) &&
            sample.contains(':') && sample.contains('"')
        ) {
            return CodeLanguage.JSON
        }
        // XML / HTML / SVG
        if (first == '<' && (sample.contains("</") || sample.contains("/>") || sample.startsWith("<?xml", ignoreCase = true) || sample.startsWith("<!DOCTYPE", ignoreCase = true))) {
            return CodeLanguage.XML
        }
        // Shell shebang or common shell commands
        if (sample.startsWith("#!/") && (sample.contains("sh") || sample.contains("bash") || sample.contains("zsh"))) {
            return CodeLanguage.SHELL
        }
        if (sample.startsWith("#!/") && sample.contains("python")) {
            return CodeLanguage.PYTHON
        }
        val lower = sample.take(1200).lowercase(Locale.ROOT)
        // Kotlin strong markers
        var ktScore = 0
        if (sample.contains("fun ") && sample.contains("(")) ktScore += 2
        if (sample.contains("val ") || sample.contains("var ")) ktScore += 1
        if (sample.contains("@Composable") || sample.contains("data class ") || sample.contains("sealed ")) ktScore += 2
        if (sample.contains("println(") || sample.contains("override fun ")) ktScore += 2
        if (ktScore >= 2) return CodeLanguage.KOTLIN

        // Python strong markers
        var pyScore = 0
        if (sample.contains("def ") && sample.contains(":")) pyScore += 2
        if (sample.contains("elif ") || sample.contains("self.") || sample.contains("print(")) pyScore += 1
        if (sample.contains("import ") && !sample.contains(";")) pyScore += 1
        if (sample.contains("from ") && sample.contains(" import ")) pyScore += 2
        if (sample.contains("if __name__")) pyScore += 3
        if (pyScore >= 2) return CodeLanguage.PYTHON

        // SQL strong markers
        var sqlScore = 0
        if (lower.contains("select ") && lower.contains(" from ")) sqlScore += 3
        if (lower.contains("insert into ") || lower.contains("update ") && lower.contains(" set ")) sqlScore += 2
        if (lower.contains("create table ") || lower.contains("alter table ") || lower.contains("drop table ")) sqlScore += 3
        if (lower.contains(" where ") || lower.contains(" join ") || lower.contains(" group by ")) sqlScore += 1
        if (sqlScore >= 3) return CodeLanguage.SQL

        // C / C++ strong markers
        if (sample.contains("#include <") || sample.contains("#include \"") || sample.contains("std::") ||
            (sample.contains("int main(") && sample.contains(";"))
        ) {
            return CodeLanguage.C_CPP
        }

        // Java / JS / TS strong markers
        var javaJsScore = 0
        if (sample.contains("public class ") || sample.contains("System.out.println")) javaJsScore += 3
        if (sample.contains("function ") && sample.contains("{")) javaJsScore += 2
        if (sample.contains("const ") || sample.contains("let ") || sample.contains("console.log(")) javaJsScore += 2
        if (sample.contains("export default ") || sample.contains("=> {")) javaJsScore += 2
        if (javaJsScore >= 2) return CodeLanguage.JAVA

        // Shell commands
        var shScore = 0
        val firstLine = sample.substringBefore('\n').trim()
        if (firstLine.startsWith("$ ") || firstLine.startsWith("git ") || firstLine.startsWith("curl ") ||
            firstLine.startsWith("adb ") || firstLine.startsWith("./gradlew ") || firstLine.startsWith("npm ") ||
            firstLine.startsWith("pip ") || firstLine.startsWith("chmod ") || firstLine.startsWith("export ") ||
            firstLine.startsWith("sudo ")
        ) {
            shScore += 2
        }
        if (sample.contains(" && ") || sample.contains(" | grep ") || sample.contains("echo ")) shScore += 1
        if (shScore >= 2) return CodeLanguage.SHELL

        // Markdown
        if (sample.startsWith("# ") || sample.startsWith("## ") || sample.contains("\n## ")) {
            return CodeLanguage.MARKDOWN
        }

        return CodeLanguage.PLAIN
    }

    private val kotlinKeywords = hashSetOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else",
        "when", "for", "while", "do", "return", "break", "continue", "in", "is", "as", "null",
        "true", "false", "this", "super", "private", "public", "protected", "internal", "open",
        "override", "abstract", "sealed", "data", "enum", "companion", "suspend", "inline",
        "try", "catch", "finally", "throw", "by", "lazy", "lateinit", "const", "typealias"
    )
    private val javaKeywords = hashSetOf(
        "package", "import", "class", "interface", "enum", "extends", "implements", "public",
        "private", "protected", "static", "final", "abstract", "void", "return", "if", "else",
        "switch", "case", "default", "for", "while", "do", "new", "try", "catch", "finally",
        "throw", "throws", "null", "true", "false", "this", "super", "instanceof", "synchronized",
        "const", "let", "function", "async", "await", "export", "from", "typeof"
    )
    private val pythonKeywords = hashSetOf(
        "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while", "return",
        "yield", "try", "except", "finally", "raise", "with", "lambda", "and", "or", "not",
        "in", "is", "None", "True", "False", "pass", "break", "continue", "global", "async", "await"
    )
    private val cKeywords = hashSetOf(
        "include", "define", "ifdef", "ifndef", "endif", "if", "else", "for", "while", "do",
        "switch", "case", "default", "return", "break", "continue", "struct", "union", "enum",
        "typedef", "const", "static", "extern", "volatile", "void", "unsigned", "signed",
        "sizeof", "NULL", "nullptr", "true", "false", "class", "public", "private", "namespace"
    )
    private val shellKeywords = hashSetOf(
        "if", "then", "else", "elif", "fi", "for", "do", "done", "while", "case", "esac",
        "function", "export", "local", "return", "exit", "echo", "printf", "cd", "ls", "grep",
        "sed", "awk", "cat", "chmod", "curl", "python3", "git", "gradle", "true", "false"
    )
    private val sqlKeywords = hashSetOf(
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
        "CREATE", "TABLE", "ALTER", "DROP", "INDEX", "VIEW", "JOIN", "INNER", "LEFT",
        "RIGHT", "OUTER", "FULL", "ON", "AND", "OR", "NOT", "NULL", "IS", "IN", "AS",
        "ORDER", "BY", "GROUP", "HAVING", "LIMIT", "OFFSET", "DISTINCT", "COUNT", "SUM",
        "AVG", "MIN", "MAX", "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "UNIQUE", "DEFAULT",
        "UNION", "ALL", "CASE", "WHEN", "THEN", "ELSE", "END", "EXISTS", "BETWEEN", "LIKE",
        "ASC", "DESC", "BEGIN", "COMMIT", "ROLLBACK"
    )

    fun clearCache() {
        synchronized(highlightCache) { highlightCache.clear() }
    }

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette
    ): AnnotatedString {
        if (language == CodeLanguage.PLAIN || code.isEmpty() || code.length > MAX_HIGHLIGHT_CHARS) {
            return AnnotatedString(code)
        }

        val cacheKey = HighlightCacheKey(code, language, palette)
        synchronized(highlightCache) {
            highlightCache[cacheKey]?.let { return it }
        }

        val styles = stylesFor(palette)
        val builder = AnnotatedString.Builder(code)

        when (language) {
            CodeLanguage.KOTLIN -> scanCLike(code, builder, styles, kotlinKeywords, hashIsDirective = false, tripleQuotes = true)
            CodeLanguage.JAVA -> scanCLike(code, builder, styles, javaKeywords, hashIsDirective = false, tripleQuotes = false)
            CodeLanguage.C_CPP -> scanCLike(code, builder, styles, cKeywords, hashIsDirective = true, tripleQuotes = false)
            CodeLanguage.PYTHON -> scanPython(code, builder, styles)
            CodeLanguage.SHELL -> scanShell(code, builder, styles)
            CodeLanguage.JSON -> scanJson(code, builder, styles)
            CodeLanguage.XML -> scanXml(code, builder, styles)
            CodeLanguage.SQL -> scanSql(code, builder, styles)
            CodeLanguage.MARKDOWN -> scanMarkdown(code, builder, styles)
            CodeLanguage.PLAIN -> Unit
        }

        val result = builder.toAnnotatedString()
        synchronized(highlightCache) {
            highlightCache[cacheKey] = result
        }
        return result
    }

    private fun scanCLike(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet,
        keywords: HashSet<String>,
        hashIsDirective: Boolean,
        tripleQuotes: Boolean
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]
            when {
                // Line comment //
                ch == '/' && i + 1 < len && code[i + 1] == '/' -> {
                    val end = findLineEnd(code, i + 2)
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                // Block comment /* ... */
                ch == '/' && i + 1 < len && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else len
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                // Preprocessor directive (#include, #define, etc.)
                hashIsDirective && ch == '#' -> {
                    val end = findLineEnd(code, i + 1)
                    builder.addStyle(styles.annotation, i, end)
                    i = end
                }
                // Triple-quoted raw string """..."""
                tripleQuotes && ch == '"' && i + 2 < len && code[i + 1] == '"' && code[i + 2] == '"' -> {
                    val close = code.indexOf("\"\"\"", i + 3)
                    val end = if (close >= 0) close + 3 else len
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                // Quoted string or char literal
                ch == '"' || ch == '\'' -> {
                    val end = scanQuoted(code, i, ch)
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                // Annotation @Composable
                ch == '@' && i + 1 < len && isIdentStart(code[i + 1]) -> {
                    val end = scanIdentEnd(code, i + 2)
                    builder.addStyle(styles.annotation, i, end)
                    i = end
                }
                // Identifier / keyword / Type
                isIdentStart(ch) -> {
                    val end = scanIdentEnd(code, i + 1)
                    val tokenLen = end - i
                    if (ch.isUpperCase() && tokenLen > 1) {
                        val word = code.substring(i, end)
                        if (word in keywords) {
                            builder.addStyle(styles.keyword, i, end)
                        } else {
                            builder.addStyle(styles.type, i, end)
                        }
                    } else if (tokenLen in 2..12) {
                        val word = code.substring(i, end)
                        if (word in keywords) {
                            builder.addStyle(styles.keyword, i, end)
                        }
                    }
                    i = end
                }
                // Number literal
                ch.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    builder.addStyle(styles.number, i, end)
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun scanPython(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]
            when {
                ch == '#' -> {
                    val end = findLineEnd(code, i + 1)
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                (ch == '"' || ch == '\'') && i + 2 < len && code[i + 1] == ch && code[i + 2] == ch -> {
                    val delim = if (ch == '"') "\"\"\"" else "'''"
                    val close = code.indexOf(delim, i + 3)
                    val end = if (close >= 0) close + 3 else len
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                ch == '"' || ch == '\'' -> {
                    val end = scanQuoted(code, i, ch)
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                ch == '@' && i + 1 < len && isIdentStart(code[i + 1]) -> {
                    val end = scanIdentEnd(code, i + 2)
                    builder.addStyle(styles.annotation, i, end)
                    i = end
                }
                isIdentStart(ch) -> {
                    val end = scanIdentEnd(code, i + 1)
                    val tokenLen = end - i
                    val word = code.substring(i, end)
                    when {
                        word in pythonKeywords -> builder.addStyle(styles.keyword, i, end)
                        ch.isUpperCase() && tokenLen > 1 -> builder.addStyle(styles.type, i, end)
                    }
                    i = end
                }
                ch.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    builder.addStyle(styles.number, i, end)
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun scanShell(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]
            when {
                ch == '#' -> {
                    val end = findLineEnd(code, i + 1)
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                ch == '"' || ch == '\'' -> {
                    val end = scanQuoted(code, i, ch)
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                ch == '$' && i + 1 < len -> {
                    val next = code[i + 1]
                    val end = when {
                        next == '{' -> {
                            val close = code.indexOf('}', i + 2)
                            if (close >= 0) close + 1 else len
                        }
                        isIdentStart(next) -> scanIdentEnd(code, i + 2)
                        else -> i + 1
                    }
                    if (end > i + 1) {
                        builder.addStyle(styles.annotation, i, end)
                    }
                    i = end
                }
                isIdentStart(ch) -> {
                    val end = scanIdentEnd(code, i + 1)
                    if (end - i in 2..10 && code.substring(i, end) in shellKeywords) {
                        builder.addStyle(styles.keyword, i, end)
                    }
                    i = end
                }
                ch.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    builder.addStyle(styles.number, i, end)
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun scanJson(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]
            when {
                ch == '"' -> {
                    val end = scanQuoted(code, i, '"')
                    var j = end
                    while (j < len && (code[j] == ' ' || code[j] == '\t')) j++
                    val isKey = j < len && code[j] == ':'
                    builder.addStyle(if (isKey) styles.key else styles.string, i, end)
                    i = end
                }
                ch.isDigit() || (ch == '-' && i + 1 < len && code[i + 1].isDigit()) -> {
                    val end = scanNumberEnd(code, if (ch == '-') i + 1 else i)
                    builder.addStyle(styles.number, i, end)
                    i = end
                }
                ch == 't' && code.startsWith("true", i) && isWordBoundaryAfter(code, i + 4) -> {
                    builder.addStyle(styles.keyword, i, i + 4)
                    i += 4
                }
                ch == 'f' && code.startsWith("false", i) && isWordBoundaryAfter(code, i + 5) -> {
                    builder.addStyle(styles.keyword, i, i + 5)
                    i += 5
                }
                ch == 'n' && code.startsWith("null", i) && isWordBoundaryAfter(code, i + 4) -> {
                    builder.addStyle(styles.keyword, i, i + 4)
                    i += 4
                }
                else -> i++
            }
        }
    }

    private fun scanXml(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        var inTag = false
        while (i < len) {
            val ch = code[i]
            when {
                ch == '<' && code.startsWith("<!--", i) -> {
                    val close = code.indexOf("-->", i + 4)
                    val end = if (close >= 0) close + 3 else len
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                ch == '<' && i + 1 < len -> {
                    var start = i + 1
                    if (code[start] == '/' || code[start] == '?' || code[start] == '!') start++
                    if (start < len && isIdentStart(code[start])) {
                        var end = start + 1
                        while (end < len && isXmlNameChar(code[end])) end++
                        builder.addStyle(styles.tag, i, end)
                        inTag = true
                        i = end
                    } else {
                        i++
                    }
                }
                inTag && ch == '>' -> {
                    inTag = false
                    i++
                }
                inTag && ch == '"' -> {
                    val end = scanQuoted(code, i, '"')
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                inTag && isIdentStart(ch) -> {
                    var end = i + 1
                    while (end < len && isXmlNameChar(code[end])) end++
                    var j = end
                    while (j < len && (code[j] == ' ' || code[j] == '\t')) j++
                    if (j < len && code[j] == '=') {
                        builder.addStyle(styles.type, i, end)
                    }
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun scanSql(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]
            when {
                ch == '-' && i + 1 < len && code[i + 1] == '-' -> {
                    val end = findLineEnd(code, i + 2)
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                ch == '/' && i + 1 < len && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else len
                    builder.addStyle(styles.comment, i, end)
                    i = end
                }
                ch == '\'' || ch == '"' -> {
                    val end = scanQuoted(code, i, ch)
                    builder.addStyle(styles.string, i, end)
                    i = end
                }
                ch.isDigit() -> {
                    val end = scanNumberEnd(code, i)
                    builder.addStyle(styles.number, i, end)
                    i = end
                }
                isIdentStart(ch) -> {
                    val end = scanIdentEnd(code, i + 1)
                    if (end - i in 2..12 && code.substring(i, end).uppercase(Locale.ROOT) in sqlKeywords) {
                        builder.addStyle(styles.keyword, i, end)
                    }
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun scanMarkdown(
        code: String,
        builder: AnnotatedString.Builder,
        styles: SyntaxStyleSet
    ) {
        val len = code.length
        var i = 0
        while (i < len) {
            val lineEnd = findLineEnd(code, i)
            val ch = code[i]
            if (ch == '#') {
                var hashes = i
                while (hashes < lineEnd && hashes - i < 6 && code[hashes] == '#') hashes++
                if (hashes < lineEnd && code[hashes] == ' ') {
                    builder.addStyle(styles.mdHeading, i, lineEnd)
                    i = if (lineEnd < len) lineEnd + 1 else len
                    continue
                }
            }
            if (ch == ';') {
                builder.addStyle(styles.mdComment, i, lineEnd)
                i = if (lineEnd < len) lineEnd + 1 else len
                continue
            }
            var j = i
            while (j < lineEnd) {
                val c = code[j]
                if (c == '`') {
                    val close = code.indexOf('`', j + 1)
                    if (close in (j + 2) until lineEnd) {
                        builder.addStyle(styles.string, j, close + 1)
                        j = close + 1
                        continue
                    }
                } else if (c == '*' && j + 1 < lineEnd && code[j + 1] == '*') {
                    val close = code.indexOf("**", j + 2)
                    if (close in (j + 3) until lineEnd) {
                        builder.addStyle(styles.mdBold, j, close + 2)
                        j = close + 2
                        continue
                    }
                }
                j++
            }
            i = if (lineEnd < len) lineEnd + 1 else len
        }
    }

    private fun findLineEnd(s: String, start: Int): Int {
        val idx = s.indexOf('\n', start)
        return if (idx >= 0) idx else s.length
    }

    private fun scanQuoted(s: String, start: Int, quote: Char): Int {
        val len = s.length
        var i = start + 1
        while (i < len) {
            val c = s[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) {
                return i + 1
            }
            if (c == '\n') {
                return i
            }
            i++
        }
        return len
    }

    private fun scanIdentEnd(s: String, start: Int): Int {
        val len = s.length
        var i = start
        while (i < len && isIdentPart(s[i])) i++
        return i
    }

    private fun scanNumberEnd(s: String, start: Int): Int {
        val len = s.length
        var i = start
        if (s[i] == '0' && i + 1 < len && (s[i + 1] == 'x' || s[i + 1] == 'X')) {
            i += 2
            while (i < len && (isHexDigit(s[i]) || s[i] == '_')) i++
            return i
        }
        while (i < len && (s[i].isDigit() || s[i] == '_')) i++
        if (i + 1 < len && s[i] == '.' && s[i + 1].isDigit()) {
            i++
            while (i < len && s[i].isDigit()) i++
        }
        if (i < len) {
            when (s[i]) {
                'f', 'F', 'd', 'D', 'l', 'L', 'u', 'U' -> i++
            }
        }
        return i
    }

    private fun isIdentStart(c: Char): Boolean =
        (c in 'a'..'z') || (c in 'A'..'Z') || c == '_'

    private fun isIdentPart(c: Char): Boolean =
        (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c == '_'

    private fun isXmlNameChar(c: Char): Boolean =
        isIdentPart(c) || c == ':' || c == '-'

    private fun isHexDigit(c: Char): Boolean =
        (c in '0'..'9') || (c in 'a'..'f') || (c in 'A'..'F')

    private fun isWordBoundaryAfter(s: String, index: Int): Boolean =
        index >= s.length || !isIdentPart(s[index])
}

class SyntaxVisualTransformation(
    private val language: CodeLanguage,
    private val palette: SyntaxPalette
) : VisualTransformation {
    private var lastText: String? = null
    private var lastResult: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val cached = lastResult
        if (cached != null && lastText == raw) {
            return cached
        }
        val highlighted = SyntaxHighlighter.highlight(raw, language, palette)
        return TransformedText(highlighted, OffsetMapping.Identity).also {
            lastText = raw
            lastResult = it
        }
    }
}
