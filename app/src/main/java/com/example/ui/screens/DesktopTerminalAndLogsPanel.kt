package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ToolExecutionLog
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.ComputerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TerminalTab { SHELL, BUILD_LOGS }

private enum class BuildLogFilter(val label: String) {
    ALL("All"),
    COMMANDS("Commands"),
    ERRORS("Errors"),
    TOOLS("Tools")
}

private val TermBg = Color(0xFF050608)
private val TermSurface = Color(0xFF0D1117)
private val TermCard = Color(0xFF161B22)
private val TermBorder = Color(0xFF30363D)
private val TermText = Color(0xFFE6EDF3)
private val TermMuted = Color(0xFF8B949E)
private val TermError = Color(0xFFFF7B72)
private val TermAccentBlue = Color(0xFF58A6FF)
private val TermWarn = Color(0xFFD29922)

@Composable
internal fun DesktopTerminalContent(
    botSlug: String,
    computerState: ComputerUiState,
    hasControl: Boolean,
    showInputTrigger: Int,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onTakeControl: () -> Unit,
    toolLogs: List<ToolExecutionLog> = emptyList(),
    onSetRealLinuxMode: (Boolean) -> Unit = {},
    onStopCommand: () -> Unit = {},
    onClearToolLogs: () -> Unit = {},
    onAskBotAboutLog: (String) -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(TerminalTab.SHELL) }
    val errorCount by remember(toolLogs) {
        derivedStateOf { toolLogs.count { !it.isSuccess } }
    }

    LaunchedEffect(showInputTrigger) {
        if (showInputTrigger > 0 && !hasControl) {
            onTakeControl()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TermBg)
    ) {
        // Segmented Shell / Build Logs header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermSurface)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TerminalSegmentTab(
                label = "Shell",
                icon = Icons.Outlined.Terminal,
                selected = activeTab == TerminalTab.SHELL,
                badgeCount = 0,
                badgeIsError = false,
                testTag = "desktop_terminal_tab_shell",
                onClick = { activeTab = TerminalTab.SHELL }
            )
            TerminalSegmentTab(
                label = "Build Logs",
                icon = Icons.Outlined.ReceiptLong,
                selected = activeTab == TerminalTab.BUILD_LOGS,
                badgeCount = if (errorCount > 0) errorCount else toolLogs.size,
                badgeIsError = errorCount > 0,
                testTag = "desktop_terminal_tab_logs",
                onClick = { activeTab = TerminalTab.BUILD_LOGS }
            )
            Spacer(modifier = Modifier.weight(1f))
            if (activeTab == TerminalTab.SHELL) {
                ShellModeTogglePill(
                    isRealLinux = computerState.useRealLinuxShell,
                    onToggle = { onSetRealLinuxMode(!computerState.useRealLinuxShell) }
                )
            }
        }
        HorizontalDivider(color = TermBorder, thickness = 1.dp)

        when (activeTab) {
            TerminalTab.SHELL -> LinuxShellPane(
                botSlug = botSlug,
                computerState = computerState,
                onRunCommand = onRunCommand,
                onClearTerminal = onClearTerminal,
                onStopCommand = onStopCommand,
                onAskBotAboutError = onAskBotAboutLog
            )

            TerminalTab.BUILD_LOGS -> BuildLogsPane(
                toolLogs = toolLogs,
                onClearToolLogs = onClearToolLogs,
                onAskBotToFix = onAskBotAboutLog
            )
        }
    }
}

@Composable
private fun TerminalSegmentTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    badgeCount: Int,
    badgeIsError: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    val fg = if (selected) TermText else TermMuted
    val bg = if (selected) TermCard else Color.Transparent
    val border = if (selected) TermBorder else Color.Transparent

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) workspaceColors.success else TermMuted,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MonoCodeStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = fg,
                maxLines = 1
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (badgeIsError) TermError.copy(alpha = 0.22f)
                            else TermBorder.copy(alpha = 0.65f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badgeCount.coerceAtMost(99).toString(),
                        style = MonoCodeStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = if (badgeIsError) TermError else TermText
                    )
                }
            }
        }
    }
}

