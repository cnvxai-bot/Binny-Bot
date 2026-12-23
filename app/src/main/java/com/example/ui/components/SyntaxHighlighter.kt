package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.util.Locale

enum class CodeLanguage(val label: String) {
    PLAIN("Text"),
    KOTLIN("Kotlin"),
    JAVA("Java"),
    SMALI("Smali"),
    JSON("JSON"),
    XML("XML"),
    SHELL("Shell"),
    PYTHON("Python"),
    C_CPP("C/C++"),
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

object SyntaxHighlighter {

    fun detectLanguage(filePath: String?): CodeLanguage {
        val ext = filePath
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return when (ext) {
            "kt", "kts" -> CodeLanguage.KOTLIN
            "java" -> CodeLanguage.JAVA
            "smali" -> CodeLanguage.SMALI
            "json", "jsonl" -> CodeLanguage.JSON
            "xml", "html", "svg", "manifest" -> CodeLanguage.XML
            "sh", "bash", "zsh", "env", "conf", "cfg" -> CodeLanguage.SHELL
            "py" -> CodeLanguage.PYTHON
            "c", "h", "cpp", "cc", "hpp", "cxx" -> CodeLanguage.C_CPP
            "md", "markdown" -> CodeLanguage.MARKDOWN
            "js", "ts", "mjs" -> CodeLanguage.JAVA
            else -> CodeLanguage.PLAIN
        }
    }

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else",
        "when", "for", "while", "do", "return", "break", "continue", "in", "is", "as", "null",
        "true", "false", "this", "super", "private", "public", "protected", "internal", "open",
        "override", "abstract", "sealed", "data", "enum", "companion", "suspend", "inline",
        "try", "catch", "finally", "throw", "by", "lazy", "lateinit", "const", "typealias"
    )
    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements", "public",
        "private", "protected", "static", "final", "abstract", "void", "return", "if", "else",
        "switch", "case", "default", "for", "while", "do", "new", "try", "catch", "finally",
        "throw", "throws", "null", "true", "false", "this", "super", "instanceof", "synchronized",
        "const", "let", "function", "async", "await", "export", "from", "typeof"
    )
    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while", "return",
        "yield", "try", "except", "finally", "raise", "with", "lambda", "and", "or", "not",
        "in", "is", "None", "True", "False", "pass", "break", "continue", "global", "async", "await"
    )
    private val cKeywords = setOf(
        "include", "define", "ifdef", "ifndef", "endif", "if", "else", "for", "while", "do",
        "switch", "case", "default", "return", "break", "continue", "struct", "union", "enum",
        "typedef", "const", "static", "extern", "volatile", "void", "unsigned", "signed",
        "sizeof", "NULL", "nullptr", "true", "false", "class", "public", "private", "namespace"
    )
    private val shellKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "do", "done", "while", "case", "esac",
        "function", "export", "local", "return", "exit", "echo", "printf", "cd", "ls", "grep",
        "sed", "awk", "cat", "chmod", "curl", "python3", "adb", "frida", "true", "false"
    )

    private val numberRegex = Regex("""\b0x[0-9a-fA-F_]+\b|\b\d+(?:\.\d+)?[fFdDlLuU]?\b""")
    private val wordRegex = Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""")
    private val annotationRegex = Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
    private val smaliDirectiveRegex = Regex("""\.[a-z][a-z\-]*""")
    private val smaliRegisterRegex = Regex("""\b[vp]\d+\b""")
    private val smaliTypeRegex = Regex("""L[A-Za-z0-9_/$]+;""")
    private val jsonKeyRegex = Regex(""""(?:\\.|[^"\\])*"\s*:""")
    private val stringDoubleRegex = Regex(""""(?:\\.|[^"\\])*"""")
    private val stringSingleRegex = Regex("""'(?:\\.|[^'\\])*'""")
    private val blockCommentRegex = Regex("""/\*[\s\S]*?\*/""")
    private val slashLineCommentRegex = Regex("""//[^\n]*""")
    private val hashLineCommentRegex = Regex("""#[^\n]*""")
    private val semiLineCommentRegex = Regex(""";[^\n]*""")
    private val xmlTagRegex = Regex("""</?[A-Za-z_][A-Za-z0-9_:\-]*""")
    private val xmlAttrRegex = Regex("""\b[A-Za-z_][A-Za-z0-9_:\-]*(?=\s*=)""")
    private val mdHeadingRegex = Regex("""^#{1,6}\s[^\n]*""", RegexOption.MULTILINE)
    private val mdInlineCodeRegex = Regex("""`[^`\n]+`""")

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette
    ): AnnotatedString {
        if (language == CodeLanguage.PLAIN || code.isEmpty()) {
            return AnnotatedString(code)
        }
        // Keep typing instant on very large files by skipping expensive regex passes
        if (code.length > 24_000) {
            return AnnotatedString(code)
        }

        val builder = AnnotatedString.Builder(code)

        fun applyRegex(regex: Regex, style: SpanStyle) {
            regex.findAll(code).forEach { match ->
                builder.addStyle(style, match.range.first, match.range.last + 1)
            }
        }

        when (language) {
            CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.C_CPP -> {
                val keywords = when (language) {
                    CodeLanguage.KOTLIN -> kotlinKeywords
                    CodeLanguage.JAVA -> javaKeywords
                    else -> cKeywords
                }
                wordRegex.findAll(code).forEach { m ->
                    val token = m.value
                    when {
                        token in keywords -> builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1
                        )
                        token.first().isUpperCase() && token.length > 1 -> builder.addStyle(
                            SpanStyle(color = palette.type),
                            m.range.first,
                            m.range.last + 1
                        )
                    }
                }
                applyRegex(numberRegex, SpanStyle(color = palette.number))
                applyRegex(annotationRegex, SpanStyle(color = palette.annotation))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                applyRegex(stringSingleRegex, SpanStyle(color = palette.string))
                applyRegex(blockCommentRegex, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                applyRegex(slashLineCommentRegex, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                if (language == CodeLanguage.C_CPP) {
                    applyRegex(hashLineCommentRegex, SpanStyle(color = palette.annotation))
                }
            }

            CodeLanguage.SMALI -> {
                applyRegex(smaliTypeRegex, SpanStyle(color = palette.type))
                applyRegex(smaliDirectiveRegex, SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium))
                applyRegex(smaliRegisterRegex, SpanStyle(color = palette.annotation))
                applyRegex(numberRegex, SpanStyle(color = palette.number))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                applyRegex(hashLineCommentRegex, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.JSON -> {
                wordRegex.findAll(code).forEach { m ->
                    if (m.value == "true" || m.value == "false" || m.value == "null") {
                        builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1
                        )
                    }
                }
                applyRegex(numberRegex, SpanStyle(color = palette.number))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                jsonKeyRegex.findAll(code).forEach { m ->
                    val colonIndex = m.value.lastIndexOf(':')
                    if (colonIndex > 0) {
                        builder.addStyle(
                            SpanStyle(color = palette.key, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.first + colonIndex
                        )
                    }
                }
            }

            CodeLanguage.XML -> {
                applyRegex(xmlTagRegex, SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium))
                applyRegex(xmlAttrRegex, SpanStyle(color = palette.type))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                applyRegex(
                    Regex("""<!--[\s\S]*?-->"""),
                    SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
                )
            }

            CodeLanguage.SHELL -> {
                wordRegex.findAll(code).forEach { m ->
                    if (m.value in shellKeywords) {
                        builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1
                        )
                    }
                }
                applyRegex(Regex("""\$[A-Za-z_][A-Za-z0-9_]*|\$\{[^}]+\}"""), SpanStyle(color = palette.annotation))
                applyRegex(numberRegex, SpanStyle(color = palette.number))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                applyRegex(stringSingleRegex, SpanStyle(color = palette.string))
                applyRegex(hashLineCommentRegex, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.PYTHON -> {
                wordRegex.findAll(code).forEach { m ->
                    val token = m.value
                    when {
                        token in pythonKeywords -> builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1
                        )
                        token.first().isUpperCase() && token.length > 1 -> builder.addStyle(
                            SpanStyle(color = palette.type),
                            m.range.first,
                            m.range.last + 1
                        )
                    }
                }
                applyRegex(annotationRegex, SpanStyle(color = palette.annotation))
                applyRegex(numberRegex, SpanStyle(color = palette.number))
                applyRegex(stringDoubleRegex, SpanStyle(color = palette.string))
                applyRegex(stringSingleRegex, SpanStyle(color = palette.string))
                applyRegex(hashLineCommentRegex, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.MARKDOWN -> {
                applyRegex(mdHeadingRegex, SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold))
                applyRegex(mdInlineCodeRegex, SpanStyle(color = palette.string))
                applyRegex(
                    Regex("""\*\*[^*\n]+\*\*"""),
                    SpanStyle(color = palette.type, fontWeight = FontWeight.SemiBold)
                )
                applyRegex(semiLineCommentRegex, SpanStyle(color = palette.comment))
            }

            CodeLanguage.PLAIN -> Unit
        }

        return builder.toAnnotatedString()
    }
}

class SyntaxVisualTransformation(
    private val language: CodeLanguage,
    private val palette: SyntaxPalette
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = SyntaxHighlighter.highlight(text.text, language, palette)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
