package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.components.rememberWorkspaceHaptics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.computer.ScriptExecutionResult
import com.example.ui.components.CodeLanguage
import com.example.ui.components.SyntaxPalette
import com.example.ui.components.SyntaxVisualTransformation
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.ComputerUiState
import java.util.Locale

enum class ScriptLanguageOption(
    val id: String,
    val label: String,
    val shortBadge: String,
    val defaultPath: String,
    val codeLanguage: CodeLanguage
) {
    PYTHON(
        id = "python",
        label = "Python",
        shortBadge = "PY",
        defaultPath = "scripts/app.py",
        codeLanguage = CodeLanguage.PYTHON
    ),
    BASH(
        id = "bash",
        label = "Bash",
        shortBadge = "SH",
        defaultPath = "scripts/check.sh",
        codeLanguage = CodeLanguage.SHELL
    );

    companion object {
        fun fromTag(tag: String?): ScriptLanguageOption {
            val normalized = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return if (normalized in setOf("sh", "bash", "shell", "zsh", "console")) BASH else PYTHON
        }
    }
}

data class ScriptTemplate(
    val id: String,
    val title: String,
    val language: ScriptLanguageOption,
    val filename: String,
    val code: String
)

val SCRIPT_STARTER_TEMPLATES: List<ScriptTemplate> = listOf(
    ScriptTemplate(
        id = "py_base64",
        title = "Base64 Helper",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/base64_helper.py",
        code = """
            import base64
            encoded = "QmlubnlMYWIgQXBwIFNhbmRib3g="
            decoded = base64.b64decode(encoded)
            print("Decoded:", decoded)
            print("Length:", len(decoded))
        """.trimIndent()
    ),
    ScriptTemplate(
        id = "py_hash",
        title = "SHA-256 Digest",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/hash_text.py",
        code = """
            import hashlib
            payload = "binnylab-release-v1"
            sha = hashlib.sha256(payload).hexdigest()
            md5 = hashlib.md5(payload).hexdigest()
            print("SHA256:", sha)
            print("MD5:", md5)
            open("scripts/checksums.txt", "w").write(sha)
        """.trimIndent()
    ),
    ScriptTemplate(
        id = "py_tasks",
        title = "Task Checklist",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/format_tasks.py",
        code = """
            tasks = ["Design screen", "Wire state", "Add tests"]
            print("Tasks:", len(tasks))
            for task in tasks:
                print("-", task.upper())
        """.trimIndent()
    ),
    ScriptTemplate(
        id = "py_urls",
        title = "Extract URLs",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/extract_urls.py",
        code = """
            import re
            sample = "Docs https://developer.android.com/compose and API https://api.example.com/v1"
            urls = re.findall("https://[^ ]+", sample)
            print("Found:", len(urls))
            for u in urls:
                print(u)
        """.trimIndent()
    ),
    ScriptTemplate(
        id = "sh_check",
        title = "Workspace Check",
        language = ScriptLanguageOption.BASH,
        filename = "scripts/check.sh",
        code = """
            # Check workspace folders and write a summary log
            echo "Checking workspace..."
            for item in notes scripts reports; do
              if [ -d "${'$'}item" ]; then
                echo "DIR ok: ${'$'}item"
              else
                echo "DIR missing: ${'$'}item"
              fi
            done
            echo "check complete" > scripts/check_log.txt
            cat scripts/check_log.txt
        """.trimIndent()
    )
)

private enum class ScriptConsoleTab {
    CONSOLE,
    ENV
}

