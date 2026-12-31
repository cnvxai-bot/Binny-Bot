package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GeistMonoFontFamily

@Composable
internal fun rememberInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color
): AnnotatedString = remember(text, inlineCodeBg, inlineCodeColor, linkColor) {
    buildInlineMarkdown(text, inlineCodeBg, inlineCodeColor, linkColor)
}

/**
 * Single-pass index-based GitHub Flavored Markdown (GFM) inline scanner
 * (zero regex allocation/backtracking).
 *
 * Supports:
 * - `inline code` (Geist Mono pill)
 * - ***bold italic***
 * - **bold** and __bold__
 * - *italic* and _italic_ (respecting word boundaries for snake_case)
 * - ~~strikethrough~~
 * - [label](https://...) clickable links (validated http/https only)
 * - bare https://... / http://... autolinks
 */
internal fun buildInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color = Color(0xFF58A6FF)
): AnnotatedString {
    if (text.indexOf('`') < 0 &&
        text.indexOf('*') < 0 &&
        text.indexOf('_') < 0 &&
        text.indexOf('~') < 0 &&
        text.indexOf('[') < 0 &&
        text.indexOf("http") < 0
    ) {
        return AnnotatedString(text)
    }

    val codeStyle = SpanStyle(
        fontFamily = GeistMonoFontFamily,
        fontSize = 12.5.sp,
        background = inlineCodeBg,
        color = inlineCodeColor
    )
    val boldStyle = SpanStyle(fontWeight = FontWeight.Bold)
    val italicStyle = SpanStyle(fontStyle = FontStyle.Italic)
    val boldItalicStyle = SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
    val strikeStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.Underline
        )
    )

    return buildAnnotatedString {
        val len = text.length
        var i = 0
        var plainStart = 0

        fun flushPlain(end: Int) {
            if (end > plainStart) {
                append(text.substring(plainStart, end))
            }
        }

        while (i < len) {
            val ch = text[i]
            when {
                // Inline code: `code` (also supports ``code``)
                ch == '`' -> {
                    val isDouble = i + 1 < len && text[i + 1] == '`'
                    val delim = if (isDouble) "``" else "`"
                    val offset = if (isDouble) 2 else 1
                    val close = text.indexOf(delim, i + offset)
                    val nl = text.indexOf('\n', i + offset)
                    if (close > i + offset && (nl < 0 || close < nl)) {
                        flushPlain(i)
                        val start = length
                        append(" ")
                        append(text.substring(i + offset, close).trim())
                        append(" ")
                        addStyle(codeStyle, start, length)
                        i = close + offset
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Markdown link: [label](https://...)
                ch == '[' -> {
                    val labelClose = text.indexOf(']', i + 1)
                    if (labelClose > i + 1 &&
                        labelClose + 1 < len &&
                        text[labelClose + 1] == '('
                    ) {
                        val urlClose = text.indexOf(')', labelClose + 2)
                        val nl = text.indexOf('\n', i + 1)
                        if (urlClose > labelClose + 2 && (nl < 0 || urlClose < nl)) {
                            val url = text.substring(labelClose + 2, urlClose).trim()
                            if (isSafeHttpUrl(url)) {
                                val label = text.substring(i + 1, labelClose)
                                flushPlain(i)
                                val start = length
                                append(label)
                                addLink(LinkAnnotation.Url(url = url, styles = linkStyles), start, length)
                                i = urlClose + 1
                                plainStart = i
                                continue
                            }
                        }
                    }
                    i++
                }

                // Bare autolink: http://... or https://...
                ch == 'h' && (text.startsWith("https://", i) || text.startsWith("http://", i)) &&
                    (i == 0 || !isWordChar(text[i - 1])) -> {
                    var end = i
                    while (end < len && !text[end].isWhitespace() && text[end] !in charArrayOf('<', '>', '"', '\'')) {
                        end++
                    }
                    // Trim trailing punctuation commonly placed after URLs in prose
                    while (end > i + 8 && text[end - 1] in charArrayOf('.', ',', ';', ':', ')', ']', '!', '?')) {
                        end--
                    }
                    val url = text.substring(i, end)
                    if (isSafeHttpUrl(url) && url.length > 10) {
                        flushPlain(i)
                        val start = length
                        append(url)
                        addLink(LinkAnnotation.Url(url = url, styles = linkStyles), start, length)
                        i = end
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Bold + Italic: ***text***
                ch == '*' && i + 2 < len && text[i + 1] == '*' && text[i + 2] == '*' -> {
                    val close = text.indexOf("***", i + 3)
                    val nl = text.indexOf('\n', i + 3)
                    if (close > i + 3 && (nl < 0 || close < nl)) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 3, close))
                        addStyle(boldItalicStyle, start, length)
                        i = close + 3
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Bold: **text**
                ch == '*' && i + 1 < len && text[i + 1] == '*' -> {
                    val close = text.indexOf("**", i + 2)
                    val nl = text.indexOf('\n', i + 2)
                    if (close > i + 2 && (nl < 0 || close < nl)) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 2, close))
                        addStyle(boldStyle, start, length)
                        i = close + 2
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Bold: __text__ (respect word boundaries so foo__bar stays intact)
                ch == '_' && i + 1 < len && text[i + 1] == '_' && (i == 0 || !isWordChar(text[i - 1])) -> {
                    val close = text.indexOf("__", i + 2)
                    val nl = text.indexOf('\n', i + 2)
                    if (close > i + 2 &&
                        (nl < 0 || close < nl) &&
                        (close + 2 >= len || !isWordChar(text[close + 2]))
                    ) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 2, close))
                        addStyle(boldStyle, start, length)
                        i = close + 2
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Italic: *text*
                ch == '*' && i + 1 < len && !text[i + 1].isWhitespace() -> {
                    val close = text.indexOf('*', i + 1)
                    val nl = text.indexOf('\n', i + 1)
                    if (close > i + 1 && (nl < 0 || close < nl) && !text[close - 1].isWhitespace()) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 1, close))
                        addStyle(italicStyle, start, length)
                        i = close + 1
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Italic: _text_ (respect word boundaries for snake_case)
                ch == '_' && i + 1 < len && !text[i + 1].isWhitespace() &&
                    (i == 0 || !isWordChar(text[i - 1])) -> {
                    val close = text.indexOf('_', i + 1)
                    val nl = text.indexOf('\n', i + 1)
                    if (close > i + 1 &&
                        (nl < 0 || close < nl) &&
                        !text[close - 1].isWhitespace() &&
                        (close + 1 >= len || !isWordChar(text[close + 1]))
                    ) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 1, close))
                        addStyle(italicStyle, start, length)
                        i = close + 1
                        plainStart = i
                    } else {
                        i++
                    }
                }

                // Strikethrough: ~~text~~
                ch == '~' && i + 1 < len && text[i + 1] == '~' -> {
                    val close = text.indexOf("~~", i + 2)
                    val nl = text.indexOf('\n', i + 2)
                    if (close > i + 2 && (nl < 0 || close < nl)) {
                        flushPlain(i)
                        val start = length
                        append(text.substring(i + 2, close))
                        addStyle(strikeStyle, start, length)
                        i = close + 2
                        plainStart = i
                    } else {
                        i++
                    }
                }

                else -> i++
            }
        }

        if (plainStart < len) {
            append(text.substring(plainStart))
        }
    }
}

private fun isSafeHttpUrl(url: String): Boolean {
    val lower = url.lowercase()
    return (lower.startsWith("https://") || lower.startsWith("http://")) &&
        url.length > 8 &&
        url.none { it.isWhitespace() }
}

private fun isWordChar(c: Char): Boolean =
    c.isLetterOrDigit() || c == '_'
