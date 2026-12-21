package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.apk.ApkInspectorService
import com.example.domain.model.BotMemory
import com.example.domain.model.FileScope
import com.example.domain.model.ToolExecutionLog
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.ComputerUiState

enum class DesktopApp(val label: String) {
    TERMINAL("Terminal"),
    BROWSER("Browser"),
    FILES("Dateien"),
    HEX_EDITOR("Hex-Editor"),
    DECOMPILER("Decompiler"),
    MEMORY("Speicher")
}

@Composable
internal fun DesktopWindowChrome(
    title: String,
    isMaximized: Boolean,
    isLightChrome: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val chromeBg = if (isLightChrome) Color(0xFFEAECEF) else MaterialTheme.colorScheme.surfaceContainerHigh
    val chromeFg = if (isLightChrome) Color(0xFF1F2328) else MaterialTheme.colorScheme.onSurface
    val bodyBg = if (isLightChrome) Color.White else MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = if (isMaximized) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp),
        color = bodyBg,
        border = if (isMaximized) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Draggable Window Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeBg)
                    .pointerInput(isMaximized) {
                        if (!isMaximized) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y)
                            }
                        }
                    }
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = chromeFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                WindowControlButton(
                    icon = Icons.Outlined.Minimize,
                    contentDescription = "Minimieren",
                    tint = chromeFg,
                    onClick = onMinimize
                )
                WindowControlButton(
                    icon = Icons.Outlined.CropSquare,
                    contentDescription = "Maximieren",
                    tint = chromeFg,
                    onClick = onToggleMaximize
                )
                WindowControlButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Fenster schließen",
                    tint = chromeFg,
                    onClick = onClose
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                content()
            }
        }
    }
}