@Composable
internal fun ScriptConsolePanel(
    computerState: ComputerUiState,
    initialSource: String,
    initialLanguage: String,
    sourceTriggerKey: Int,
    onRunScript: (language: String, code: String, scriptPath: String?, saveFirst: Boolean, envOverride: Map<String, String>) -> Unit,
    onSaveScript: (path: String, content: String) -> Unit,
    onLoadWorkspaceScript: (path: String, onLoaded: (String) -> Unit) -> Unit,
    onClearOutput: () -> Unit,
    onAskBot: (String) -> Unit,
    botId: String = "assistant",
    sandboxEnvVars: Map<String, String> = emptyMap(),
    onSetSandboxEnvVar: (String, String) -> Unit = { _, _ -> },
    onRemoveSandboxEnvVar: (String) -> Unit = {},
    onApplySandboxEnvVars: (Map<String, String>) -> Unit = {}
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var selectedLanguage by remember {
        mutableStateOf(
            if (initialSource.isNotBlank()) ScriptLanguageOption.fromTag(initialLanguage)
            else ScriptLanguageOption.PYTHON
        )
    }
    var scriptPath by remember {
        mutableStateOf(
            if (initialSource.isNotBlank()) ScriptLanguageOption.fromTag(initialLanguage).defaultPath
            else SCRIPT_STARTER_TEMPLATES.first().filename
        )
    }
    var codeDraft by remember {
        mutableStateOf(
            if (initialSource.isNotBlank()) initialSource
            else SCRIPT_STARTER_TEMPLATES.first().code
        )
    }
    var activeTab by remember { mutableStateOf(ScriptConsoleTab.CONSOLE) }
    var activePresetDialog by remember { mutableStateOf<InteractiveScriptPreset?>(null) }
    var showLoadMenu by remember { mutableStateOf(false) }

    LaunchedEffect(sourceTriggerKey) {
        if (sourceTriggerKey > 0 && initialSource.isNotBlank()) {
            val lang = ScriptLanguageOption.fromTag(initialLanguage)
            selectedLanguage = lang
            scriptPath = lang.defaultPath
            codeDraft = initialSource
        }
    }

    val savedScripts = remember(computerState.workspaceFiles) {
        computerState.workspaceFiles.filter { entry ->
            !entry.isDirectory && entry.relativePath.lowercase(Locale.ROOT).let { p ->
                p.endsWith(".py") || p.endsWith(".sh") || p.endsWith(".bash")
            }
        }
    }

    val visualTransformation = remember(selectedLanguage) {
        SyntaxVisualTransformation(selectedLanguage.codeLanguage, SyntaxPalette.Dark)
    }
    val lineCount = remember(codeDraft) { (codeDraft.count { it == '\n' } + 1).coerceAtLeast(1) }
    val editorVScroll = rememberScrollState()
    val editorHScroll = rememberScrollState()
    val outputListState = rememberLazyListState()

    LaunchedEffect(computerState.scriptHistory.size) {
        if (computerState.scriptHistory.isNotEmpty()) {
            outputListState.animateScrollToItem(computerState.scriptHistory.lastIndex)
        }
    }

    val panelBg = Color(0xFF0D1117)
    val toolbarBg = Color(0xFF161B22)
    val consoleBg = Color(0xFF050608)
    val gutterBg = Color(0xFF090C10)
    val borderColor = Color(0xFF30363D)
    val codeFg = Color(0xFFE6EDF3)
    val mutedFg = Color(0xFF8B949E)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(panelBg)
            .testTag("script_console_panel")
    ) {
        // Top Header: Language switcher + Load dropdown + editable path
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(toolbarBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ScriptLanguageOption.entries.forEach { option ->
                val isSelected = activeTab == ScriptConsoleTab.CONSOLE && selectedLanguage == option
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color(0xFF21262D),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else borderColor
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            activeTab = ScriptConsoleTab.CONSOLE
                            selectedLanguage = option
                            val currentExt = scriptPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (option == ScriptLanguageOption.PYTHON && currentExt in setOf("sh", "bash")) {
                                scriptPath = scriptPath.substringBeforeLast('.') + ".py"
                            } else if (option == ScriptLanguageOption.BASH && currentExt == "py") {
                                scriptPath = scriptPath.substringBeforeLast('.') + ".sh"
                            }
                        }
                        .testTag("script_lang_${option.id}")
                ) {
                    Text(
                        text = option.label,
                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else codeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (activeTab == ScriptConsoleTab.ENV) MaterialTheme.colorScheme.secondaryContainer else Color(0xFF21262D),
                border = BorderStroke(
                    1.dp,
                    if (activeTab == ScriptConsoleTab.ENV) MaterialTheme.colorScheme.secondary else borderColor
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        activeTab = if (activeTab == ScriptConsoleTab.ENV) {
                            ScriptConsoleTab.CONSOLE
                        } else {
                            ScriptConsoleTab.ENV
                        }
                    }
                    .testTag("script_env_tab_button")
            ) {
                Text(
                    text = "Env (${sandboxEnvVars.size})",
                    style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = if (activeTab == ScriptConsoleTab.ENV) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        Color(0xFF79C0FF)
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Box {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF21262D),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showLoadMenu = true }
                        .testTag("script_console_load_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = stringResource(R.string.script_console_load),
                            tint = Color(0xFFFFB74D),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.script_console_load),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = codeFg
                        )
                    }
                }

                DropdownMenu(
                    expanded = showLoadMenu,
                    onDismissRequest = { showLoadMenu = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    if (savedScripts.isNotEmpty()) {
                        savedScripts.forEach { entry ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = entry.relativePath,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MonoCodeStyle.copy(fontSize = 11.sp)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Terminal,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showLoadMenu = false
                                    val lang = if (entry.relativePath.endsWith(".py", ignoreCase = true)) {
                                        ScriptLanguageOption.PYTHON
                                    } else {
                                        ScriptLanguageOption.BASH
                                    }
                                    selectedLanguage = lang
                                    scriptPath = entry.relativePath
                                    onLoadWorkspaceScript(entry.relativePath) { loaded ->
                                        codeDraft = loaded
                                    }
                                }
                            )
                        }
                        HorizontalDivider()
                    }
                    SCRIPT_STARTER_TEMPLATES.forEach { template ->
                        DropdownMenuItem(
                            text = { Text("${template.language.shortBadge} · ${template.title}") },
                            onClick = {
                                showLoadMenu = false
                                selectedLanguage = template.language
                                scriptPath = template.filename
                                codeDraft = template.code
                            }
                        )
                    }
                }
            }
        }

        if (activeTab == ScriptConsoleTab.ENV) {
            HorizontalDivider(color = borderColor)
            ScriptEnvManagerContent(
                botId = botId,
                envVars = sandboxEnvVars,
                onSetEnvVar = onSetSandboxEnvVar,
                onRemoveEnvVar = onRemoveSandboxEnvVar,
                onApplyPresetEnv = onApplySandboxEnvVars
            )
            return@Column
        }

        // Interactive Sandbox Script Presets Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Presets:",
                style = MaterialTheme.typography.labelSmall,
                color = mutedFg
            )
            INTERACTIVE_SCRIPT_PRESETS.forEach { preset ->
                FilterChip(
                    selected = scriptPath == preset.filename,
                    onClick = {
                        haptics.selectionTick()
                        if (preset.params.isNotEmpty()) {
                            activePresetDialog = preset
                        } else {
                            selectedLanguage = preset.language
                            scriptPath = preset.filename
                            codeDraft = preset.code
                            onRunScript(
                                preset.language.id,
                                preset.code,
                                preset.filename,
                                false,
                                emptyMap()
                            )
                        }
                    },
                    label = {
                        Text(
                            text = if (preset.params.isNotEmpty()) "${preset.title}…" else preset.title,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("script_${preset.id}_chip")
                )
            }
        }

        // Script Path Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF10141B))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "FILE:",
                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = mutedFg
            )
            BasicTextField(
                value = scriptPath,
                onValueChange = { scriptPath = it },
                singleLine = true,
                textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = Color(0xFF79C0FF)),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("script_console_path_input")
            )
            Text(
                text = "${lineCount}L",
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = mutedFg
            )
        }

        HorizontalDivider(color = borderColor)

        // Syntax-Highlighted Editor Area
        Row(
            modifier = Modifier
                .weight(0.52f)
                .fillMaxWidth()
                .background(panelBg)
        ) {
            // Line Number Gutter
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .background(gutterBg)
                    .verticalScroll(editorVScroll)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                for (i in 1..lineCount) {
                    Text(
                        text = i.toString(),
                        style = MonoCodeStyle.copy(fontSize = 11.sp, lineHeight = 16.sp),
                        color = mutedFg.copy(alpha = 0.7f),
                        textAlign = TextAlign.End
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .verticalScroll(editorVScroll)
                    .horizontalScroll(editorHScroll)
                    .padding(8.dp)
            ) {
                BasicTextField(
                    value = codeDraft,
                    onValueChange = { codeDraft = it },
                    textStyle = MonoCodeStyle.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = codeFg
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = visualTransformation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("script_console_editor")
                )
            }
        }

        // Action Bar: Save, Run, Clear, Ask Bot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(toolbarBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = {
                    onRunScript(
                        selectedLanguage.id,
                        codeDraft,
                        scriptPath.trim().takeIf { it.isNotEmpty() },
                        false,
                        emptyMap()
                    )
                },
                enabled = !computerState.isRunningScript && codeDraft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = workspaceColors.success,
                    contentColor = Color(0xFF06210E)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.testTag("script_console_run_button")
            ) {
                if (computerState.isRunningScript) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF06210E)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.script_console_run),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            OutlinedButton(
                onClick = {
                    val path = scriptPath.trim().ifBlank { selectedLanguage.defaultPath }
                    scriptPath = path
                    onSaveScript(path, codeDraft)
                },
                enabled = codeDraft.isNotBlank(),
                border = BorderStroke(1.dp, borderColor),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("script_console_save_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = null,
                    tint = codeFg,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.script_console_save),
                    style = MaterialTheme.typography.labelMedium,
                    color = codeFg
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = {
                    val lastOutput = computerState.scriptHistory.lastOrNull()?.output.orEmpty()
                    val prompt = buildString {
                        appendLine("Review this ${selectedLanguage.label} script (${scriptPath.ifBlank { "inline" }}):")
                        appendLine("```${selectedLanguage.id}")
                        appendLine(codeDraft.trim())
                        appendLine("```")
                        if (lastOutput.isNotBlank()) {
                            appendLine()
                            appendLine("Sandbox output:")
                            appendLine("```")
                            appendLine(lastOutput.take(1200))
                            appendLine("```")
                        }
                    }
                    onAskBot(prompt)
                },
                enabled = codeDraft.isNotBlank(),
                modifier = Modifier.testTag("script_console_ask_bot_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(R.string.script_console_ask_bot),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onClearOutput,
                enabled = computerState.scriptHistory.isNotEmpty(),
                modifier = Modifier.testTag("script_console_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.script_console_clear_output),
                    tint = mutedFg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        HorizontalDivider(color = borderColor)

        // Sandbox Output Console
        LazyColumn(
            state = outputListState,
            modifier = Modifier
                .weight(0.48f)
                .fillMaxWidth()
                .background(consoleBg)
                .testTag("script_console_output_list"),
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (computerState.scriptHistory.isEmpty()) {
                item(key = "script_console_empty") {
                    Text(
                        text = stringResource(R.string.script_console_hint),
                        style = MonoCodeStyle.copy(fontSize = 11.sp, lineHeight = 16.sp),
                        color = mutedFg
                    )
                }
            } else {
                itemsIndexed(
                    items = computerState.scriptHistory,
                    key = { idx, item -> "${idx}_${item.language}_${item.durationMs}_${item.hashCode()}" }
                ) { _, entry ->
                    ScriptOutputCard(entry = entry)
                }
            }
        }
    }

    activePresetDialog?.let { preset ->
        ScriptPresetRunnerDialog(
            preset = preset,
            onRunWithEnv = { chosen, params ->
                selectedLanguage = chosen.language
                scriptPath = chosen.filename
                codeDraft = chosen.code
                onRunScript(
                    chosen.language.id,
                    chosen.code,
                    chosen.filename,
                    false,
                    params
                )
            },
            onLoadIntoEditor = { chosen, params ->
                selectedLanguage = chosen.language
                scriptPath = chosen.filename
                codeDraft = chosen.code
                params.forEach { (k, v) -> onSetSandboxEnvVar(k, v) }
            },
            onDismiss = { activePresetDialog = null }
        )
    }
}

@Composable
private fun ScriptOutputCard(entry: ScriptExecutionResult) {
    val workspaceColors = LocalWorkspaceColors.current
    val statusColor = if (entry.isSuccess) workspaceColors.success else MaterialTheme.colorScheme.error
    val badge = if (entry.language.equals("python", ignoreCase = true)) "PY" else "SH"

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF0E1319),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = badge,
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = statusColor
                )
                Text(
                    text = entry.scriptPath ?: "(inline)",
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = Color(0xFF8B949E),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${entry.durationMs}ms",
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = Color(0xFF8B949E)
                )
            }
            Text(
                text = entry.output,
                style = MonoCodeStyle.copy(fontSize = 11.sp, lineHeight = 15.5.sp),
                color = if (entry.isSuccess) Color(0xFFE6EDF3) else Color(0xFFFFB4AB)
            )
        }
    }
}
