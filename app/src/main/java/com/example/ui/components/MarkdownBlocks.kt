package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.MarkdownAlertType
import com.example.domain.model.MarkdownBlock
import com.example.domain.model.TableAlignment
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.delay
import java.util.Locale

private const val CODE_AUTO_FOLD_LINES = 16
private const val CODE_PREVIEW_LINES = 4

@Composable
internal fun MarkdownCodeBlockCard(
    languageTag: String?,
    code: String,
    isClosed: Boolean,
    blockIndex: Int,
    onRunInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null
) {
    val isDark = isSystemInDarkTheme()
    val clipboard = LocalClipboardManager.current
    val haptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    var justCopied by remember(code) { mutableStateOf(false) }

    val lineCount = remember(code) {
        if (code.isEmpty()) 0 else code.count { it == '\n' } + 1
    }
    var isFolded by rememberSaveable(blockIndex, code.hashCode(), isClosed) {
        mutableStateOf(isClosed && lineCount > CODE_AUTO_FOLD_LINES)
    }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1500L)
            justCopied = false
        }
    }

    val explicitLang = remember(languageTag) { resolveCodeLanguage(languageTag) }
    val codeLang = remember(languageTag, code, explicitLang) {
        if (explicitLang != CodeLanguage.PLAIN) {
            explicitLang
        } else {
            SyntaxHighlighter.detectLanguageFromContent(code)
        }
    }
    val effectiveLangTag = remember(languageTag, codeLang) {
        languageTag?.takeIf { it.isNotBlank() } ?: codeLang.label.lowercase(Locale.ROOT)
    }

    val palette = remember(isDark) { if (isDark) SyntaxPalette.Dark else SyntaxPalette.Light }
    val displayedCode = remember(code, isFolded, lineCount) {
        if (isFolded && lineCount > CODE_PREVIEW_LINES) {
            code.lineSequence().take(CODE_PREVIEW_LINES).joinToString("\n")
        } else {
            code
        }
    }
    val displayedLineCount = remember(displayedCode) {
        if (displayedCode.isEmpty()) 0 else displayedCode.count { it == '\n' } + 1
    }
    val highlighted = remember(displayedCode, codeLang, palette) {
        SyntaxHighlighter.highlight(displayedCode, codeLang, palette)
    }
    val lineNumbersText = remember(displayedLineCount) {
        if (displayedLineCount < 2) "" else (1..displayedLineCount).joinToString("\n")
    }

    val cardBg = if (isDark) Color(0xFF0D1117) else Color(0xFFF6F8FA)
    val headerBg = if (isDark) Color(0xFF161B22) else Color(0xFFEBEEF2)
    val borderColor = if (isDark) Color(0xFF30363D) else Color(0xFFD0D7DE)
    val dividerColor = if (isDark) Color(0xFF21262D) else Color(0xFFD8DEE4)
    val defaultCodeFg = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val lineNumberFg = if (isDark) Color(0xFF6E7681) else Color(0xFF8C959F)

    val badgeLabel = remember(languageTag, codeLang) {
        languageTag?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: codeLang.label.uppercase(Locale.ROOT)
    }
    val headerText = when {
        !isClosed -> "$badgeLabel · streaming…"
        lineCount > 1 -> "$badgeLabel · $lineCount lines"
        else -> badgeLabel
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isFolded) -90f else 0f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "code_fold_chevron"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow)
            )
            .testTag("markdown_code_block_$blockIndex")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .clickable {
                        haptics.selectionTick()
                        isFolded = !isFolded
                    }
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            haptics.selectionTick()
                            isFolded = !isFolded
                        },
                        modifier = Modifier.testTag("code_block_fold_button_$blockIndex")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = if (isFolded) "Expand code block" else "Collapse code block",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                    Text(
                        text = headerText,
                        style = MonoCodeStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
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

                    if (onInspectCode != null) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onInspectCode(effectiveLangTag, code)
                            },
                            modifier = Modifier.testTag("code_block_inspect_button_$blockIndex")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInFull,
                                contentDescription = "Preview, export, share or reverse engineer code",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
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

            if (!isFolded || lineCount > CODE_PREVIEW_LINES) {
                HorizontalDivider(thickness = 1.dp, color = dividerColor)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(
                                top = 10.dp,
                                bottom = if (isFolded) 28.dp else 10.dp,
                                start = if (lineNumbersText.isNotEmpty()) 8.dp else 12.dp,
                                end = 12.dp
                            ),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (lineNumbersText.isNotEmpty()) {
                            Text(
                                text = lineNumbersText,
                                style = MonoCodeStyle.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.End
                                ),
                                color = lineNumberFg,
                                modifier = Modifier
                                    .widthIn(min = 22.dp)
                                    .padding(end = 10.dp)
                            )
                        }
                        Text(
                            text = highlighted,
                            style = MonoCodeStyle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = defaultCodeFg
                        )
                    }

                    if (isFolded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, cardBg)
                                    )
                                )
                                .clickable {
                                    haptics.selectionTick()
                                    isFolded = false
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Text(
                                text = "Show all $lineCount lines",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MarkdownTableCard(
    table: MarkdownBlock.Table,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color,
    textColor: Color
) {
    val isDark = isSystemInDarkTheme()
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val headerBg = if (isDark) Color(0xFF161B22) else MaterialTheme.colorScheme.surfaceContainerHigh
    val zebraBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (isDark) 0.25f else 0.35f)
    val scrollState = rememberScrollState()

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .background(headerBg)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                table.headers.forEachIndexed { colIdx, header ->
                    val align = when (table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }) {
                        TableAlignment.CENTER -> TextAlign.Center
                        TableAlignment.RIGHT -> TextAlign.End
                        TableAlignment.LEFT -> TextAlign.Start
                    }
                    Text(
                        text = rememberInlineMarkdown(header, inlineCodeBg, inlineCodeColor, linkColor),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            textAlign = align
                        ),
                        color = textColor,
                        modifier = Modifier
                            .widthIn(min = 96.dp, max = 240.dp)
                            .padding(horizontal = 10.dp)
                    )
                }
            }

            table.rows.forEachIndexed { rowIdx, row ->
                HorizontalDivider(thickness = 1.dp, color = borderColor.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier
                        .background(if (rowIdx % 2 == 1) zebraBg else Color.Transparent)
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    row.forEachIndexed { colIdx, cell ->
                        val align = when (table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }) {
                            TableAlignment.CENTER -> TextAlign.Center
                            TableAlignment.RIGHT -> TextAlign.End
                            TableAlignment.LEFT -> TextAlign.Start
                        }
                        Text(
                            text = rememberInlineMarkdown(cell, inlineCodeBg, inlineCodeColor, linkColor),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                textAlign = align
                            ),
                            color = textColor,
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 240.dp)
                                .padding(horizontal = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MarkdownAlertQuoteCard(
    block: MarkdownBlock.BlockQuote,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color
) {
    val alertType = block.alertType
    val accent = when (alertType) {
        MarkdownAlertType.NOTE -> Color(0xFF58A6FF)
        MarkdownAlertType.TIP -> Color(0xFF3FB950)
        MarkdownAlertType.IMPORTANT -> Color(0xFFA371F7)
        MarkdownAlertType.WARNING -> Color(0xFFD29922)
        MarkdownAlertType.CAUTION -> Color(0xFFF85149)
        null -> MaterialTheme.colorScheme.primary
    }
    val icon = when (alertType) {
        MarkdownAlertType.NOTE -> Icons.Outlined.Info
        MarkdownAlertType.TIP -> Icons.Outlined.Lightbulb
        MarkdownAlertType.IMPORTANT -> Icons.Outlined.Campaign
        MarkdownAlertType.WARNING -> Icons.Outlined.WarningAmber
        MarkdownAlertType.CAUTION -> Icons.Outlined.Report
        null -> null
    }
    val containerBg = if (alertType != null) {
        accent.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(8.dp))
            .background(containerBg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .fillMaxHeight()
                .background(accent)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (alertType != null && icon != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = alertType.label,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = alertType.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                }
            }
            if (block.text.isNotBlank()) {
                Text(
                    text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 20.sp,
                        fontStyle = if (alertType == null) FontStyle.Italic else FontStyle.Normal
                    ),
                    color = if (alertType == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

@Composable
internal fun MarkdownDetailsCard(
    block: MarkdownBlock.Details,
    blockIndex: Int,
    textColor: Color,
    onRunCodeInConsole: ((String, String) -> Unit)?,
    onInspectCode: ((String?, String) -> Unit)?
) {
    val haptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    var isExpanded by rememberSaveable(blockIndex, block.summary) { mutableStateOf(!block.isClosed) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 0f else -90f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "details_fold_chevron"
    )

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow)
            )
            .testTag("markdown_details_$blockIndex")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.selectionTick()
                        isExpanded = !isExpanded
                    }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse details" else "Expand details",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
                Text(
                    text = block.summary,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = textColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (isExpanded && block.body.isNotBlank()) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                MarkdownContentView(
                    text = block.body,
                    textColor = textColor,
                    onRunCodeInConsole = onRunCodeInConsole,
                    onInspectCode = onInspectCode,
                    enableFolding = true,
                    startCollapsedIfLong = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

internal fun resolveCodeLanguage(tag: String?): CodeLanguage {
    val norm = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when (norm) {
        "kt", "kotlin", "kts" -> CodeLanguage.KOTLIN
        "java", "js", "javascript", "ts", "typescript", "mjs" -> CodeLanguage.JAVA
        "json", "jsonl" -> CodeLanguage.JSON
        "xml", "html", "htm", "svg", "manifest" -> CodeLanguage.XML
        "sh", "bash", "zsh", "shell", "console" -> CodeLanguage.SHELL
        "py", "python" -> CodeLanguage.PYTHON
        "c", "h", "cpp", "cc", "hpp", "cxx" -> CodeLanguage.C_CPP
        "sql", "sqlite" -> CodeLanguage.SQL
        "md", "markdown" -> CodeLanguage.MARKDOWN
        else -> CodeLanguage.PLAIN
    }
}
