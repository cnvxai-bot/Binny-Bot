package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.MarkdownBlock
import com.example.domain.model.MarkdownParser
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
private fun rememberInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color
): AnnotatedString = remember(text, inlineCodeBg, inlineCodeColor) {
    buildInlineMarkdown(text, inlineCodeBg, inlineCodeColor)
}

@Composable
fun MarkdownContentView(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onRunCodeInConsole: ((String, String) -> Unit)? = null
) {
    val blocks = remember(text) { MarkdownParser.parse(text) }
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val inlineCodeColor = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                        style = headingStyle,
                        color = textColor,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                }

                is MarkdownBlock.TaskItem -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = if (block.isChecked) {
                                Icons.Outlined.CheckBox
                            } else {
                                Icons.Outlined.CheckBoxOutlineBlank
                            },
                            contentDescription = if (block.isChecked) "Completed task" else "Open task",
                            tint = if (block.isChecked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(17.dp)
                        )
                        Text(
                            text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                            style = if (block.isChecked) {
                                MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough)
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = if (block.isChecked) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                textColor
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.NumberedItem -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
                            .padding(vertical = 6.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeBlockCard(
                        languageTag = block.language,
                        code = block.code,
                        isClosed = block.isClosed,
                        blockIndex = index,
                        onRunInConsole = onRunCodeInConsole
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownCodeBlockCard(
    languageTag: String?,
    code: String,
    isClosed: Boolean,
    blockIndex: Int,
    onRunInConsole: ((String, String) -> Unit)? = null
) {
    val isDark = isSystemInDarkTheme()
    val clipboard = LocalClipboardManager.current
    val haptics = rememberWorkspaceHaptics()
    var justCopied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1500L)
            justCopied = false
        }
    }

    val codeLang = remember(languageTag) { resolveCodeLanguage(languageTag) }
    val palette = remember(isDark) { if (isDark) SyntaxPalette.Dark else SyntaxPalette.Light }
    val highlighted = remember(code, codeLang, palette) {
        SyntaxHighlighter.highlight(code, codeLang, palette)
    }
    val lineCount = remember(code) {
        if (code.isEmpty()) 0 else code.count { it == '\n' } + 1
    }

    val cardBg = if (isDark) Color(0xFF0D1117) else Color(0xFFF6F8FA)
    val headerBg = if (isDark) Color(0xFF161B22) else Color(0xFFEBEEF2)
    val defaultCodeFg = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val badgeLabel = remember(languageTag, codeLang) {
        languageTag?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: codeLang.label.uppercase(Locale.ROOT)
    }
    val headerText = if (!isClosed) {
        "$badgeLabel · streaming…"
    } else if (lineCount > 1) {
        "$badgeLabel · $lineCount lines"
    } else {
        badgeLabel
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(
            1.dp,
            if (isDark) Color(0xFF30363D) else Color(0xFFD0D7DE)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_code_block_$blockIndex")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = headerText,
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onRunInConsole != null &&
                        (codeLang == CodeLanguage.PYTHON || codeLang == CodeLanguage.SHELL)
                    ) {
                        val runnerLang = if (codeLang == CodeLanguage.PYTHON) "python" else "bash"
                        Surface(
                            onClick = {
                                haptics.tap()
                                onRunInConsole(runnerLang, code)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF1F3B28),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("code_block_run_button_$blockIndex")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_run_code_in_console),
                                    tint = Color(0xFF69F0AE),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.script_console_run),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF69F0AE)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.selectionTick()
                            clipboard.setText(AnnotatedString(code))
                            justCopied = true
                        },
                        modifier = Modifier.testTag("code_block_copy_button_$blockIndex")
                    ) {
                        Icon(
                            imageVector = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = if (justCopied) "Copied" else "Copy code",
                            tint = if (justCopied) Color(0xFF3FB950) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = highlighted,
                    style = MonoCodeStyle.copy(fontSize = 11.5.sp, lineHeight = 16.5.sp),
                    color = defaultCodeFg
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
        }
    }
}

private fun resolveCodeLanguage(tag: String?): CodeLanguage {
    val norm = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when (norm) {
        "kt", "kotlin", "kts" -> CodeLanguage.KOTLIN
        "java", "js", "javascript", "ts", "typescript" -> CodeLanguage.JAVA
        "json", "jsonl" -> CodeLanguage.JSON
        "xml", "html", "svg", "manifest" -> CodeLanguage.XML
        "sh", "bash", "zsh", "shell", "console" -> CodeLanguage.SHELL
        "py", "python" -> CodeLanguage.PYTHON
        "c", "h", "cpp", "cc", "hpp", "cxx" -> CodeLanguage.C_CPP
        "md", "markdown" -> CodeLanguage.MARKDOWN
        else -> CodeLanguage.PLAIN
    }
}

/**
 * Single-pass index-based inline markdown scanner (zero regex allocation/backtracking).
 * Supports `inline code`, **bold**, *italic*, and ~~strikethrough~~.
 */
internal fun buildInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color
): AnnotatedString {
    if (text.indexOf('`') < 0 && text.indexOf('*') < 0 && text.indexOf('~') < 0) {
        return AnnotatedString(text)
    }
    val codeStyle = SpanStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.5.sp,
        background = inlineCodeBg,
        color = inlineCodeColor
    )
    val boldStyle = SpanStyle(fontWeight = FontWeight.Bold)
    val italicStyle = SpanStyle(fontStyle = FontStyle.Italic)
    val strikeStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)

    return buildAnnotatedString {
        val len = text.length
        var i = 0
        var plainStart = 0
        while (i < len) {
            val ch = text[i]
            when {
                ch == '`' -> {
                    val close = text.indexOf('`', i + 1)
                    val nl = text.indexOf('\n', i + 1)
                    if (close > i + 1 && (nl < 0 || close < nl)) {
                        if (i > plainStart) append(text.substring(plainStart, i))
                        val start = length
                        append(text.substring(i + 1, close))
                        addStyle(codeStyle, start, length)
                        i = close + 1
                        plainStart = i
                    } else {
                        i++
                    }
                }
                ch == '*' && i + 1 < len && text[i + 1] == '*' -> {
                    val close = text.indexOf("**", i + 2)
                    val nl = text.indexOf('\n', i + 2)
                    if (close > i + 2 && (nl < 0 || close < nl)) {
                        if (i > plainStart) append(text.substring(plainStart, i))
                        val start = length
                        append(text.substring(i + 2, close))
                        addStyle(boldStyle, start, length)
                        i = close + 2
                        plainStart = i
                    } else {
                        i++
                    }
                }
                ch == '*' -> {
                    val close = text.indexOf('*', i + 1)
                    val nl = text.indexOf('\n', i + 1)
                    if (close > i + 1 && (nl < 0 || close < nl)) {
                        if (i > plainStart) append(text.substring(plainStart, i))
                        val start = length
                        append(text.substring(i + 1, close))
                        addStyle(italicStyle, start, length)
                        i = close + 1
                        plainStart = i
                    } else {
                        i++
                    }
                }
                ch == '~' && i + 1 < len && text[i + 1] == '~' -> {
                    val close = text.indexOf("~~", i + 2)
                    val nl = text.indexOf('\n', i + 2)
                    if (close > i + 2 && (nl < 0 || close < nl)) {
                        if (i > plainStart) append(text.substring(plainStart, i))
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
