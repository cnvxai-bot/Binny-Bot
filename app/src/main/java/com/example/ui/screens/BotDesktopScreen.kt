package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.FileScope
import com.example.domain.model.ToolExecutionLog
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.viewmodel.ComputerUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class ConnectionPhase {
    INTRO,
    CONNECTING,
    DESKTOP
}

@Composable
fun BotDesktopScreen(
    thread: BotThread,
    initialApp: DesktopApp,
    playConnectionIntro: Boolean,
    computerState: ComputerUiState,
    memories: List<BotMemory>,
    toolLogs: List<ToolExecutionLog>,
    isBotStreaming: Boolean,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onSelectFileScope: (FileScope) -> Unit,
    onRefreshFiles: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSaveFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenHexFile: (String, FileScope) -> Unit,
    onImportBinaryUri: (android.net.Uri) -> Unit,
    onCreateEmptyHexBuffer: (String) -> Unit,
    onSaveHexBytes: (String, ByteArray, FileScope) -> Unit,
    onCloseHexFile: () -> Unit,
    onAskBotAboutHexSlice: (String) -> Unit,
    onBrowseUrl: (String) -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearToolLogs: () -> Unit,
    onSelectSpawnedBot: (String) -> Unit,
    onDismiss: () -> Unit,
    initialDecompilerSource: String = "",
    initialDecompilerTrigger: Int = 0,
    onRunScript: (language: String, code: String, scriptPath: String?, saveFirst: Boolean) -> Unit = { _, _, _, _ -> },
    onClearScriptHistory: () -> Unit = {},
    onLoadScriptFile: (path: String, onLoaded: (String) -> Unit) -> Unit = { _, _ -> },
    initialScriptSource: String = "",
    initialScriptLanguage: String = "python",
    initialScriptTrigger: Int = 0
) {
    var phase by remember(thread.id, playConnectionIntro) {
        mutableStateOf(if (playConnectionIntro) ConnectionPhase.INTRO else ConnectionPhase.DESKTOP)
    }
    var activeApp by remember(initialApp) { mutableStateOf<DesktopApp?>(initialApp) }
    var isMaximized by remember { mutableStateOf(false) }
    var hasControl by remember { mutableStateOf(!playConnectionIntro) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showStartMenu by remember { mutableStateOf(false) }
    var keyboardTrigger by remember { mutableIntStateOf(0) }
    var decompilerSource by remember(initialDecompilerTrigger) { mutableStateOf(initialDecompilerSource) }
    var decompilerTrigger by remember(initialDecompilerTrigger) { mutableIntStateOf(initialDecompilerTrigger) }
    var scriptSource by remember(initialScriptTrigger) { mutableStateOf(initialScriptSource) }
    var scriptLanguage by remember(initialScriptTrigger) { mutableStateOf(initialScriptLanguage) }
    var scriptTrigger by remember(initialScriptTrigger) { mutableIntStateOf(initialScriptTrigger) }

    // Window drag offset (normalized dp-space pixels inside desktop viewport)
    var windowOffset by remember { mutableStateOf(Offset.Zero) }
    // Virtual pointer position (0..1 fraction of desktop frame)
    var pointerTarget by remember { mutableStateOf(Offset(0.56f, 0.72f)) }
    val animatedPointer by animateOffsetAsState(
        targetValue = pointerTarget,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.85f),
        label = "desktop_cursor"
    )

    LaunchedEffect(thread.id) {
        onRefreshFiles()
    }

    LaunchedEffect(playConnectionIntro) {
        if (playConnectionIntro) {
            phase = ConnectionPhase.INTRO
            delay(850L)
            phase = ConnectionPhase.CONNECTING
            delay(750L)
            phase = ConnectionPhase.DESKTOP
            // Gently glide pointer to the active dock icon like the reference video
            pointerTarget = when (initialApp) {
                DesktopApp.FILES -> Offset(0.32f, 0.94f)
                DesktopApp.BROWSER -> Offset(0.38f, 0.94f)
                DesktopApp.TERMINAL -> Offset(0.44f, 0.94f)
                DesktopApp.SCRIPT_CONSOLE -> Offset(0.50f, 0.94f)
                DesktopApp.HEX_EDITOR -> Offset(0.56f, 0.94f)
                DesktopApp.DECOMPILER -> Offset(0.62f, 0.94f)
                DesktopApp.MEMORY -> Offset(0.68f, 0.94f)
            }
        }
    }

    val botSlug = remember(thread.title) {
        thread.title.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "")
            .take(12)
            .ifBlank { "bot" }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        WithSafeTextToolbar {
        val desktopFocus = LocalFocusManager.current
        val desktopKeyboard = LocalSoftwareKeyboardController.current
        val desktopToolbar = LocalTextToolbar.current
        val safeDismiss = {
            dismissWithTextCleanup(desktopFocus, desktopKeyboard, desktopToolbar, onDismiss)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("bot_desktop_screen")
        ) {
            // Top Bar (matches video 00:03-00:14)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = safeDismiss,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("desktop_close_button")
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                BotAvatar(
                    shape = thread.avatarShape,
                    accentHex = thread.accentHex,
                    size = 26.dp,
                    style = thread.avatarStyle,
                    eyeStyleArch = thread.avatarStyle == BotAvatarStyle.FLAT,
                    animated = true,
                    interactive = true,
                    isThinking = isBotStreaming
                )
                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { showHelpDialog = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("desktop_help_button")
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = stringResource(R.string.cd_computer_help),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Center Stage: Intro -> Connecting -> Live Desktop Wallpaper
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 68.dp, bottom = 78.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "desktop_phase"
                ) { currentPhase ->
                    when (currentPhase) {
                        ConnectionPhase.INTRO -> {
                            Text(
                                text = stringResource(R.string.computer_intro_message),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }

                        ConnectionPhase.CONNECTING -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = stringResource(R.string.computer_connecting_message),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                            }
                        }

                        ConnectionPhase.DESKTOP -> {
                            LiveDesktopFrame(
                                botSlug = botSlug,
                                activeApp = activeApp,
                                isMaximized = isMaximized,
                                windowOffset = windowOffset,
                                hasControl = hasControl,
                                pointerFraction = animatedPointer,
                                showStartMenu = showStartMenu,
                                isBotBusy = isBotStreaming || computerState.isRunningCommand || computerState.isRunningScript || computerState.isBrowsing,
                                computerState = computerState,
                                memories = memories,
                                toolLogs = toolLogs,
                                keyboardTrigger = keyboardTrigger,
                                onWindowDrag = { dx, dy -> windowOffset += Offset(dx, dy) },
                                onSelectApp = { app ->
                                    activeApp = app
                                    windowOffset = Offset.Zero
                                    showStartMenu = false
                                    pointerTarget = when (app) {
                                        DesktopApp.FILES -> Offset(0.32f, 0.94f)
                                        DesktopApp.BROWSER -> Offset(0.38f, 0.94f)
                                        DesktopApp.TERMINAL -> Offset(0.44f, 0.94f)
                                        DesktopApp.SCRIPT_CONSOLE -> Offset(0.50f, 0.94f)
                                        DesktopApp.HEX_EDITOR -> Offset(0.56f, 0.94f)
                                        DesktopApp.DECOMPILER -> Offset(0.62f, 0.94f)
                                        DesktopApp.MEMORY -> Offset(0.68f, 0.94f)
                                    }
                                },
                                onToggleStartMenu = { showStartMenu = !showStartMenu },
                                onDismissStartMenu = { showStartMenu = false },
                                onMinimizeWindow = { activeApp = null },
                                onToggleMaximize = {
                                    isMaximized = !isMaximized
                                    windowOffset = Offset.Zero
                                },
                                onCloseWindow = {
                                    activeApp = null
                                    isMaximized = false
                                },
                                onMovePointer = { frac -> pointerTarget = frac },
                                onTakeControl = { hasControl = true },
                                onRunCommand = onRunCommand,
                                onClearTerminal = onClearTerminal,
                                onSelectFileScope = onSelectFileScope,
                                onRefreshFiles = onRefreshFiles,
                                onOpenFile = onOpenFile,
                                onCloseFile = onCloseFile,
                                onSaveFile = onSaveFile,
                                onDeleteFile = onDeleteFile,
                                onOpenHexFile = onOpenHexFile,
                                onImportBinaryUri = onImportBinaryUri,
                                onCreateEmptyHexBuffer = onCreateEmptyHexBuffer,
                                onSaveHexBytes = onSaveHexBytes,
                                onCloseHexFile = onCloseHexFile,
                                onAskBotAboutHexSlice = { prompt ->
                                    onAskBotAboutHexSlice(prompt)
                                    onDismiss()
                                },
                                decompilerSource = decompilerSource,
                                decompilerTrigger = decompilerTrigger,
                                onOpenDecompilerWithSource = { src ->
                                    decompilerSource = src
                                    decompilerTrigger++
                                    activeApp = DesktopApp.DECOMPILER
                                },
                                scriptSource = scriptSource,
                                scriptLanguage = scriptLanguage,
                                scriptTrigger = scriptTrigger,
                                onRunScript = onRunScript,
                                onClearScriptHistory = onClearScriptHistory,
                                onLoadScriptFile = onLoadScriptFile,
                                onOpenScriptsWithSource = { lang, src ->
                                    scriptLanguage = lang
                                    scriptSource = src
                                    scriptTrigger++
                                    activeApp = DesktopApp.SCRIPT_CONSOLE
                                },
                                onBrowseUrl = onBrowseUrl,
                                onAddMemory = onAddMemory,
                                onDeleteMemory = onDeleteMemory,
                                onClearToolLogs = onClearToolLogs,
                                onOpenSpawnedBot = { id ->
                                    onSelectSpawnedBot(id)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Control Bar matching video 00:04 - 00:14
            if (phase != ConnectionPhase.INTRO) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (hasControl) {
                        Surface(
                            onClick = {
                                activeApp = DesktopApp.TERMINAL
                                keyboardTrigger++
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("desktop_keyboard_button")
                        ) {
                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Keyboard,
                                    contentDescription = "Open terminal input",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(LocalWorkspaceColors.current.success)
                                )
                                Text(
                                    text = "You have control",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            onClick = { hasControl = false },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("desktop_release_control_button")
                        ) {
                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.TouchApp,
                                    contentDescription = stringResource(R.string.computer_release_control),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            onClick = { hasControl = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("desktop_take_control_button")
                        ) {
                            Text(
                                text = stringResource(R.string.computer_take_control),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(stringResource(R.string.computer_help_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This isolated computer gives ${thread.title} its own terminal, Python & Bash script console, persistent files (Bot & Shared), a safe HTTP/HTTPS browser, Hex Editor, Decompiler, and memories.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "• Tap taskbar icons to open Terminal, Scripts, Browser, Files, Hex Editor, Decompiler, or Memory.\n• Drag windows by the title bar or maximize them.\n• Use 'Take control' to type commands directly or move the desktop cursor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun LiveDesktopFrame(
    botSlug: String,
    activeApp: DesktopApp?,
    isMaximized: Boolean,
    windowOffset: Offset,
    hasControl: Boolean,
    pointerFraction: Offset,
    showStartMenu: Boolean,
    isBotBusy: Boolean,
    computerState: ComputerUiState,
    memories: List<BotMemory>,
    toolLogs: List<ToolExecutionLog>,
    keyboardTrigger: Int,
    onWindowDrag: (Float, Float) -> Unit,
    onSelectApp: (DesktopApp) -> Unit,
    onToggleStartMenu: () -> Unit,
    onDismissStartMenu: () -> Unit,
    onMinimizeWindow: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseWindow: () -> Unit,
    onMovePointer: (Offset) -> Unit,
    onTakeControl: () -> Unit,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onSelectFileScope: (FileScope) -> Unit,
    onRefreshFiles: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSaveFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenHexFile: (String, FileScope) -> Unit,
    onImportBinaryUri: (android.net.Uri) -> Unit,
    onCreateEmptyHexBuffer: (String) -> Unit,
    onSaveHexBytes: (String, ByteArray, FileScope) -> Unit,
    onCloseHexFile: () -> Unit,
    onAskBotAboutHexSlice: (String) -> Unit,
    decompilerSource: String,
    decompilerTrigger: Int,
    onOpenDecompilerWithSource: (String) -> Unit,
    scriptSource: String,
    scriptLanguage: String,
    scriptTrigger: Int,
    onRunScript: (language: String, code: String, scriptPath: String?, saveFirst: Boolean) -> Unit,
    onClearScriptHistory: () -> Unit,
    onLoadScriptFile: (path: String, onLoaded: (String) -> Unit) -> Unit,
    onOpenScriptsWithSource: (language: String, code: String) -> Unit,
    onBrowseUrl: (String) -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearToolLogs: () -> Unit,
    onOpenSpawnedBot: (String) -> Unit
) {
    val density = LocalDensity.current
    val clockTime = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }
    val clockDate = remember {
        SimpleDateFormat("MMM d", Locale.US).format(Date())
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0A0C)),
        contentAlignment = Alignment.Center
    ) {
        val frameModifier = if (maxWidth > maxHeight * 1.1f) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .height((maxHeight * 0.92f).coerceAtMost(540.dp))
        }

        Box(
            modifier = frameModifier
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(hasControl) {
                    if (hasControl) {
                        detectDragGestures { change, _ ->
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.03f, 0.97f)
                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.03f, 0.96f)
                            onMovePointer(Offset(nx, ny))
                        }
                    }
                }
        ) {
            // Sleek monochrome satin-wave wallpaper matching video 00:05-00:11
            SilkWaveWallpaper(modifier = Modifier.fillMaxSize())

            // Active Desktop Window
            if (activeApp != null) {
                val maxW = this@BoxWithConstraints.maxWidth
                val windowMod = if (isMaximized) {
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = 44.dp)
                } else {
                    val isWideApp = activeApp == DesktopApp.BROWSER ||
                        activeApp == DesktopApp.HEX_EDITOR ||
                        activeApp == DesktopApp.DECOMPILER ||
                        activeApp == DesktopApp.SCRIPT_CONSOLE
                    val winWidthFraction = if (isWideApp) 0.97f else 0.92f
                    val winHeightFraction = if (isWideApp) 0.90f else 0.78f
                    Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 36.dp)
                        .fillMaxWidth(winWidthFraction)
                        .height(
                            with(density) {
                                (if (maxW > 600.dp) 460.dp else 400.dp) * winHeightFraction
                            }
                        )
                        .offset { IntOffset(windowOffset.x.roundToInt(), windowOffset.y.roundToInt()) }
                }

                val isLight = activeApp == DesktopApp.TERMINAL || activeApp == DesktopApp.BROWSER
                val title = when (activeApp) {
                    DesktopApp.TERMINAL -> "Terminal — $botSlug@sandbox"
                    DesktopApp.SCRIPT_CONSOLE -> "Script Console — Python & Bash"
                    DesktopApp.BROWSER -> computerState.browserResult?.title ?: "New Tab — BinnyLab Browser"
                    DesktopApp.FILES -> "Library — ${computerState.fileScope.label}"
                    DesktopApp.HEX_EDITOR -> "Hex Editor — ${computerState.hexFile?.filePath ?: "Bytecode"}"
                    DesktopApp.DECOMPILER -> "Pseudo-Code Decompiler"
                    DesktopApp.MEMORY -> "Memory & History"
                }

                DesktopWindowChrome(
                    title = title,
                    isMaximized = isMaximized,
                    isLightChrome = isLight,
                    onMinimize = onMinimizeWindow,
                    onToggleMaximize = onToggleMaximize,
                    onClose = onCloseWindow,
                    onDragDelta = onWindowDrag,
                    modifier = windowMod
                ) {
                    when (activeApp) {
                        DesktopApp.TERMINAL -> DesktopTerminalContent(
                            botSlug = botSlug,
                            computerState = computerState,
                            hasControl = hasControl,
                            showInputTrigger = keyboardTrigger,
                            onRunCommand = onRunCommand,
                            onClearTerminal = onClearTerminal,
                            onTakeControl = onTakeControl
                        )

                        DesktopApp.SCRIPT_CONSOLE -> ScriptConsolePanel(
                            computerState = computerState,
                            initialSource = scriptSource,
                            initialLanguage = scriptLanguage,
                            sourceTriggerKey = scriptTrigger,
                            onRunScript = onRunScript,
                            onSaveScript = onSaveFile,
                            onLoadWorkspaceScript = onLoadScriptFile,
                            onClearOutput = onClearScriptHistory,
                            onAskBot = onAskBotAboutHexSlice
                        )

                        DesktopApp.BROWSER -> DesktopBrowserContent(
                            computerState = computerState,
                            onBrowseUrl = onBrowseUrl
                        )

                        DesktopApp.FILES -> DesktopFilesContent(
                            computerState = computerState,
                            onSelectScope = onSelectFileScope,
                            onRefresh = onRefreshFiles,
                            onOpenFile = onOpenFile,
                            onCloseFile = onCloseFile,
                            onSaveFile = onSaveFile,
                            onDeleteFile = onDeleteFile,
                            onOpenInHex = { path, scope ->
                                onOpenHexFile(path, scope)
                                onSelectApp(DesktopApp.HEX_EDITOR)
                            },
                            onOpenInDecompiler = onOpenDecompilerWithSource,
                            onRunInScriptConsole = onOpenScriptsWithSource
                        )

                        DesktopApp.HEX_EDITOR -> HexEditorPanel(
                            hexFile = computerState.hexFile,
                            workspaceFiles = computerState.workspaceFiles,
                            onOpenWorkspaceFile = onOpenHexFile,
                            onImportBinaryUri = onImportBinaryUri,
                            onCreateEmptyBuffer = onCreateEmptyHexBuffer,
                            onSaveBytes = onSaveHexBytes,
                            onCloseFile = onCloseHexFile,
                            onAskBotAboutSlice = onAskBotAboutHexSlice,
                            onSendToDecompiler = onOpenDecompilerWithSource
                        )

                        DesktopApp.DECOMPILER -> DecompilerPanel(
                            initialSource = decompilerSource,
                            sourceTriggerKey = decompilerTrigger,
                            onSavePseudoCode = onSaveFile,
                            onAskBot = onAskBotAboutHexSlice
                        )

                        DesktopApp.MEMORY -> DesktopMemoryContent(
                            memories = memories,
                            toolLogs = toolLogs,
                            onAddMemory = onAddMemory,
                            onDeleteMemory = onDeleteMemory,
                            onClearToolLogs = onClearToolLogs,
                            onOpenSpawnedBot = onOpenSpawnedBot
                        )
                    }
                }
            }

            // Bottom Taskbar (matches video 00:05-00:14)
            Surface(
                color = Color(0xCC111216),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Scrollable Dock Icons so narrow phones never overlap the clock
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                        Box {
                            TaskbarIconButton(
                                isSelected = showStartMenu,
                                contentDescription = "Apps",
                                onClick = onToggleStartMenu
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Apps,
                                    contentDescription = null,
                                    tint = Color(0xFF4FC3F7),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showStartMenu,
                                onDismissRequest = onDismissStartMenu,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DesktopApp.entries.forEach { app ->
                                    DropdownMenuItem(
                                        text = { Text(app.label) },
                                        leadingIcon = {
                                            val icon = when (app) {
                                                DesktopApp.TERMINAL -> Icons.Outlined.Terminal
                                                DesktopApp.SCRIPT_CONSOLE -> Icons.Outlined.PlayCircleOutline
                                                DesktopApp.BROWSER -> Icons.Outlined.Apps
                                                DesktopApp.FILES -> Icons.Outlined.Folder
                                                DesktopApp.HEX_EDITOR -> Icons.Outlined.DataObject
                                                DesktopApp.DECOMPILER -> Icons.Outlined.Code
                                                DesktopApp.MEMORY -> Icons.Outlined.Memory
                                            }
                                            Icon(icon, contentDescription = null)
                                        },
                                        onClick = { onSelectApp(app) }
                                    )
                                }
                            }
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.FILES,
                            contentDescription = "Files",
                            onClick = { onSelectApp(DesktopApp.FILES) },
                            modifier = Modifier.testTag("taskbar_files")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = Color(0xFFFFCA28),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.BROWSER,
                            contentDescription = "Browser",
                            onClick = { onSelectApp(DesktopApp.BROWSER) },
                            modifier = Modifier.testTag("taskbar_browser")
                        ) {
                            BrowserDockGlyph(modifier = Modifier.size(18.dp))
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.TERMINAL,
                            contentDescription = "Terminal",
                            onClick = { onSelectApp(DesktopApp.TERMINAL) },
                            modifier = Modifier.testTag("taskbar_terminal")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF1E222A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Terminal,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.SCRIPT_CONSOLE,
                            contentDescription = "Script Console",
                            onClick = { onSelectApp(DesktopApp.SCRIPT_CONSOLE) },
                            modifier = Modifier.testTag("taskbar_script_console")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayCircleOutline,
                                contentDescription = null,
                                tint = Color(0xFFFFB74D),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.HEX_EDITOR,
                            contentDescription = "Hex Editor",
                            onClick = { onSelectApp(DesktopApp.HEX_EDITOR) },
                            modifier = Modifier.testTag("taskbar_hex_editor")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DataObject,
                                contentDescription = null,
                                tint = Color(0xFF80DEEA),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.DECOMPILER,
                            contentDescription = "Decompiler",
                            onClick = { onSelectApp(DesktopApp.DECOMPILER) },
                            modifier = Modifier.testTag("taskbar_decompiler")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Code,
                                contentDescription = null,
                                tint = Color(0xFF69F0AE),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        TaskbarIconButton(
                            isSelected = activeApp == DesktopApp.MEMORY,
                            contentDescription = "Memory",
                            onClick = { onSelectApp(DesktopApp.MEMORY) },
                            modifier = Modifier.testTag("taskbar_memory")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = Color(0xFFB388FF),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        }
                    }

                    // Right-side Taskbar Clock & Live Status Dot
                    Row(
                        modifier = Modifier.padding(end = 10.dp, start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isBotBusy) LocalWorkspaceColors.current.success
                                    else Color(0xFF8B949E)
                                )
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = clockTime,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color.White
                            )
                            Text(
                                text = clockDate,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                color = Color(0xFF9898A2)
                            )
                        }
                    }
                }
            }

            // Virtual Desktop Pointer Arrow (mirrors video 00:07-00:14)
            DesktopPointerOverlay(
                fraction = pointerFraction,
                isInteractive = hasControl,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun TaskbarIconButton(
    isSelected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(36.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
    ) {
        content()
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(if (isSelected) 12.dp else 4.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (isSelected) Color(0xFF4FC3F7) else Color.Transparent)
        )
    }
}

@Composable
private fun BrowserDockGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(color = Color(0xFFEA4335), radius = r, center = c)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = -30f,
            sweepAngle = 120f,
            useCenter = true
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 90f,
            sweepAngle = 135f,
            useCenter = true
        )
        drawCircle(color = Color.White, radius = r * 0.44f, center = c)
        drawCircle(color = Color(0xFF1A73E8), radius = r * 0.34f, center = c)
    }
}

@Composable
private fun SilkWaveWallpaper(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF060607),
                    Color(0xFF1B1C20),
                    Color(0xFF0B0B0D)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        // Diagonal glowing silk ribbon 1
        val ribbon1 = Path().apply {
            moveTo(w * 0.08f, -h * 0.1f)
            cubicTo(w * 0.25f, h * 0.35f, w * 0.52f, h * 0.55f, w * 0.65f, h * 1.1f)
        }
        drawPath(
            path = ribbon1,
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color(0x55DCDCE2), Color(0x22FFFFFF), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(w * 0.7f, h)
            ),
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Round)
        )
        // Diagonal highlight fold 2
        val ribbon2 = Path().apply {
            moveTo(w * 0.22f, -h * 0.1f)
            cubicTo(w * 0.38f, h * 0.28f, w * 0.70f, h * 0.45f, w * 1.1f, h * 0.72f)
        }
        drawPath(
            path = ribbon2,
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color(0x40A0A4B0), Color(0x18FFFFFF), Color.Transparent),
                start = Offset(w * 0.2f, 0f),
                end = Offset(w, h * 0.7f)
            ),
            style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
        )
        // Soft lower ambient sweep
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x28E2E4EC), Color.Transparent),
                center = Offset(w * 0.52f, h * 0.90f),
                radius = w * 0.55f
            ),
            center = Offset(w * 0.52f, h * 0.90f),
            radius = w * 0.55f
        )
    }
}

@Composable
private fun DesktopPointerOverlay(
    fraction: Offset,
    isInteractive: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val x = size.width * fraction.x
        val y = size.height * fraction.y
        if (isInteractive) {
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = 16.dp.toPx(),
                center = Offset(x, y)
            )
        }
        val arrow = Path().apply {
            moveTo(x, y)
            lineTo(x, y + 14.dp.toPx())
            lineTo(x + 4.dp.toPx(), y + 10.dp.toPx())
            lineTo(x + 10.dp.toPx(), y + 10.dp.toPx())
            close()
        }
        drawPath(path = arrow, color = Color.White)
        drawPath(path = arrow, color = Color.Black, style = Stroke(width = 1.dp.toPx()))
    }
}
