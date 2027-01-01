package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BotThread
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.ToolExecutionLog
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.ComputerUiState
import java.util.Locale

@Composable
internal fun DesktopTrackpadOverlay(
    pointerFraction: Offset,
    onMoveDelta: (dxFrac: Float, dyFrac: Float) -> Unit,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    onScrollDelta: (Float) -> Unit,
    onCloseTrackpad: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var sensitivity by remember { mutableFloatStateOf(1.5f) }
    var lastTouchDelta by remember { mutableStateOf<Offset?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xEB10141B),
        border = BorderStroke(1.dp, Color(0xFF2D3646)),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("desktop_trackpad_panel")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Trackpad Header: coordinates, sensitivity toggle, close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mouse,
                    contentDescription = null,
                    tint = Color(0xFF58A6FF),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "TRACKPAD",
                    style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFFE6EDF3)
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "X:%.2f Y:%.2f",
                        pointerFraction.x,
                        pointerFraction.y
                    ),
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = workspaceColors.success,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = {
                        haptics.selectionTick()
                        sensitivity = when (sensitivity) {
                            1.0f -> 1.5f
                            1.5f -> 2.2f
                            else -> 1.0f
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF1A2230),
                    border = BorderStroke(1.dp, Color(0xFF30363D)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("trackpad_sensitivity_button")
                ) {
                    Text(
                        text = "${sensitivity}x",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF79C0FF),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.tap()
                        onCloseTrackpad()
                    },
                    modifier = Modifier.testTag("trackpad_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close trackpad mode",
                        tint = Color(0xFF8B949E),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Touch Surface + Right-side Scroll Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF090D13))
                        .pointerInput(sensitivity) {
                            detectDragGestures(
                                onDragEnd = { lastTouchDelta = null },
                                onDragCancel = { lastTouchDelta = null }
                            ) { change, dragAmount ->
                                change.consume()
                                lastTouchDelta = change.position
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                onMoveDelta(
                                    (dragAmount.x / w) * sensitivity,
                                    (dragAmount.y / h) * sensitivity
                                )
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    haptics.selectionTick()
                                    onLeftClick()
                                }
                            )
                        }
                        .testTag("trackpad_touch_surface")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 22.dp.toPx()
                        var gx = step
                        while (gx < size.width) {
                            var gy = step
                            while (gy < size.height) {
                                drawCircle(
                                    color = Color(0xFF2B3442),
                                    radius = 1.2.dp.toPx(),
                                    center = Offset(gx, gy)
                                )
                                gy += step
                            }
                            gx += step
                        }
                        lastTouchDelta?.let { touchPos ->
                            drawCircle(
                                color = Color(0x4458A6FF),
                                radius = 18.dp.toPx(),
                                center = touchPos
                            )
                        }
                    }
                    Text(
                        text = "Drag to move cursor · Tap to click",
                        style = MonoCodeStyle.copy(fontSize = 10.sp),
                        color = Color(0xFF6E7681),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    )
                }

                // Vertical Scroll Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF141A24),
                    border = BorderStroke(1.dp, Color(0xFF2B3442)),
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onScrollDelta(dragAmount.y)
                            }
                        }
                        .testTag("trackpad_scroll_strip")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                haptics.selectionTick()
                                onScrollDelta(-140f)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowUp,
                                contentDescription = "Scroll up",
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "SCR",
                            style = MonoCodeStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = Color(0xFF6E7681)
                        )
                        IconButton(
                            onClick = {
                                haptics.selectionTick()
                                onScrollDelta(140f)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Scroll down",
                                tint = Color(0xFF8B949E),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Left / Right Click Tactile Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        haptics.selectionTick()
                        onLeftClick()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1A2230),
                    border = BorderStroke(1.dp, Color(0xFF30363D)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("trackpad_left_click")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Left Click",
                            style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFE6EDF3)
                        )
                    }
                }
                Surface(
                    onClick = {
                        haptics.tap()
                        onRightClick()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1A2230),
                    border = BorderStroke(1.dp, Color(0xFF30363D)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("trackpad_right_click")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Right Click",
                            style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF79C0FF)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopProcessMonitorContent(
    botSlug: String,
    activeThreadId: String,
    allThreads: List<BotThread>,
    runningThreadIds: Set<String>,
    pendingApprovals: List<PendingToolApproval>,
    isBotStreaming: Boolean,
    activeStatusLabel: String?,
    computerState: ComputerUiState,
    toolLogs: List<ToolExecutionLog>,
    onStopBotExecution: (String) -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenScripts: () -> Unit,
    onClearToolLogs: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = rememberWorkspaceHaptics()
    var expandedLogId by remember { mutableIntStateOf(-1) }

    val runningBots = remember(allThreads, runningThreadIds) {
        allThreads.filter { it.id in runningThreadIds }
    }
    val isBusy = isBotStreaming ||
        runningThreadIds.isNotEmpty() ||
        computerState.isRunningCommand ||
        computerState.isRunningScript ||
        computerState.isBrowsing

    val pulseTransition = rememberInfiniteTransition(label = "proc_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "proc_pulse_alpha"
    )

    val runtime = remember { Runtime.getRuntime() }
    val usedMb = remember(toolLogs.size, computerState.terminalHistory.size, isBusy) {
        ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).coerceAtLeast(1)
    }
    val maxMb = remember { (runtime.maxMemory() / (1024 * 1024)).coerceAtLeast(1) }
    val memFraction = (usedMb.toFloat() / maxMb.toFloat()).coerceIn(0.06f, 1f)
    val cpuLoad = when {
        runningBots.isNotEmpty() && (computerState.isRunningCommand || computerState.isRunningScript) -> 0.84f
        isBusy -> 0.56f
        pendingApprovals.isNotEmpty() -> 0.28f
        else -> 0.12f
    }
    val totalWorkspaceBytes = remember(computerState.workspaceFiles) {
        computerState.workspaceFiles.sumOf { it.sizeBytes }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D12))
            .testTag("desktop_process_monitor"),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Telemetry Header Card
        item(key = "monitor_telemetry") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF111620),
                border = BorderStroke(
                    1.dp,
                    if (isBusy) workspaceColors.success.copy(alpha = 0.45f) else Color(0xFF28303E)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isBusy) workspaceColors.success.copy(alpha = pulseAlpha)
                                    else Color(0xFF8B949E)
                                )
                        )
                        Text(
                            text = "$botSlug@sandbox · ${if (isBusy) "EXECUTING" else "IDLE"}",
                            style = MonoCodeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = Color(0xFFF0F6FC),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${runningBots.size} active",
                            style = MonoCodeStyle.copy(fontSize = 10.sp),
                            color = if (runningBots.isNotEmpty()) workspaceColors.success else Color(0xFF8B949E)
                        )
                    }

                    // CPU & Heap Bars
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("SANDBOX CPU", style = MonoCodeStyle.copy(fontSize = 9.sp), color = Color(0xFF8B949E))
                                Text("${(cpuLoad * 100).toInt()}%", style = MonoCodeStyle.copy(fontSize = 9.sp), color = Color(0xFF79C0FF))
                            }
                            LinearProgressIndicator(
                                progress = { cpuLoad },
                                color = if (cpuLoad > 0.7f) workspaceColors.warning else Color(0xFF58A6FF),
                                trackColor = Color(0xFF1F2733),
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("VM HEAP", style = MonoCodeStyle.copy(fontSize = 9.sp), color = Color(0xFF8B949E))
                                Text("${usedMb}M/${maxMb}M", style = MonoCodeStyle.copy(fontSize = 9.sp), color = workspaceColors.success)
                            }
                            LinearProgressIndicator(
                                progress = { memFraction },
                                color = workspaceColors.success,
                                trackColor = Color(0xFF1F2733),
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                            )
                        }
                    }

                    // Files & Quick Navigation Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${computerState.workspaceFiles.size} files (${totalWorkspaceBytes / 1024} KB) · ${toolLogs.size} logs",
                            style = MonoCodeStyle.copy(fontSize = 10.sp),
                            color = Color(0xFF8B949E)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onOpenTerminal,
                                border = BorderStroke(1.dp, Color(0xFF30363D)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("TTY", style = MonoCodeStyle.copy(fontSize = 10.sp), color = Color(0xFFE6EDF3))
                            }
                            OutlinedButton(
                                onClick = onOpenScripts,
                                border = BorderStroke(1.dp, Color(0xFF30363D)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scripts", style = MonoCodeStyle.copy(fontSize = 10.sp), color = Color(0xFFE6EDF3))
                            }
                        }
                    }
                }
            }
        }

        // Active Bot Processes
        item(key = "monitor_active_header") {
            Text(
                text = "ACTIVE BOT PROCESSES (${runningBots.size + if (computerState.isRunningCommand || computerState.isRunningScript) 1 else 0})",
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = Color(0xFF8B949E)
            )
        }

        if (runningBots.isEmpty() && !computerState.isRunningCommand && !computerState.isRunningScript && pendingApprovals.isEmpty()) {
            item(key = "monitor_no_active") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111620),
                    border = BorderStroke(1.dp, Color(0xFF21262D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No active background bot processes. Send a prompt or run a script to observe live execution.",
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = Color(0xFF8B949E),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            itemsIndexed(runningBots, key = { _, bot -> "proc_bot_${bot.id}" }) { idx, bot ->
                val statusText = if (bot.id == activeThreadId && !activeStatusLabel.isNullOrBlank()) {
                    activeStatusLabel
                } else {
                    "Executing agent turn…"
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111A16),
                    border = BorderStroke(1.dp, workspaceColors.success.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "PID ${2040 + idx}",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = workspaceColors.success
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${bot.title} (${bot.roleLabel})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFF0F6FC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusText,
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = Color(0xFF79C0FF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                onStopBotExecution(bot.id)
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("monitor_stop_bot_${bot.id}")
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop", style = MonoCodeStyle.copy(fontSize = 10.sp))
                        }
                    }
                }
            }

            if (computerState.isRunningCommand || computerState.isRunningScript) {
                item(key = "proc_sandbox_exec") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141925),
                        border = BorderStroke(1.dp, Color(0xFF58A6FF).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "PID 1042",
                                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFF58A6FF)
                            )
                            Text(
                                text = if (computerState.isRunningScript) "python3 / bash sandbox-vm" else "sandbox-sh executor",
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = Color(0xFFE6EDF3),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "RUN",
                                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = workspaceColors.success
                            )
                        }
                    }
                }
            }

            itemsIndexed(pendingApprovals, key = { _, app -> "proc_wait_${app.id}" }) { idx, approval ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1F1910),
                    border = BorderStroke(1.dp, workspaceColors.warning.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "PID ${3100 + idx}",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = workspaceColors.warning
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${approval.botTitle} · ${approval.toolName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFF0F6FC)
                            )
                            Text(
                                text = approval.targetSummary,
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = Color(0xFF8B949E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "WAIT",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = workspaceColors.warning
                        )
                    }
                }
            }
        }

        // Recent Tool & Sandbox Process History
        item(key = "monitor_history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EXECUTION TRACE (${toolLogs.size})",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFF8B949E)
                )
                if (toolLogs.isNotEmpty()) {
                    TextButton(onClick = onClearToolLogs) {
                        Text("Clear", style = MonoCodeStyle.copy(fontSize = 11.sp), color = Color(0xFF79C0FF))
                    }
                }
            }
        }

        if (toolLogs.isEmpty()) {
            item(key = "monitor_no_logs") {
                Text(
                    text = "No tool executions recorded for this bot yet.",
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = Color(0xFF6E7681)
                )
            }
        } else {
            itemsIndexed(toolLogs.take(25), key = { idx, log -> "trace_${log.id}_$idx" }) { idx, log ->
                val isExpanded = expandedLogId == idx
                val statusColor = if (log.isSuccess) workspaceColors.success else MaterialTheme.colorScheme.error
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111620),
                    border = BorderStroke(1.dp, Color(0xFF21262D)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedLogId = if (isExpanded) -1 else idx
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "[${if (log.isSuccess) "OK" else "ERR"}]",
                                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = statusColor
                            )
                            Text(
                                text = log.toolName,
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF79C0FF)
                            )
                            Text(
                                text = log.summary,
                                style = MonoCodeStyle.copy(fontSize = 10.5.sp),
                                color = Color(0xFFE6EDF3),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${log.durationMs}ms",
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = Color(0xFF8B949E)
                            )
                        }
                        AnimatedVisibility(visible = isExpanded && log.outputPreview.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizontalDivider(color = Color(0xFF21262D))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF06080B),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = log.outputPreview,
                                        style = MonoCodeStyle.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                                        color = Color(0xFFC9D1D9),
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            haptics.selectionTick()
                                            clipboard.setText(AnnotatedString(log.outputPreview))
                                        }
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy Output", style = MonoCodeStyle.copy(fontSize = 10.sp))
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
