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
import androidx.compose.material.icons.outlined.Code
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.MarkdownBlock
import com.example.domain.model.MarkdownParser
import com.example.ui.theme.MonoCodeStyle
import java.util.Locale

private val INLINE_TOKEN_REGEX = Regex("""(`[^`\n]+`|\*\*[^*\n]+\*\*|\*[^*\n]+\*)""")

@Composable
fun MarkdownContentView(
    text: String,
    onOpenCodeInDecompiler: (String) -> Unit,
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
                        text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                        style = headingStyle,
                        color = textColor,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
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
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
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
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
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
                            text = buildInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor),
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
                        onOpenInDecompiler = onOpenCodeInDecompiler,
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
    onOpenInDecompiler: (String) -> Unit,
    onRunInConsole: ((String, String) -> Unit)? = null
) {
    val isDark = isSystemInDarkTheme()
    val clipboard = LocalClipboardManager.current
    val haptics = rememberWorkspaceHaptics()
    val codeLang = remember(languageTag) { resolveCodeLanguage(languageTag) }
    val palette = remember(isDark) { if (isDark) SyntaxPalette.Dark else SyntaxPalette.Light }
    val highlighted = remember(code, codeLang, palette) {
        SyntaxHighlighter.highlight(code, codeLang, palette)
    }

    val cardBg = if (isDark) Color(0xFF0D1117) else Color(0xFFF6F8FA)
    val headerBg = if (isDark) Color(0xFF161B22) else Color(0xFFEBEEF2)
    val defaultCodeFg = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val badgeLabel = languageTag?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        ?: codeLang.label.uppercase(Locale.ROOT)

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
                    text = if (isClosed) badgeLabel else "$badgeLabel · streaming…",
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

                    Surface(
                        onClick = {
                            haptics.tap()
                            onOpenInDecompiler(code)
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("code_block_decompiler_button_$blockIndex")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Code,
                                contentDescription = "Open code block in Decompiler",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Decompiler",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.selectionTick()
                            clipboard.setText(AnnotatedString(code))
                        },
                        modifier = Modifier.testTag("code_block_copy_button_$blockIndex")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy code",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
        "java", "js", "javascript", "ts", "typescript", "frida" -> CodeLanguage.JAVA
        "smali", "dex" -> CodeLanguage.SMALI
        "json", "jsonl" -> CodeLanguage.JSON
        "xml", "html", "svg", "manifest" -> CodeLanguage.XML
        "sh", "bash", "zsh", "shell", "console" -> CodeLanguage.SHELL
        "py", "python" -> CodeLanguage.PYTHON
        "c", "h", "cpp", "cc", "hpp", "cxx" -> CodeLanguage.C_CPP
        "md", "markdown" -> CodeLanguage.MARKDOWN
        else -> CodeLanguage.PLAIN
    }
}

private fun buildInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    INLINE_TOKEN_REGEX.findAll(text).forEach { match ->
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                val start = length
                append(token.substring(1, token.length - 1))
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        background = inlineCodeBg,
                        color = inlineCodeColor
                    ),
                    start,
                    length
                )
            }
            token.startsWith("**") && token.endsWith("**") && token.length >= 4 -> {
                val start = length
                append(token.substring(2, token.length - 2))
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            token.startsWith("*") && token.endsWith("*") && token.length >= 2 -> {
                val start = length
                append(token.substring(1, token.length - 1))
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
