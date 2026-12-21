package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.apk.ApkInspectorService
import com.example.domain.hex.HexByteCodec
import com.example.domain.model.FileScope
import com.example.domain.model.WorkspaceFileEntry
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.HexEditorFileState
import kotlinx.coroutines.launch

@Composable
fun HexEditorPanel(
    hexFile: HexEditorFileState?,
    workspaceFiles: List<WorkspaceFileEntry>,
    onOpenWorkspaceFile: (String, FileScope) -> Unit,
    onImportBinaryUri: (Uri) -> Unit,
    onCreateEmptyBuffer: (String) -> Unit,
    onSaveBytes: (String, ByteArray, FileScope) -> Unit,
    onCloseFile: () -> Unit,
    onAskBotAboutSlice: ((String) -> Unit)? = null,
    onSendToDecompiler: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportBinaryUri(uri)
        }
    }

    if (hexFile == null) {
        HexEditorEmptyState(
            workspaceFiles = workspaceFiles.filter { !it.isDirectory },
            onOpenWorkspaceFile = onOpenWorkspaceFile,
            onPickBinary = {
                filePickerLauncher.launch(arrayOf("*/*"))
            },
            onCreateEmptyBuffer = onCreateEmptyBuffer,
            modifier = modifier
        )
        return
    }

    val workspaceColors = LocalWorkspaceColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Editable working copy + undo/redo byte snapshots keyed to loadId
    var originalBytes by remember(hexFile.loadId) { mutableStateOf(hexFile.bytes.copyOf()) }
    var workingBytes by remember(hexFile.loadId) { mutableStateOf(hexFile.bytes.copyOf()) }
    val undoStack = remember(hexFile.loadId) { mutableStateListOf<ByteArray>() }
    val redoStack = remember(hexFile.loadId) { mutableStateListOf<ByteArray>() }

    var selectedOffset by remember(hexFile.loadId) {
        mutableStateOf(if (hexFile.bytes.isNotEmpty()) 0 else null)
    }
    var bytesPerRow by remember { mutableIntStateOf(8) }
    var byteInput by remember(hexFile.loadId) { mutableStateOf("") }
    var statusMessage by remember(hexFile.loadId) { mutableStateOf<String?>(null) }
    var isStatusError by remember(hexFile.loadId) { mutableStateOf(false) }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchAsAscii by remember { mutableStateOf(false) }
    var lastMatchOffset by remember(hexFile.loadId) { mutableIntStateOf(-1) }

    val magicFormat = remember(workingBytes) { HexByteCodec.detectMagicFormat(workingBytes) }
    val modifiedOffsets = remember(workingBytes, originalBytes) {
        val diff = mutableSetOf<Int>()
        val maxLen = maxOf(workingBytes.size, originalBytes.size)
        for (i in 0 until maxLen) {
            val a = workingBytes.getOrNull(i)
            val b = originalBytes.getOrNull(i)
            if (a != b) diff.add(i)
        }
        diff
    }
    val hasUnsavedChanges = modifiedOffsets.isNotEmpty() || workingBytes.size != originalBytes.size

    LaunchedEffect(selectedOffset, workingBytes) {
        val off = selectedOffset
        byteInput = if (off != null && off in workingBytes.indices) {
            HexByteCodec.formatByte(workingBytes[off])
        } else {
            ""
        }
    }

    fun pushMutation(next: ByteArray, nextSelected: Int?) {
        undoStack.add(workingBytes.copyOf())
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
        workingBytes = next
        selectedOffset = nextSelected?.coerceIn(0, (next.size - 1).coerceAtLeast(0))?.takeIf { next.isNotEmpty() }
        statusMessage = null
        isStatusError = false
    }

    fun performSearch() {
        val query = searchQuery.trim()
        if (query.isEmpty()) return
        val pattern = runCatching {
            if (searchAsAscii) query.toByteArray(Charsets.UTF_8) else HexByteCodec.parseHexInput(query)
        }.getOrElse { err ->
            statusMessage = err.message ?: "Invalid search input"
            isStatusError = true
            return
        }
        val startFrom = if (lastMatchOffset >= 0) lastMatchOffset + 1 else 0
        val found = HexByteCodec.findPattern(workingBytes, pattern, startFrom)
        if (found >= 0) {
            lastMatchOffset = found
            selectedOffset = found
            statusMessage = "Match at 0x${HexByteCodec.formatOffset(found)}"
            isStatusError = false
            val targetRow = found / bytesPerRow
            scope.launch {
                listState.animateScrollToItem(targetRow)
            }
        } else {
            statusMessage = "No matching bytes found"
            isStatusError = true
        }
    }

    val rowIndices = remember(workingBytes.size, bytesPerRow) {
        val rowCount = if (workingBytes.isEmpty()) 0 else (workingBytes.size + bytesPerRow - 1) / bytesPerRow
        (0 until rowCount).toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("hex_editor_panel")
    ) {
        // Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = magicFormat ?: "BIN",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            Text(
                text = if (hasUnsavedChanges) "${hexFile.filePath} *" else hexFile.filePath,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (hasUnsavedChanges) workspaceColors.warning else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${workingBytes.size}B",
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilterChip(
                selected = bytesPerRow == 16,
                onClick = { bytesPerRow = if (bytesPerRow == 8) 16 else 8 },
                label = { Text("${bytesPerRow}B", style = MonoCodeStyle.copy(fontSize = 10.sp)) },
                modifier = Modifier.testTag("hex_width_toggle")
            )

            IconButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(workingBytes.copyOf())
                        workingBytes = undoStack.removeAt(undoStack.lastIndex)
                        statusMessage = "Undid edit"
                        isStatusError = false
                    }
                },
                enabled = undoStack.isNotEmpty(),
                modifier = Modifier.testTag("hex_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "Undo byte edit",
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(workingBytes.copyOf())
                        workingBytes = redoStack.removeAt(redoStack.lastIndex)
                        statusMessage = "Redid edit"
                        isStatusError = false
                    }
                },
                enabled = redoStack.isNotEmpty(),
                modifier = Modifier.testTag("hex_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                    contentDescription = "Redo byte edit",
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = { showSearch = !showSearch },
                modifier = Modifier.testTag("hex_search_toggle")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Search bytes",
                    tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (onSendToDecompiler != null && workingBytes.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val start = ((selectedOffset ?: 0) / 2) * 2
                        val end = (start + 128).coerceAtMost(workingBytes.size)
                        val hexSlice = (start until end)
                            .joinToString(" ") { HexByteCodec.formatByte(workingBytes[it]) }
                        onSendToDecompiler(hexSlice)
                    },
                    modifier = Modifier.testTag("hex_send_decompiler_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = "Send bytes to pseudo-code decompiler",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (onAskBotAboutSlice != null && workingBytes.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val start = ((selectedOffset ?: 0) / 8) * 8
                        val dump = HexByteCodec.formatByteDump(workingBytes, start, 64)
                        val fmt = magicFormat ?: "RAW"
                        onAskBotAboutSlice(
                            "Inspect this $fmt byte slice from `${hexFile.filePath}` (offset 0x${HexByteCodec.formatOffset(start)}):\n```\n$dump\n```"
                        )
                    },
                    modifier = Modifier.testTag("hex_ask_bot_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "Ask bot about selected bytes",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            IconButton(
                onClick = {
                    onSaveBytes(hexFile.filePath, workingBytes.copyOf(), hexFile.scope)
                    originalBytes = workingBytes.copyOf()
                    statusMessage = "Saved ${workingBytes.size} bytes"
                    isStatusError = false
                },
                modifier = Modifier.testTag("hex_save_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = "Save patched bytes",
                    tint = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onCloseFile,
                modifier = Modifier.testTag("hex_close_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close hex file",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Collapsible Search Row
        if (showSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = searchAsAscii,
                    onClick = {
                        searchAsAscii = !searchAsAscii
                        lastMatchOffset = -1
                    },
                    label = { Text(if (searchAsAscii) "ASCII" else "HEX", style = MonoCodeStyle.copy(fontSize = 10.sp)) }
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        lastMatchOffset = -1
                    },
                    placeholder = {
                        Text(
                            if (searchAsAscii) "e.g. dex" else "e.g. 64 65 78",
                            style = MonoCodeStyle.copy(fontSize = 11.sp)
                        )
                    },
                    singleLine = true,
                    textStyle = MonoCodeStyle.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hex_search_input")
                )
                TextButton(
                    onClick = { performSearch() },
                    modifier = Modifier.testTag("hex_search_find")
                ) {
                    Text("Find")
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage.orEmpty(),
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = if (isStatusError) MaterialTheme.colorScheme.error else workspaceColors.success,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Column Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OFFSET",
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(66.dp)
            )
            Text(
                text = (0 until bytesPerRow).joinToString(" ") { String.format("%02X", it) },
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "ASCII",
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Scrollable Hex Grid
        if (workingBytes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = {
                        pushMutation(byteArrayOf(0x00), 0)
                    }
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Append First Byte (0x00)")
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(rowIndices, key = { it }) { rowIndex ->
                    val rowStart = rowIndex * bytesPerRow
                    val rowEnd = minOf(rowStart + bytesPerRow, workingBytes.size)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = HexByteCodec.formatOffset(rowStart),
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.width(66.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (i in rowStart until rowStart + bytesPerRow) {
                                if (i < rowEnd) {
                                    val isSelected = selectedOffset == i
                                    val isModified = i in modifiedOffsets
                                    val cellBg = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isModified -> workspaceColors.warning.copy(alpha = 0.22f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                    val cellFg = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isModified -> workspaceColors.warning
                                        (workingBytes[i].toInt() and 0xFF) == 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cellBg)
                                            .clickable { selectedOffset = i }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                            .testTag("hex_byte_$i"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = HexByteCodec.formatByte(workingBytes[i]),
                                            style = MonoCodeStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected || isModified) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            color = cellFg
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(23.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row {
                            for (i in rowStart until rowEnd) {
                                val isSelected = selectedOffset == i
                                val isModified = i in modifiedOffsets
                                Text(
                                    text = HexByteCodec.toPrintableChar(workingBytes[i]).toString(),
                                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isModified -> workspaceColors.warning
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(2.dp))
                                        .clickable { selectedOffset = i }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Data Inspector & Byte Editor Dock
        val inspected = selectedOffset?.let { HexByteCodec.inspectAt(workingBytes, it) }
        if (inspected != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InspectorChip("OFF", "0x${HexByteCodec.formatOffset(inspected.offset)}")
                    InspectorChip("U8", inspected.uint8.toString())
                    InspectorChip("I8", inspected.int8.toString())
                    inspected.uint16Le?.let { InspectorChip("U16L", it.toString()) }
                    inspected.uint16Be?.let { InspectorChip("U16B", it.toString()) }
                    inspected.int32Le?.let { InspectorChip("I32L", it.toString()) }
                    InspectorChip("BIN", inspected.binary)
                    InspectorChip("ASC", inspected.ascii)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = byteInput,
                        onValueChange = { raw ->
                            byteInput = raw.uppercase().filter { it.isDigit() || it in 'A'..'F' }.take(2)
                        },
                        label = { Text("Byte (00–FF)", style = MonoCodeStyle.copy(fontSize = 10.sp)) },
                        singleLine = true,
                        textStyle = MonoCodeStyle.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val off = selectedOffset ?: return@KeyboardActions
                                runCatching { HexByteCodec.parseSingleByte(byteInput) }
                                    .onSuccess { newVal ->
                                        val copy = workingBytes.copyOf()
                                        copy[off] = newVal
                                        pushMutation(copy, off)
                                    }
                                    .onFailure { err ->
                                        statusMessage = err.message
                                        isStatusError = true
                                    }
                            }
                        ),
                        modifier = Modifier
                            .width(104.dp)
                            .testTag("hex_byte_editor_input")
                    )

                    Button(
                        onClick = {
                            val off = selectedOffset ?: return@Button
                            runCatching { HexByteCodec.parseSingleByte(byteInput) }
                                .onSuccess { newVal ->
                                    val copy = workingBytes.copyOf()
                                    copy[off] = newVal
                                    pushMutation(copy, off)
                                }
                                .onFailure { err ->
                                    statusMessage = err.message
                                    isStatusError = true
                                }
                        },
                        enabled = byteInput.length == 2,
                        modifier = Modifier.testTag("hex_apply_byte_button")
                    ) {
                        Text("Set")
                    }

                    IconButton(
                        onClick = {
                            val off = selectedOffset ?: return@IconButton
                            val list = workingBytes.toMutableList()
                            val insertPos = (off + 1).coerceAtMost(list.size)
                            list.add(insertPos, 0x00)
                            pushMutation(list.toByteArray(), insertPos)
                        },
                        modifier = Modifier.testTag("hex_insert_byte_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Insert 0x00 byte after selection",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val off = selectedOffset ?: return@IconButton
                            if (off in workingBytes.indices) {
                                val list = workingBytes.toMutableList()
                                list.removeAt(off)
                                pushMutation(list.toByteArray(), off)
                            }
                        },
                        modifier = Modifier.testTag("hex_delete_byte_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete selected byte",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (inspected.offset in modifiedOffsets && inspected.offset in originalBytes.indices) {
                        TextButton(
                            onClick = {
                                val off = inspected.offset
                                val copy = workingBytes.copyOf()
                                copy[off] = originalBytes[off]
                                pushMutation(copy, off)
                            }
                        ) {
                            Text("Revert")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MonoCodeStyle.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun HexEditorEmptyState(
    workspaceFiles: List<WorkspaceFileEntry>,
    onOpenWorkspaceFile: (String, FileScope) -> Unit,
    onPickBinary: () -> Unit,
    onCreateEmptyBuffer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Hex-Editor",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Öffne eine Datei aus dem Workspace oder importiere eine Binärdatei (.dex, .so, .bin, .apk, bis 512 KB).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickBinary,
                modifier = Modifier.weight(1f).testTag("hex_import_binary_button")
            ) {
                Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Importieren", maxLines = 1)
            }
            OutlinedButton(
                onClick = { onCreateEmptyBuffer("patch.bin") },
                modifier = Modifier.weight(1f).testTag("hex_new_buffer_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Neue .bin", maxLines = 1)
            }
        }

        if (workspaceFiles.isNotEmpty()) {
            Text(
                text = "Workspace-Dateien",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(workspaceFiles, key = { "${it.scope}:${it.relativePath}" }) { entry ->
                    Surface(
                        onClick = { onOpenWorkspaceFile(entry.relativePath, entry.scope) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = entry.relativePath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = ApkInspectorService.formatByteSize(entry.sizeBytes),
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