@Composable
private fun WindowControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(30.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
internal fun DesktopTerminalContent(
    botSlug: String,
    computerState: ComputerUiState,
    hasControl: Boolean,
    showInputTrigger: Int,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onTakeControl: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    var commandInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val quickCmds = listOf("help", "ls -la", "tree", "env", "ls /shared")

    LaunchedEffect(computerState.terminalHistory.size) {
        if (computerState.terminalHistory.isNotEmpty()) {
            listState.animateScrollToItem(computerState.terminalHistory.lastIndex)
        }
    }

    LaunchedEffect(showInputTrigger) {
        if (showInputTrigger > 0 && !hasControl) {
            onTakeControl()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050608))
    ) {
        // Subtle Linux-style terminal output area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "term_banner") {
                Text(
                    text = "$botSlug@sandbox:~/workspace$ _",
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = workspaceColors.success
                )
            }
            if (computerState.terminalHistory.isEmpty()) {
                item(key = "term_hint") {
                    Text(
                        text = "Bereit. Tippe 'help' oder nutze einen Schnellbefehl.",
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = Color(0xFF8B949E)
                    )
                }
            } else {
                items(computerState.terminalHistory) { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "$botSlug@sandbox:~$ ${entry.command}",
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = workspaceColors.success
                        )
                        if (entry.output.isNotBlank()) {
                            Text(
                                text = entry.output,
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = if (entry.isSuccess) Color(0xFFE6EDF3) else Color(0xFFFF7B72)
                            )
                        }
                    }
                }
            }
        }

        // Quick chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D1117))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickCmds.forEach { preset ->
                Surface(
                    onClick = { onRunCommand(preset) },
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF161B22),
                    border = BorderStroke(1.dp, Color(0xFF30363D))
                ) {
                    Text(
                        text = preset,
                        style = MonoCodeStyle.copy(fontSize = 10.sp),
                        color = Color(0xFFC9D1D9),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
            if (computerState.terminalHistory.isNotEmpty()) {
                Text(
                    text = "clear",
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = Color(0xFF8B949E),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClearTerminal)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }

        // Input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D1117))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "$",
                style = MonoCodeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = workspaceColors.success
            )
            Box(modifier = Modifier.weight(1f)) {
                if (commandInput.isEmpty()) {
                    Text(
                        text = "Befehl eingeben…",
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
                            if (commandInput.isNotBlank()) {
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
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = workspaceColors.success
                )
            } else {
                TextButton(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            onRunCommand(commandInput)
                            commandInput = ""
                        }
                    },
                    enabled = commandInput.isNotBlank(),
                    modifier = Modifier.testTag("desktop_terminal_run")
                ) {
                    Text(
                        text = "Run",
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = if (commandInput.isNotBlank()) workspaceColors.success else Color(0xFF6E7681)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DesktopBrowserContent(
    computerState: ComputerUiState,
    onBrowseUrl: (String) -> Unit
) {
    var urlInput by remember { mutableStateOf(computerState.browserResult?.finalUrl.orEmpty()) }
    val history = remember { mutableStateListOf<String>() }

    LaunchedEffect(computerState.browserResult?.finalUrl) {
        val loaded = computerState.browserResult?.finalUrl
        if (!loaded.isNullOrBlank()) {
            urlInput = loaded
            if (history.lastOrNull() != loaded) {
                history.add(loaded)
            }
        }
    }

    val lightText = Color(0xFF1F2328)
    val mutedText = Color(0xFF57606A)
    val barBg = Color(0xFFF6F8FA)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // Chrome-style address bar row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barBg)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = {
                    if (history.size > 1) {
                        history.removeAt(history.lastIndex)
                        val prev = history.last()
                        urlInput = prev
                        onBrowseUrl(prev)
                    }
                },
                enabled = history.size > 1
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Zurück",
                    tint = if (history.size > 1) lightText else mutedText.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = {
                    val target = urlInput.ifBlank { computerState.browserResult?.finalUrl.orEmpty() }
                    if (target.isNotBlank()) onBrowseUrl(target)
                }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Neu laden",
                    tint = lightText,
                    modifier = Modifier.size(16.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFD0D7DE)),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = mutedText,
                        modifier = Modifier.size(14.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (urlInput.isEmpty()) {
                            Text(
                                text = "URL eingeben (z. B. https://example.com)",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = lightText),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (urlInput.isNotBlank()) onBrowseUrl(urlInput)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("desktop_browser_url")
                        )
                    }
                }
            }
            IconButton(
                onClick = { if (urlInput.isNotBlank()) onBrowseUrl(urlInput) },
                enabled = urlInput.isNotBlank() && !computerState.isBrowsing,
                modifier = Modifier.testTag("desktop_browser_go")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "Öffnen",
                    tint = Color(0xFF0969DA),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Viewport
        when {
            computerState.isBrowsing -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = Color(0xFF1A73E8), modifier = Modifier.size(28.dp))
                        Text("Seite wird geladen…", style = MaterialTheme.typography.bodySmall, color = mutedText)
                    }
                }
            }

            computerState.browserError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Seite konnte nicht geladen werden",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCF222E)
                    )
                    Text(
                        text = computerState.browserError,
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedText
                    )
                }
            }

            computerState.browserResult != null -> {
                val page = computerState.browserResult
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = lightText
                    )
                    Text(
                        text = "${page.finalUrl} · HTTP ${page.statusCode} · ${page.elapsedMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF0969DA)
                    )
                    Text(
                        text = page.textContent.ifBlank { "(kein lesbarer Text gefunden)" },
                        style = MaterialTheme.typography.bodySmall,
                        color = lightText
                    )
                    if (page.links.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Links",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = mutedText
                        )
                        page.links.forEach { (label, href) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        urlInput = href
                                        onBrowseUrl(href)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = null,
                                    tint = Color(0xFF0969DA),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF0969DA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // Clean Chrome-like Start Page matching video 00:13-00:14
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = Color(0xFF1A73E8),
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "BinnyLab Browser",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = lightText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Öffentliche HTTP/HTTPS-Seiten sicher lesen",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedText
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        val quickSites = listOf(
                            "example.com" to "https://example.com",
                            "Android Docs" to "https://developer.android.com",
                            "RFC Index" to "https://www.rfc-editor.org"
                        )
                        quickSites.forEach { (label, url) ->
                            Surface(
                                onClick = {
                                    urlInput = url
                                    onBrowseUrl(url)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = barBg,
                                border = BorderStroke(1.dp, Color(0xFFD0D7DE))
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = lightText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopFilesContent(
    computerState: ComputerUiState,
    onSelectScope: (FileScope) -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSaveFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenInHex: (String, FileScope) -> Unit,
    onOpenInDecompiler: (String) -> Unit
) {
    var creatingNew by remember { mutableStateOf(false) }
    var draftPath by remember { mutableStateOf("") }
    var draftContent by remember { mutableStateOf("") }

    if (computerState.openFilePath != null || creatingNew) {
        LaunchedEffect(computerState.openFilePath, creatingNew) {
            if (!creatingNew && computerState.openFilePath != null) {
                draftPath = computerState.openFilePath
                draftContent = computerState.openFileContent
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    creatingNew = false
                    onCloseFile()
                }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück")
                }
                Text(
                    text = if (creatingNew) "Neue Datei" else computerState.openFilePath.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!creatingNew && computerState.openFilePath != null) {
                    IconButton(onClick = {
                        onOpenInDecompiler(draftContent)
                    }) {
                        Icon(
                            Icons.Outlined.Code,
                            contentDescription = "Im Decompiler öffnen",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    IconButton(onClick = {
                        onOpenInHex(computerState.openFilePath, computerState.fileScope)
                    }) {
                        Icon(
                            Icons.Outlined.DataObject,
                            contentDescription = "Im Hex-Editor öffnen",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(onClick = {
                        onDeleteFile(computerState.openFilePath)
                        creatingNew = false
                    }) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Löschen",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(onClick = {
                    onSaveFile(draftPath, draftContent)
                    creatingNew = false
                }) {
                    Icon(
                        Icons.Outlined.Save,
                        contentDescription = "Speichern",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (creatingNew) {
                OutlinedTextField(
                    value = draftPath,
                    onValueChange = { draftPath = it },
                    label = { Text("Pfad (z. B. notes/recon.md)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = draftContent,
                onValueChange = { draftContent = it },
                textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FileScope.entries.forEach { scope ->
                FilterChip(
                    selected = computerState.fileScope == scope,
                    onClick = { onSelectScope(scope) },
                    label = { Text(scope.label) }
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Aktualisieren")
            }
            IconButton(onClick = {
                draftPath = ""
                draftContent = ""
                creatingNew = true
            }) {
                Icon(Icons.Outlined.Add, contentDescription = "Neue Datei", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (computerState.workspaceFiles.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Noch keine Dateien im ${computerState.fileScope.label}-Ordner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(computerState.workspaceFiles, key = { "${it.scope}:${it.relativePath}" }) { entry ->
                    Surface(
                        onClick = { if (!entry.isDirectory) onOpenFile(entry.relativePath) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.relativePath,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (entry.isDirectory) "Ordner" else ApkInspectorService.formatByteSize(entry.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!entry.isDirectory) {
                                IconButton(onClick = { onOpenInHex(entry.relativePath, entry.scope) }) {
                                    Icon(
                                        Icons.Outlined.DataObject,
                                        contentDescription = "Im Hex-Editor öffnen",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteFile(entry.relativePath) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Löschen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopMemoryContent(
    memories: List<BotMemory>,
    toolLogs: List<ToolExecutionLog>,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearToolLogs: () -> Unit,
    onOpenSpawnedBot: (String) -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    var memKey by remember { mutableStateOf("") }
    var memValue by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "desktop_mem_title") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("Erinnerungen (${memories.size})", style = MaterialTheme.typography.titleSmall)
            }
        }
        item(key = "desktop_mem_form") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = memKey,
                    onValueChange = { memKey = it },
                    placeholder = { Text("Schlüssel") },
                    singleLine = true,
                    modifier = Modifier.width(110.dp)
                )
                OutlinedTextField(
                    value = memValue,
                    onValueChange = { memValue = it },
                    placeholder = { Text("Fakt") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onAddMemory(memKey, memValue, "fact")
                        memKey = ""
                        memValue = ""
                    },
                    enabled = memKey.isNotBlank() && memValue.isNotBlank()
                ) {
                    Text("+")
                }
            }
        }
        items(memories, key = { "dm_${it.id}" }) { mem ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mem.key, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(mem.value, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Löschen", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item(key = "desktop_logs_header") {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Verlauf (${toolLogs.size})", style = MaterialTheme.typography.titleSmall)
                if (toolLogs.isNotEmpty()) {
                    TextButton(onClick = onClearToolLogs) { Text("Leeren") }
                }
            }
        }
        items(toolLogs, key = { "dl_${it.id}" }) { log ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (log.isSuccess) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = log.toolName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (log.isSuccess) workspaceColors.success else MaterialTheme.colorScheme.error
                        )
                        Text("${log.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    if (!log.spawnedThreadId.isNullOrBlank()) {
                        TextButton(onClick = { onOpenSpawnedBot(log.spawnedThreadId) }) {
                            Text("Bot öffnen")
                        }
                    }
                }
            }
        }
    }
}
