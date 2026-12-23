package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.FileScope
import com.example.ui.components.CodeLanguage
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.components.SyntaxPalette
import com.example.ui.components.SyntaxVisualTransformation
import com.example.ui.theme.MonoCodeStyle

@Composable
internal fun DesktopCodeEditorView(
    creatingNew: Boolean,
    openFilePath: String?,
    initialContent: String,
    fileScope: FileScope,
    onBack: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenInHex: (String, FileScope) -> Unit,
    onOpenInDecompiler: (String) -> Unit,
    onRunInScriptConsole: (String, String) -> Unit = { _, _ -> }
) {
    val editorKey = "${creatingNew}_${openFilePath.orEmpty()}"
    var draftPath by remember(editorKey) { mutableStateOf(openFilePath.orEmpty()) }
    var draftContent by remember(editorKey, initialContent) { mutableStateOf(initialContent) }
    var savedBaseline by remember(editorKey, initialContent) { mutableStateOf(initialContent) }

    val undoStack = remember(editorKey, initialContent) { mutableStateListOf<String>() }
    val redoStack = remember(editorKey, initialContent) { mutableStateListOf<String>() }

    var languageOverride by remember(editorKey) { mutableStateOf<CodeLanguage?>(null) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var lastEditLength by remember(editorKey, initialContent) { mutableIntStateOf(initialContent.length) }

    val detectedLanguage = remember(draftPath, languageOverride) {
        languageOverride ?: SyntaxHighlighter.detectLanguage(draftPath)
    }
    val isDark = isSystemInDarkTheme()
    val editorBg = if (isDark) Color(0xFF0D1117) else Color(0xFFF6F8FA)
    val gutterBg = if (isDark) Color(0xFF090C10) else Color(0xFFEBEEF2)
    val editorFg = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val gutterFg = if (isDark) Color(0xFF6E7681) else Color(0xFF6E7781)
    val palette = remember(isDark) { if (isDark) SyntaxPalette.Dark else SyntaxPalette.Light }
    val visualTransformation = remember(detectedLanguage, palette) {
        SyntaxVisualTransformation(detectedLanguage, palette)
    }

    val isDirty = draftContent != savedBaseline || (creatingNew && draftPath.isNotBlank())
    val lines = remember(draftContent) {
        val count = draftContent.count { it == '\n' } + 1
        count.coerceAtLeast(1)
    }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("desktop_code_editor")
    ) {
        // Editor Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("code_editor_back_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        if (isDirty) append("● ")
                        append(if (creatingNew) "New File" else openFilePath.orEmpty())
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!creatingNew && openFilePath != null) {
                if (detectedLanguage == CodeLanguage.PYTHON || detectedLanguage == CodeLanguage.SHELL) {
                    IconButton(
                        onClick = {
                            val langTag = if (detectedLanguage == CodeLanguage.PYTHON) "python" else "bash"
                            onRunInScriptConsole(langTag, draftContent)
                        },
                        modifier = Modifier.testTag("code_editor_run_script_button")
                    ) {
                        Icon(
                            Icons.Outlined.PlayArrow,
                            contentDescription = "Run in Script Console",
                            tint = Color(0xFF69F0AE),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { onOpenInDecompiler(draftContent) },
                    modifier = Modifier.testTag("code_editor_decompiler_button")
                ) {
                    Icon(
                        Icons.Outlined.Code,
                        contentDescription = "Open in Decompiler",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onOpenInHex(openFilePath, fileScope) },
                    modifier = Modifier.testTag("code_editor_hex_button")
                ) {
                    Icon(
                        Icons.Outlined.DataObject,
                        contentDescription = "Open in Hex Editor",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onDelete(openFilePath) },
                    modifier = Modifier.testTag("code_editor_delete_button")
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete file",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    val targetPath = draftPath.trim()
                    if (targetPath.isNotEmpty()) {
                        savedBaseline = draftContent
                        onSave(targetPath, draftContent)
                    }
                },
                enabled = draftPath.isNotBlank(),
                modifier = Modifier.testTag("code_editor_save_button")
            ) {
                Icon(
                    Icons.Outlined.Save,
                    contentDescription = "Save file",
                    tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (creatingNew) {
            OutlinedTextField(
                value = draftPath,
                onValueChange = { draftPath = it },
                label = { Text("Path (e.g. scripts/hook.js, notes/recon.kt)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("code_editor_new_path_input")
            )
        }

        // Compact IDE Toolbar: Language Selector + Undo/Redo + Word Wrap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                Surface(
                    onClick = { showLanguageMenu = true },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("code_editor_language_chip")
                ) {
                    Text(
                        text = "${detectedLanguage.label} ▾",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(draftContent)
                        draftContent = undoStack.removeAt(undoStack.lastIndex)
                        lastEditLength = draftContent.length
                    }
                },
                enabled = undoStack.isNotEmpty(),
                modifier = Modifier.testTag("code_editor_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "Undo",
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(draftContent)
                        draftContent = redoStack.removeAt(redoStack.lastIndex)
                        lastEditLength = draftContent.length
                    }
                },
                enabled = redoStack.isNotEmpty(),
                modifier = Modifier.testTag("code_editor_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                    contentDescription = "Redo",
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = { wordWrap = !wordWrap },
                modifier = Modifier.testTag("code_editor_wrap_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.WrapText,
                    contentDescription = if (wordWrap) "Disable word wrap" else "Enable word wrap",
                    tint = if (wordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Scrollable Code Surface with Aligned Line-Number Gutter
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(editorBg)
                .verticalScroll(vScroll)
        ) {
            // Line-number gutter
            Column(
                modifier = Modifier
                    .background(gutterBg)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.End
            ) {
                for (n in 1..lines) {
                    Text(
                        text = n.toString(),
                        style = MonoCodeStyle.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp
                        ),
                        color = gutterFg,
                        textAlign = TextAlign.End
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            val fieldMod = if (wordWrap) {
                Modifier
                    .weight(1f)
                    .padding(end = 10.dp, top = 10.dp, bottom = 18.dp)
            } else {
                Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
                    .padding(end = 24.dp, top = 10.dp, bottom = 18.dp)
            }

            Box(modifier = fieldMod) {
                if (draftContent.isEmpty()) {
                    Text(
                        text = "// Start typing code or notes…",
                        style = MonoCodeStyle.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                        color = gutterFg
                    )
                }
                BasicTextField(
                    value = draftContent,
                    onValueChange = { updated ->
                        // Push snapshot on meaningful change (newline or burst > 8 chars) to keep undo crisp
                        val delta = kotlin.math.abs(updated.length - lastEditLength)
                        val addedNewline = updated.count { it == '\n' } != draftContent.count { it == '\n' }
                        if (undoStack.isEmpty() || delta >= 8 || addedNewline) {
                            if (undoStack.size >= 40) undoStack.removeAt(0)
                            undoStack.add(draftContent)
                            redoStack.clear()
                            lastEditLength = updated.length
                        }
                        draftContent = updated
                    },
                    textStyle = MonoCodeStyle.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = editorFg
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = visualTransformation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 48.dp)
                        .testTag("code_editor_text_field")
                )
            }
        }

        // Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${detectedLanguage.label} · ${fileScope.label}",
                style = MonoCodeStyle.copy(fontSize = 9.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = buildString {
                    append("$lines lines · ${draftContent.length} chars")
                    if (isDirty) append(" · Unsaved")
                    else append(" · Saved")
                },
                style = MonoCodeStyle.copy(fontSize = 9.5.sp),
                color = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
