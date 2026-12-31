package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CodeSnippetAnalyzer
import com.example.domain.model.CodeSnippetPayload
import com.example.domain.model.SnippetAnalysisReport
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CodeSnippetInspectorSheet(
    snippet: CodeSnippetPayload,
    onDismiss: () -> Unit,
    onSaveToWorkspace: ((path: String, content: String) -> Unit)? = null,
    onRunInConsole: ((language: String, code: String) -> Unit)? = null,
    onAskBotReverseEngineer: ((prompt: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = rememberWorkspaceHaptics()
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()

    val report = remember(snippet.languageTag, snippet.code) {
        CodeSnippetAnalyzer.analyze(snippet.languageTag, snippet.code)
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Preview, 1 = Reverse Engineer
    var previewDark by remember(systemDark) { mutableStateOf(systemDark) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(false) }
    var includeFence by remember { mutableStateOf(false) }
    var languageOverride by remember(snippet.languageTag) { mutableStateOf<CodeLanguage?>(null) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    var justCopied by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1600L)
            justCopied = false
        }
    }
    LaunchedEffect(feedbackBanner) {
        if (feedbackBanner != null) {
            delay(2400L)
            feedbackBanner = null
        }
    }

    val detectedLang = remember(snippet.languageTag, languageOverride, report.suggestedFileName) {
        languageOverride ?: SyntaxHighlighter.detectLanguage(report.suggestedFileName)
    }
    val palette = remember(previewDark) { if (previewDark) SyntaxPalette.Dark else SyntaxPalette.Light }
    val highlighted = remember(snippet.code, detectedLang, palette) {
        SyntaxHighlighter.highlight(snippet.code, detectedLang, palette)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(report.mimeType)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(snippet.code.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                feedbackBanner = if (ok) "Exported ${report.suggestedFileName}" else "Export failed"
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
        modifier = Modifier.testTag("code_snippet_inspector_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.suggestedFileName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${report.languageLabel} · ${report.lineCount} lines · ${report.complexityLabel} complexity",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("snippet_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close snippet preview"
                    )
                }
            }

            // Feedback Banner
            if (feedbackBanner != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = feedbackBanner.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Primary Action Row: Copy | Share | Export | Run (if applicable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SnippetActionPill(
                    icon = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    label = if (justCopied) "Copied" else "Copy",
                    accent = if (justCopied) Color(0xFF3FB950) else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        haptics.selectionTick()
                        val text = CodeSnippetAnalyzer.formatForShare(
                            languageTag = snippet.languageTag,
                            code = snippet.code,
                            includeMarkdownFence = includeFence
                        )
                        clipboard.setText(AnnotatedString(text))
                        justCopied = true
                        feedbackBanner = if (includeFence) "Copied with Markdown fence" else "Snippet copied"
                    },
                    modifier = Modifier.testTag("snippet_copy_button")
                )

                SnippetActionPill(
                    icon = Icons.Outlined.Share,
                    label = "Share",
                    onClick = {
                        haptics.tap()
                        val formatted = CodeSnippetAnalyzer.formatForShare(
                            languageTag = snippet.languageTag,
                            code = snippet.code,
                            includeMarkdownFence = includeFence
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, report.suggestedFileName)
                            putExtra(Intent.EXTRA_TEXT, formatted)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, "Share ${report.suggestedFileName}")
                        )
                    },
                    modifier = Modifier.testTag("snippet_share_button")
                )

                Box {
                    SnippetActionPill(
                        icon = Icons.Outlined.Download,
                        label = "Export",
                        onClick = {
                            haptics.tap()
                            showExportMenu = true
                        },
                        modifier = Modifier.testTag("snippet_export_button")
                    )
                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text("Save to Device (${report.suggestedFileName})") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                showExportMenu = false
                                exportLauncher.launch(report.suggestedFileName)
                            },
                            modifier = Modifier.testTag("snippet_export_device_item")
                        )
                        if (onSaveToWorkspace != null) {
                            DropdownMenuItem(
                                text = { Text("Save to Workspace (snippets/)") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    showExportMenu = false
                                    val workspacePath = "snippets/${report.suggestedFileName}"
                                    onSaveToWorkspace(workspacePath, snippet.code)
                                    feedbackBanner = "Saved to $workspacePath"
                                },
                                modifier = Modifier.testTag("snippet_export_workspace_item")
                            )
                        }
                    }
                }

                if (onAskBotReverseEngineer != null) {
                    SnippetActionPill(
                        icon = Icons.Outlined.AutoAwesome,
                        label = "Review",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = {
                            haptics.tap()
                            val prompt = buildString {
                                appendLine("Review this ${report.languageLabel} snippet for bugs, edge cases, security issues, and refactoring improvements:")
                                appendLine("```${snippet.languageTag.orEmpty()}")
                                appendLine(snippet.code)
                                append("```")
                            }
                            onDismiss()
                            onAskBotReverseEngineer(prompt)
                        },
                        modifier = Modifier.testTag("snippet_review_bot_button")
                    )
                }

                if (onRunInConsole != null &&
                    (detectedLang == CodeLanguage.PYTHON || detectedLang == CodeLanguage.SHELL)
                ) {
                    val runnerLang = if (detectedLang == CodeLanguage.PYTHON) "python" else "bash"
                    SnippetActionPill(
                        icon = Icons.Outlined.PlayArrow,
                        label = "Run",
                        accent = Color(0xFF3FB950),
                        onClick = {
                            haptics.tap()
                            onDismiss()
                            onRunInConsole(runnerLang, snippet.code)
                        },
                        modifier = Modifier.testTag("snippet_run_button")
                    )
                }
            }

            // Segmented Tabs: Preview | Reverse Engineer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = {
                        haptics.selectionTick()
                        selectedTab = 0
                    },
                    label = { Text("Preview") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("snippet_tab_preview")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = {
                        haptics.selectionTick()
                        selectedTab = 1
                    },
                    label = { Text("Code Diff") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("snippet_tab_diff")
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = {
                        haptics.selectionTick()
                        selectedTab = 2
                    },
                    label = { Text("Reverse Engineer") },
                    leadingIcon = {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("snippet_tab_reverse_engineer")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "snippet_tab_content"
            ) { tab ->
                if (tab == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Preview Controls Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                Surface(
                                    onClick = { showLanguageMenu = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("snippet_language_chip")
                                ) {
                                    Text(
                                        text = "${detectedLang.label} ▾",
                                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showLanguageMenu,
                                    onDismissRequest = { showLanguageMenu = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ) {
                                    CodeLanguage.entries.forEach { lang ->
                                        DropdownMenuItem(
                                            text = { Text(lang.label) },
                                            onClick = {
                                                languageOverride = lang
                                                showLanguageMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    haptics.selectionTick()
                                    includeFence = !includeFence
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (includeFence) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("snippet_fence_toggle")
                            ) {
                                Text(
                                    text = if (includeFence) "``` fenced" else "raw",
                                    style = MonoCodeStyle.copy(fontSize = 10.5.sp),
                                    color = if (includeFence) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            IconButton(
                                onClick = {
                                    haptics.selectionTick()
                                    showLineNumbers = !showLineNumbers
                                },
                                modifier = Modifier.testTag("snippet_line_numbers_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FormatListNumbered,
                                    contentDescription = "Toggle line numbers",
                                    tint = if (showLineNumbers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.selectionTick()
                                    wordWrap = !wordWrap
                                },
                                modifier = Modifier.testTag("snippet_wrap_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.WrapText,
                                    contentDescription = "Toggle word wrap",
                                    tint = if (wordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.selectionTick()
                                    previewDark = !previewDark
                                },
                                modifier = Modifier.testTag("snippet_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (previewDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = "Toggle preview theme",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Syntax-Highlighted Preview Canvas
                        val codeBg = if (previewDark) Color(0xFF0D1117) else Color(0xFFF6F8FA)
                        val gutterBg = if (previewDark) Color(0xFF161B22) else Color(0xFFEBEEF2)
                        val codeFg = if (previewDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
                        val gutterFg = Color(0xFF6E7781)
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        val lineNumbersText = remember(report.lineCount) {
                            (1..report.lineCount.coerceAtLeast(1)).joinToString("\n")
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = codeBg,
                            border = BorderStroke(
                                1.dp,
                                if (previewDark) Color(0xFF30363D) else Color(0xFFD0D7DE)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 380.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(vScroll)
                            ) {
                                if (showLineNumbers) {
                                    Text(
                                        text = lineNumbersText,
                                        style = MonoCodeStyle.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                            textAlign = TextAlign.End
                                        ),
                                        color = gutterFg,
                                        modifier = Modifier
                                            .background(gutterBg)
                                            .padding(horizontal = 10.dp, vertical = 12.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (wordWrap) Modifier else Modifier.horizontalScroll(hScroll)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = highlighted,
                                        style = MonoCodeStyle.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                                        color = codeFg
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${report.charCount} chars · ${report.nonEmptyLines} code lines",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${report.symbols.size} symbols · ${report.imports.size} imports",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (tab == 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Unified Diff & Change Inspector",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "+${report.lineCount} lines",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                snippet.code.lines().forEachIndexed { idx, line ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (idx % 2 == 0) Color(0x123FB950) else Color.Transparent,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "+${idx + 1}",
                                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                                            color = Color(0xFF3FB950),
                                            modifier = Modifier.width(28.dp)
                                        )
                                        Text(
                                            text = line,
                                            style = MonoCodeStyle.copy(fontSize = 11.5.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    ReverseEngineerReportView(
                        report = report,
                        onAskBot = if (onAskBotReverseEngineer != null) {
                            {
                                haptics.tap()
                                val prompt = CodeSnippetAnalyzer.buildReverseEngineerPrompt(
                                    languageTag = snippet.languageTag,
                                    code = snippet.code,
                                    report = report
                                )
                                onDismiss()
                                onAskBotReverseEngineer(prompt)
                            }
                        } else null,
                        onSaveReportToWorkspace = if (onSaveToWorkspace != null) {
                            {
                                haptics.selectionTick()
                                val reportPath = "snippets/${report.suggestedFileName}.analysis.md"
                                val md = buildMarkdownAnalysisSummary(report)
                                onSaveToWorkspace(reportPath, md)
                                feedbackBanner = "Saved analysis to $reportPath"
                            }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReverseEngineerReportView(
    report: SnippetAnalysisReport,
    onAskBot: (() -> Unit)?,
    onSaveReportToWorkspace: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .testTag("snippet_reverse_engineer_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Key metrics row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile("Lines", "${report.nonEmptyLines}/${report.lineCount}", Modifier.weight(1f))
            MetricTile("Comments", "${report.commentLines}", Modifier.weight(1f))
            MetricTile("Complexity", "${report.complexityLabel} (${report.complexityScore})", Modifier.weight(1f))
        }

        // Security / Review Cues
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (report.securityHints.isEmpty()) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            },
            border = BorderStroke(
                1.dp,
                if (report.securityHints.isEmpty()) {
                    MaterialTheme.colorScheme.outlineVariant
                } else {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (report.securityHints.isEmpty()) {
                            Icons.Outlined.VerifiedUser
                        } else {
                            Icons.Outlined.Security
                        },
                        contentDescription = null,
                        tint = if (report.securityHints.isEmpty()) {
                            Color(0xFF3FB950)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (report.securityHints.isEmpty()) "Review Cues · Clean" else "Review Cues (${report.securityHints.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (report.securityHints.isEmpty()) {
                    Text(
                        text = "No hardcoded secrets, plaintext HTTP URLs, or dynamic execution risks spotted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    report.securityHints.forEach { hint ->
                        Text(
                            text = "• $hint",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Detected Patterns
        if (report.detectedPatterns.isNotEmpty()) {
            SectionTitle("Detected Patterns")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                report.detectedPatterns.forEach { pattern ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = pattern,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Symbols
        if (report.symbols.isNotEmpty()) {
            SectionTitle("Symbols & Entry Points (${report.symbols.size})")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    report.symbols.take(15).forEach { sym ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = sym.kind,
                                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = sym.name,
                                    style = MonoCodeStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "L${sym.line}",
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Imports
        if (report.imports.isNotEmpty()) {
            SectionTitle("Imports / Dependencies (${report.imports.size})")
            Text(
                text = report.imports.take(10).joinToString("\n"),
                style = MonoCodeStyle.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp)
            )
        }

        // URLs & Hex Constants
        if (report.urls.isNotEmpty() || report.constants.isNotEmpty()) {
            SectionTitle("Literals & Endpoints")
            val combined = buildString {
                if (report.urls.isNotEmpty()) {
                    appendLine("URLs: ${report.urls.joinToString(", ")}")
                }
                if (report.constants.isNotEmpty()) {
                    append("Hex: ${report.constants.joinToString(", ")}")
                }
            }.trim()
            Text(
                text = combined,
                style = MonoCodeStyle.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp)
            )
        }

        // Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onSaveReportToWorkspace != null) {
                OutlinedButton(
                    onClick = onSaveReportToWorkspace,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("snippet_save_analysis_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Report", maxLines = 1)
                }
            }
            if (onAskBot != null) {
                Button(
                    onClick = onAskBot,
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("snippet_deep_analyze_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Deep AI Breakdown", maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface
    )
}

private fun buildMarkdownAnalysisSummary(report: SnippetAnalysisReport): String = buildString {
    appendLine("# Analysis: ${report.suggestedFileName}")
    appendLine()
    appendLine("- **Language:** ${report.languageLabel}")
    appendLine("- **Lines:** ${report.nonEmptyLines} code / ${report.lineCount} total (${report.commentLines} comments)")
    appendLine("- **Complexity:** ${report.complexityLabel} (score ${report.complexityScore})")
    if (report.detectedPatterns.isNotEmpty()) {
        appendLine("- **Patterns:** ${report.detectedPatterns.joinToString(", ")}")
    }
    if (report.symbols.isNotEmpty()) {
        appendLine()
        appendLine("## Symbols")
        report.symbols.forEach { appendLine("- `L${it.line}` ${it.kind} **${it.name}**") }
    }
    if (report.imports.isNotEmpty()) {
        appendLine()
        appendLine("## Imports")
        report.imports.forEach { appendLine("- `$it`") }
    }
    if (report.securityHints.isNotEmpty()) {
        appendLine()
        appendLine("## Review Cues")
        report.securityHints.forEach { appendLine("- $it") }
    }
}