@Composable
private fun ShellModeTogglePill(
    isRealLinux: Boolean,
    onToggle: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    val accent = if (isRealLinux) workspaceColors.success else TermWarn

    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("desktop_terminal_mode_toggle")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = if (isRealLinux) "Linux sh" else "Sandbox",
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LinuxShellPane(
    botSlug: String,
    computerState: ComputerUiState,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onStopCommand: () -> Unit,
    onAskBotAboutError: (String) -> Unit
) {
    val context = LocalContext.current
    val workspaceColors = LocalWorkspaceColors.current
    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    val quickCmds = remember(computerState.useRealLinuxShell) {
        if (computerState.useRealLinuxShell) {
            listOf("uname -a", "ls -la", "pwd", "id", "df -h", "free -h", "env", "ls /shared", "ps", "help")
        } else {
            listOf("help", "ls -la", "tree", "env", "ls /shared")
        }
    }

    LaunchedEffect(computerState.terminalHistory.size) {
        historyCursor = -1
        if (computerState.terminalHistory.isNotEmpty()) {
            listState.animateScrollToItem(computerState.terminalHistory.lastIndex)
        }
    }

    val hostLabel = if (computerState.useRealLinuxShell) "$botSlug@android" else "$botSlug@sandbox"
    val cwdDisplay = computerState.currentWorkingDir.ifBlank { "~" }

    Column(modifier = Modifier.fillMaxSize()) {
        // Working dir + exit status + copy/clear micro toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF090C10))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "cwd: $cwdDisplay",
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = TermAccentBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            computerState.lastExitCode?.let { code ->
                val ok = code == 0
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (ok) workspaceColors.success.copy(alpha = 0.16f)
                            else TermError.copy(alpha = 0.2f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "exit $code",
                        style = MonoCodeStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        color = if (ok) workspaceColors.success else TermError
                    )
                }
            }
            if (computerState.terminalHistory.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val transcript = computerState.terminalHistory.joinToString("\n\n") { entry ->
                            val header = "$hostLabel:${entry.workingDir}$ ${entry.command}"
                            if (entry.output.isNotBlank()) "$header\n${entry.output}" else header
                        }
                        copyToClipboard(context, "Terminal Output", transcript)
                    },
                    modifier = Modifier.testTag("desktop_terminal_copy")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy terminal output",
                        tint = TermMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
                IconButton(
                    onClick = onClearTerminal,
                    modifier = Modifier.testTag("desktop_terminal_clear")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Clear terminal output",
                        tint = TermMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = TermBorder.copy(alpha = 0.6f), thickness = 1.dp)

        // Selectable terminal output stream
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "term_banner") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (computerState.useRealLinuxShell) {
                                "Linux Shell Ready (/system/bin/sh · app-private workspace)"
                            } else {
                                "Sandbox Shell Ready (pure-Kotlin workspace interpreter)"
                            },
                            style = MonoCodeStyle.copy(fontSize = 10.sp),
                            color = TermMuted
                        )
                        Text(
                            text = "$hostLabel:$cwdDisplay$ _",
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = workspaceColors.success
                        )
                    }
                }
                if (computerState.terminalHistory.isEmpty()) {
                    item(key = "term_hint") {
                        Text(
                            text = "Try 'uname -a', 'ls -la', 'cd /shared', pipes (|), or tap a quick chip below.",
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = Color(0xFF6E7681)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = computerState.terminalHistory,
                        key = { idx, entry -> "term_${idx}_${entry.command.hashCode()}_${entry.durationMs}" }
                    ) { _, entry ->
                        val entryHost = if (entry.isRealShell) "$botSlug@android" else "$botSlug@sandbox"
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$entryHost:${entry.workingDir}$ ${entry.command}",
                                    style = MonoCodeStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = workspaceColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (entry.isSuccess) {
                                        "${entry.durationMs}ms"
                                    } else {
                                        "exit ${entry.exitCode} · ${entry.durationMs}ms"
                                    },
                                    style = MonoCodeStyle.copy(fontSize = 9.sp),
                                    color = if (entry.isSuccess) TermMuted else TermError,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                            if (entry.output.isNotBlank()) {
                                Text(
                                    text = entry.output,
                                    style = MonoCodeStyle.copy(fontSize = 11.sp, lineHeight = 15.sp),
                                    color = if (entry.isSuccess) TermText else TermError
                                )
                            }
                            if (!entry.isSuccess) {
                                Surface(
                                    onClick = {
                                        onAskBotAboutError(
                                            "Debug this shell command failure:\nCommand: `${entry.command}`\nDir: `${entry.workingDir}`\nExit code: ${entry.exitCode}\nOutput:\n```\n${entry.output.take(1500)}\n```"
                                        )
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    color = TermError.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, TermError.copy(alpha = 0.4f)),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = TermError,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Ask Bot to Fix",
                                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                            color = TermError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickCmds.forEach { preset ->
                Surface(
                    onClick = { onRunCommand(preset) },
                    shape = RoundedCornerShape(6.dp),
                    color = TermCard,
                    border = BorderStroke(1.dp, TermBorder),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = preset,
                        style = MonoCodeStyle.copy(fontSize = 10.sp),
                        color = Color(0xFFC9D1D9),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = TermBorder, thickness = 1.dp)

        // Prompt input bar with command history Up/Down and Stop button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermSurface)
                .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Up/Down history recall buttons
            IconButton(
                onClick = {
                    val hist = computerState.terminalHistory
                    if (hist.isNotEmpty()) {
                        val nextIdx = if (historyCursor < 0) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                        historyCursor = nextIdx
                        commandInput = hist[nextIdx].command
                    }
                },
                enabled = computerState.terminalHistory.isNotEmpty()
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "Previous command",
                    tint = if (computerState.terminalHistory.isNotEmpty()) TermMuted else Color(0xFF3A414A),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = {
                    val hist = computerState.terminalHistory
                    if (historyCursor >= 0 && hist.isNotEmpty()) {
                        val nextIdx = historyCursor + 1
                        if (nextIdx >= hist.size) {
                            historyCursor = -1
                            commandInput = ""
                        } else {
                            historyCursor = nextIdx
                            commandInput = hist[nextIdx].command
                        }
                    }
                },
                enabled = historyCursor >= 0
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Next command",
                    tint = if (historyCursor >= 0) TermMuted else Color(0xFF3A414A),
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = "$",
                style = MonoCodeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = workspaceColors.success,
                modifier = Modifier.padding(end = 6.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (commandInput.isEmpty()) {
                    Text(
                        text = if (computerState.useRealLinuxShell) "Linux command…" else "Sandbox command…",
                        style = MonoCodeStyle.copy(fontSize = 12.sp),
                        color = Color(0xFF6E7681)
                    )
                }
                BasicTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    singleLine = true,
                    textStyle = MonoCodeStyle.copy(fontSize = 12.sp, color = Color(0xFFF0F6FC)),
                    cursorBrush = SolidColor(workspaceColors.success),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank() && !computerState.isRunningCommand) {
                                onRunCommand(commandInput)
                                commandInput = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("desktop_terminal_input")
                )
            }

            if (computerState.isRunningCommand) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(14.dp),
                    strokeWidth = 2.dp,
                    color = workspaceColors.success
                )
                IconButton(
                    onClick = onStopCommand,
                    modifier = Modifier.testTag("desktop_terminal_stop")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Stop running command",
                        tint = TermError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            onRunCommand(commandInput)
                            commandInput = ""
                        }
                    },
                    enabled = commandInput.isNotBlank(),
                    modifier = Modifier.testTag("desktop_terminal_run")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "Run command",
                        tint = if (commandInput.isNotBlank()) workspaceColors.success else Color(0xFF484F58),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildLogsPane(
    toolLogs: List<ToolExecutionLog>,
    onClearToolLogs: () -> Unit,
    onAskBotToFix: (String) -> Unit
) {
    val context = LocalContext.current
    val workspaceColors = LocalWorkspaceColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(BuildLogFilter.ALL) }
    var expandedLogId by remember { mutableStateOf<Long?>(null) }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val filteredLogs by remember(toolLogs, searchQuery, selectedFilter) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            toolLogs
                .sortedByDescending { it.createdAt }
                .filter { log ->
                    val filterOk = when (selectedFilter) {
                        BuildLogFilter.ALL -> true
                        BuildLogFilter.COMMANDS -> log.toolName in setOf("linux_sh", "run_command", "run_script")
                        BuildLogFilter.ERRORS -> !log.isSuccess
                        BuildLogFilter.TOOLS -> log.toolName !in setOf("linux_sh", "run_command")
                    }
                    val queryOk = q.isEmpty() ||
                        log.toolName.lowercase(Locale.ROOT).contains(q) ||
                        log.summary.lowercase(Locale.ROOT).contains(q) ||
                        log.outputPreview.lowercase(Locale.ROOT).contains(q)
                    filterOk && queryOk
                }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & actions row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF090C10))
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = TermMuted,
                modifier = Modifier.size(14.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Filter build & agent logs…",
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = Color(0xFF6E7681)
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = TermText),
                    cursorBrush = SolidColor(TermAccentBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("desktop_logs_search")
                )
            }
            if (filteredLogs.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val dumped = filteredLogs.joinToString("\n\n") { log ->
                            val status = if (log.isSuccess) "OK" else "FAIL"
                            "[${timeFormat.format(Date(log.createdAt))}] [$status] (${log.toolName}) ${log.summary} (${log.durationMs}ms)\n${log.outputPreview}"
                        }
                        copyToClipboard(context, "Agent Build Logs", dumped)
                    },
                    modifier = Modifier.testTag("desktop_logs_copy")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy logs",
                        tint = TermMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (toolLogs.isNotEmpty()) {
                IconButton(
                    onClick = onClearToolLogs,
                    modifier = Modifier.testTag("desktop_logs_clear")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Clear build logs",
                        tint = TermMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Filter chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TermSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BuildLogFilter.entries.forEach { filter ->
                val selected = selectedFilter == filter
                val chipColor = when {
                    selected && filter == BuildLogFilter.ERRORS -> TermError.copy(alpha = 0.2f)
                    selected -> TermAccentBlue.copy(alpha = 0.2f)
                    else -> TermCard
                }
                val chipBorder = when {
                    selected && filter == BuildLogFilter.ERRORS -> TermError.copy(alpha = 0.55f)
                    selected -> TermAccentBlue.copy(alpha = 0.55f)
                    else -> TermBorder
                }
                val chipText = when {
                    selected && filter == BuildLogFilter.ERRORS -> TermError
                    selected -> TermAccentBlue
                    else -> TermMuted
                }
                Surface(
                    onClick = { selectedFilter = filter },
                    shape = RoundedCornerShape(6.dp),
                    color = chipColor,
                    border = BorderStroke(1.dp, chipBorder),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = filter.label,
                        style = MonoCodeStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = chipText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = TermBorder, thickness = 1.dp)

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (toolLogs.isEmpty()) {
                        "No build or agent logs yet.\nRun a Linux command or let the agent execute tools."
                    } else {
                        "No logs match the current filter."
                    },
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = TermMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = filteredLogs,
                    key = { "${it.id}_${it.createdAt}_${it.toolName}" }
                ) { log ->
                    val expanded = expandedLogId == log.id
                    val statusColor = if (log.isSuccess) workspaceColors.success else TermError
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TermCard,
                        border = BorderStroke(
                            1.dp,
                            if (!log.isSuccess) TermError.copy(alpha = 0.4f) else TermBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                expandedLogId = if (expanded) null else log.id
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (log.isSuccess) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = if (log.isSuccess) "Succeeded" else "Failed",
                                    tint = statusColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(TermAccentBlue.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = log.toolName,
                                        style = MonoCodeStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                                        color = TermAccentBlue
                                    )
                                }
                                Text(
                                    text = timeFormat.format(Date(log.createdAt)),
                                    style = MonoCodeStyle.copy(fontSize = 9.sp),
                                    color = TermMuted
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${log.durationMs}ms",
                                    style = MonoCodeStyle.copy(fontSize = 9.sp),
                                    color = TermMuted
                                )
                            }
                            Text(
                                text = log.summary,
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                color = TermText,
                                maxLines = if (expanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            AnimatedVisibility(visible = expanded && log.outputPreview.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    SelectionContainer {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(TermBg)
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = log.outputPreview,
                                                style = MonoCodeStyle.copy(fontSize = 10.sp, lineHeight = 14.sp),
                                                color = if (log.isSuccess) TermText else TermError
                                            )
                                        }
                                    }
                                    if (!log.isSuccess) {
                                        TextButton(
                                            onClick = {
                                                onAskBotToFix(
                                                    "Analyze and fix this agent/build error:\nTool: `${log.toolName}`\nSummary: `${log.summary}`\nDuration: ${log.durationMs}ms\nOutput:\n```\n${log.outputPreview.take(1500)}\n```"
                                                )
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = TermError,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Ask Bot to Fix",
                                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                                color = TermError
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
}
