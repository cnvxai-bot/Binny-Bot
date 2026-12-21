package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.apk.ApkInspectorService
import com.example.domain.model.BotMemory
import com.example.domain.model.BotThread
import com.example.domain.model.FileScope
import com.example.domain.model.ToolExecutionLog
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.ComputerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotComputerSheet(
    thread: BotThread,
    computerState: ComputerUiState,
    memories: List<BotMemory>,
    toolLogs: List<ToolExecutionLog>,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onSelectFileScope: (FileScope) -> Unit,
    onRefreshFiles: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSaveFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onBrowseUrl: (String) -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearToolLogs: () -> Unit,
    onSelectSpawnedBot: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Terminal", "Files", "Browser", "Memory")

    LaunchedEffect(thread.id) {
        onRefreshFiles()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 680.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${thread.title} · Live Computer",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Sandboxed shell, files, browser, memory & history",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("computer_tab_${label.lowercase()}")
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> TerminalTab(
                        computerState = computerState,
                        onRunCommand = onRunCommand,
                        onClearTerminal = onClearTerminal
                    )
                    1 -> FilesTab(
                        computerState = computerState,
                        onSelectScope = onSelectFileScope,
                        onRefresh = onRefreshFiles,
                        onOpenFile = onOpenFile,
                        onCloseFile = onCloseFile,
                        onSaveFile = onSaveFile,
                        onDeleteFile = onDeleteFile
                    )
                    2 -> BrowserTab(
                        computerState = computerState,
                        onBrowseUrl = onBrowseUrl
                    )
                    else -> MemoryAndHistoryTab(
                        memories = memories,
                        toolLogs = toolLogs,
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
}

@Composable
private fun TerminalTab(
    computerState: ComputerUiState,
    onRunCommand: (String) -> Unit,
    onClearTerminal: () -> Unit
) {
    var commandInput by remember { mutableStateOf("") }
    val quickCmds = listOf("help", "ls -la", "tree", "env", "ls /shared")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickCmds.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onRunCommand(preset) },
                    label = { Text(preset, style = MonoCodeStyle) }
                )
            }
            if (computerState.terminalHistory.isNotEmpty()) {
                TextButton(onClick = onClearTerminal) {
                    Text("Clear")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (computerState.terminalHistory.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Run sandboxed commands inside this bot's workspace.\nTry 'help', 'echo hello > notes.txt', or 'sha256 notes.txt'.",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(computerState.terminalHistory) { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "$ ${entry.command}  (${entry.durationMs}ms)",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (entry.output.isNotBlank()) {
                                Text(
                                    text = entry.output,
                                    style = MonoCodeStyle,
                                    color = if (entry.isSuccess) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Enter command…") },
                singleLine = true,
                textStyle = MonoCodeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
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
                    .weight(1f)
                    .testTag("computer_terminal_input")
            )
            IconButton(
                onClick = {
                    if (commandInput.isNotBlank()) {
                        onRunCommand(commandInput)
                        commandInput = ""
                    }
                },
                enabled = commandInput.isNotBlank() && !computerState.isRunningCommand,
                modifier = Modifier.testTag("computer_terminal_send")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Run command",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun FilesTab(
    computerState: ComputerUiState,
    onSelectScope: (FileScope) -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: (String) -> Unit,
    onCloseFile: () -> Unit,
    onSaveFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = {
                    creatingNew = false
                    onCloseFile()
                }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to files")
                }
                Text(
                    text = if (creatingNew) "New File" else computerState.openFilePath.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!creatingNew && computerState.openFilePath != null) {
                    IconButton(onClick = {
                        onDeleteFile(computerState.openFilePath)
                        creatingNew = false
                    }) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete file",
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
                        contentDescription = "Save file",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (creatingNew) {
                OutlinedTextField(
                    value = draftPath,
                    onValueChange = { draftPath = it },
                    label = { Text("Relative path (e.g. notes/findings.md)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = draftContent,
                onValueChange = { draftContent = it },
                label = { Text("File contents") },
                textStyle = MonoCodeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh files")
            }
            IconButton(onClick = {
                draftPath = ""
                draftContent = ""
                creatingNew = true
            }) {
                Icon(Icons.Outlined.Add, contentDescription = "New file", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (computerState.workspaceFiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No files in ${computerState.fileScope.label} workspace yet.",
                    style = MaterialTheme.typography.bodyMedium,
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.relativePath,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (entry.isDirectory) "Directory" else ApkInspectorService.formatByteSize(entry.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteFile(entry.relativePath) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete ${entry.relativePath}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun BrowserTab(
    computerState: ComputerUiState,
    onBrowseUrl: (String) -> Unit
) {
    var urlInput by remember { mutableStateOf(computerState.browserResult?.requestedUrl.orEmpty()) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text("https://example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onBrowseUrl(urlInput) }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("computer_browser_input")
            )
            Button(
                onClick = { onBrowseUrl(urlInput) },
                enabled = urlInput.isNotBlank() && !computerState.isBrowsing,
                modifier = Modifier.testTag("computer_browser_go")
            ) {
                Text("Fetch")
            }
        }

        when {
            computerState.isBrowsing -> {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            computerState.browserError != null -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = computerState.browserError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            computerState.browserResult != null -> {
                val page = computerState.browserResult
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(text = page.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${page.finalUrl} · HTTP ${page.statusCode} · ${page.elapsedMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Text(
                        text = page.textContent.ifBlank { "(no readable text extracted)" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (page.links.isNotEmpty()) {
                        Text(
                            text = "Links",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        page.links.forEach { (label, href) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        urlInput = href
                                        onBrowseUrl(href)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Enter a public http/https URL to safely fetch readable text and links.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryAndHistoryTab(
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
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item(key = "memory_header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Persistent Memory (${memories.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        item(key = "memory_add_form") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = memKey,
                    onValueChange = { memKey = it },
                    label = { Text("Key (e.g. target_package)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = memValue,
                        onValueChange = { memValue = it },
                        label = { Text("Fact to remember") },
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
                        Text("Save")
                    }
                }
            }
        }

        if (memories.isEmpty()) {
            item(key = "memory_empty") {
                Text(
                    text = "No saved memories yet. The bot also saves key facts here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(memories, key = { "mem_${it.id}" }) { mem ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${mem.key}  [${mem.category}]",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = mem.value,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete memory ${mem.key}")
                        }
                    }
                }
            }
        }

        item(key = "history_header") {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tool & Helper History (${toolLogs.size})", style = MaterialTheme.typography.titleMedium)
                if (toolLogs.isNotEmpty()) {
                    TextButton(onClick = onClearToolLogs) { Text("Clear") }
                }
            }
        }

        if (toolLogs.isEmpty()) {
            item(key = "history_empty") {
                Text(
                    text = "No tool executions recorded yet for this bot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(toolLogs, key = { "log_${it.id}" }) { log ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (log.isSuccess) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = buildString {
                                    append(log.toolName)
                                    if (!log.helperBotName.isNullOrBlank()) append(" (${log.helperBotName})")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (log.isSuccess) workspaceColors.success else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "${log.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(text = log.summary, style = MaterialTheme.typography.bodySmall)
                        if (log.outputPreview.isNotBlank()) {
                            Text(
                                text = log.outputPreview.take(180),
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!log.spawnedThreadId.isNullOrBlank()) {
                            TextButton(onClick = { onOpenSpawnedBot(log.spawnedThreadId) }) {
                                Text("Open Spawned Bot")
                            }
                        }
                    }
                }
            }
        }
    }
}
