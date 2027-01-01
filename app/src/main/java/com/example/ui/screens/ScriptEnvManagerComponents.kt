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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle

data class ScriptPresetParam(
    val key: String,
    val label: String,
    val defaultValue: String,
    val placeholder: String = ""
)

data class InteractiveScriptPreset(
    val id: String,
    val title: String,
    val description: String,
    val language: ScriptLanguageOption,
    val filename: String,
    val code: String,
    val params: List<ScriptPresetParam> = emptyList()
)

val INTERACTIVE_SCRIPT_PRESETS: List<InteractiveScriptPreset> = listOf(
    InteractiveScriptPreset(
        id = "preset_env_probe",
        title = "Env & Sys Probe",
        description = "Inspect Python runtime and active sandbox environment variables",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/env_probe.py",
        code = """
            import os
            import sys
            print("Python:", sys.version)
            print("Platform:", sys.platform)
            env_map = os.environ
            print("Env Vars:", len(env_map))
            print(env_map)
        """.trimIndent()
    ),
    InteractiveScriptPreset(
        id = "preset_workspace_audit",
        title = "Workspace Audit",
        description = "Scan sandbox directories and write a dated audit log",
        language = ScriptLanguageOption.BASH,
        filename = "scripts/workspace_audit.sh",
        params = listOf(
            ScriptPresetParam(
                key = "AUDIT_TAG",
                label = "Audit Tag",
                defaultValue = "daily-check",
                placeholder = "e.g. release-rc1"
            ),
            ScriptPresetParam(
                key = "TARGET_DIR",
                label = "Directory",
                defaultValue = ".",
                placeholder = ". or scripts"
            )
        ),
        code = """
            echo "=== Audit: ${'$'}AUDIT_TAG ==="
            ls ${'$'}TARGET_DIR
            tree ${'$'}TARGET_DIR
            echo "Audit ${'$'}AUDIT_TAG complete in ${'$'}PWD" > reports/audit_latest.txt
            cat reports/audit_latest.txt
        """.trimIndent()
    ),
    InteractiveScriptPreset(
        id = "preset_grep_search",
        title = "File Grep",
        description = "Search sandbox files for a keyword or pattern",
        language = ScriptLanguageOption.BASH,
        filename = "scripts/grep_search.sh",
        params = listOf(
            ScriptPresetParam(
                key = "GREP_PATTERN",
                label = "Pattern",
                defaultValue = "print",
                placeholder = "e.g. TODO, import, error"
            ),
            ScriptPresetParam(
                key = "TARGET_PATH",
                label = "Target Path",
                defaultValue = "scripts",
                placeholder = "scripts or ."
            )
        ),
        code = """
            echo "Searching '${'$'}GREP_PATTERN' in ${'$'}TARGET_PATH..."
            grep -rn ${'$'}GREP_PATTERN ${'$'}TARGET_PATH
        """.trimIndent()
    ),
    InteractiveScriptPreset(
        id = "preset_hash_toolkit",
        title = "Hash & Base64",
        description = "Compute SHA-256, MD5, and Base64 digest for an input string",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/digest_toolkit.py",
        params = listOf(
            ScriptPresetParam(
                key = "DIGEST_INPUT",
                label = "Input Text",
                defaultValue = "binny-sandbox-v2",
                placeholder = "Text to hash and encode"
            )
        ),
        code = """
            import os
            import hashlib
            import base64
            payload = os.getenv("DIGEST_INPUT", "binny-sandbox-v2")
            b64 = base64.b64encode(payload)
            sha = hashlib.sha256(payload).hexdigest()
            md5 = hashlib.md5(payload).hexdigest()
            print("Input:", payload)
            print("Base64:", b64)
            print("SHA256:", sha)
            print("MD5:", md5)
        """.trimIndent()
    ),
    InteractiveScriptPreset(
        id = "preset_manifest",
        title = "JSON Manifest",
        description = "Generate a structured build manifest JSON inside scripts/",
        language = ScriptLanguageOption.PYTHON,
        filename = "scripts/gen_manifest.py",
        params = listOf(
            ScriptPresetParam(
                key = "PROJECT_NAME",
                label = "Project Name",
                defaultValue = "BinnyLab",
                placeholder = "App or module name"
            ),
            ScriptPresetParam(
                key = "BUILD_MODE",
                label = "Build Mode",
                defaultValue = "sandbox",
                placeholder = "debug, staging, prod"
            )
        ),
        code = """
            import os
            import json
            import time
            data = {
                "project": os.getenv("PROJECT_NAME", "BinnyLab"),
                "mode": os.getenv("BUILD_MODE", "sandbox"),
                "bot": os.getenv("BOT_ID", "assistant"),
                "ts": time.time()
            }
            out = json.dumps(data, indent=2)
            print(out)
            open("scripts/manifest.json", "w").write(out)
        """.trimIndent()
    ),
    InteractiveScriptPreset(
        id = "preset_sys_proc",
        title = "Process & Env",
        description = "Dump uptime, process table, and environment variables",
        language = ScriptLanguageOption.BASH,
        filename = "scripts/sys_status.sh",
        code = """
            uptime
            ps
            env
        """.trimIndent()
    )
)

@Composable
internal fun ScriptEnvManagerContent(
    botId: String,
    envVars: Map<String, String>,
    onSetEnvVar: (String, String) -> Unit,
    onRemoveEnvVar: (String) -> Unit,
    onApplyPresetEnv: (Map<String, String>) -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var keyDraft by remember { mutableStateOf("") }
    var valueDraft by remember { mutableStateOf("") }
    var revealValues by remember { mutableStateOf(true) }

    val panelBg = Color(0xFF0D1117)
    val cardBg = Color(0xFF131922)
    val borderColor = Color(0xFF30363D)
    val codeFg = Color(0xFFE6EDF3)
    val mutedFg = Color(0xFF8B949E)

    WithSafeTextToolbar {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(panelBg)
                .padding(10.dp)
                .testTag("script_env_manager_panel"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick Env Profiles Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Profiles:",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedFg
                )
                FilterChip(
                    selected = envVars["LOG_LEVEL"] == "DEBUG",
                    onClick = {
                        haptics.selectionTick()
                        onApplyPresetEnv(
                            envVars + mapOf(
                                "LOG_LEVEL" to "DEBUG",
                                "SANDBOX_MODE" to "interactive",
                                "VERBOSE" to "1"
                            )
                        )
                    },
                    label = { Text("Debug Mode", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("env_profile_debug")
                )
                FilterChip(
                    selected = envVars["AUDIT_STRICT"] == "true",
                    onClick = {
                        haptics.selectionTick()
                        onApplyPresetEnv(
                            envVars + mapOf(
                                "AUDIT_STRICT" to "true",
                                "LOG_LEVEL" to "WARN",
                                "MAX_RETRIES" to "3"
                            )
                        )
                    },
                    label = { Text("Strict Audit", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("env_profile_audit")
                )
                if (envVars.isNotEmpty()) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            haptics.tap()
                            onApplyPresetEnv(emptyMap())
                        },
                        label = { Text("Clear Custom", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("env_profile_clear")
                    )
                }
            }

            // Add / Update Env Variable Form
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ADD OR UPDATE VARIABLE",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = mutedFg
                        )
                        IconButton(
                            onClick = { revealValues = !revealValues },
                            modifier = Modifier.testTag("env_toggle_reveal_button")
                        ) {
                            Icon(
                                imageVector = if (revealValues) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (revealValues) "Mask values" else "Reveal values",
                                tint = mutedFg,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0A0E14),
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.weight(0.44f)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                if (keyDraft.isEmpty()) {
                                    Text(
                                        text = "KEY_NAME",
                                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                                        color = mutedFg.copy(alpha = 0.6f)
                                    )
                                }
                                BasicTextField(
                                    value = keyDraft,
                                    onValueChange = { keyDraft = it },
                                    singleLine = true,
                                    textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = Color(0xFF79C0FF)),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("env_key_input")
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0A0E14),
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.weight(0.56f)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                if (valueDraft.isEmpty()) {
                                    Text(
                                        text = "value",
                                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                                        color = mutedFg.copy(alpha = 0.6f)
                                    )
                                }
                                BasicTextField(
                                    value = valueDraft,
                                    onValueChange = { valueDraft = it },
                                    singleLine = true,
                                    textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = codeFg),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("env_value_input")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = {
                                val cleanedKey = keyDraft.trim()
                                if (cleanedKey.isNotEmpty()) {
                                    haptics.tap()
                                    onSetEnvVar(cleanedKey, valueDraft)
                                    keyDraft = ""
                                    valueDraft = ""
                                }
                            },
                            enabled = keyDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = workspaceColors.success,
                                contentColor = Color(0xFF06210E)
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("env_add_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Variable", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Variable List (Custom + System Read-Only)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (envVars.isEmpty()) {
                    item(key = "env_empty") {
                        Text(
                            text = "No custom variables yet. Add one above or pick a profile — variables are automatically injected into Bash (\$KEY) and Python (os.environ / os.getenv).",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedFg,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                } else {
                    items(envVars.entries.toList(), key = { "custom_${it.key}" }) { (k, v) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    keyDraft = k
                                    valueDraft = v
                                }
                                .testTag("env_row_$k")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = k,
                                    style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = Color(0xFF79C0FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.42f)
                                )
                                Text(
                                    text = if (revealValues) v else "••••••••",
                                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                                    color = codeFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.58f)
                                )
                                IconButton(
                                    onClick = {
                                        haptics.tap()
                                        onRemoveEnvVar(k)
                                    },
                                    modifier = Modifier.testTag("env_delete_$k")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove $k",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "env_system_header") {
                    HorizontalDivider(color = borderColor, modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "SANDBOX SYSTEM ENVIRONMENT (READ-ONLY)",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = mutedFg
                    )
                }

                val systemEntries = listOf(
                    "BOT_ID" to botId,
                    "HOME" to "/bot_workspace/bots/$botId",
                    "SHARED" to "/bot_workspace/shared",
                    "PWD" to "/bot_workspace/bots/$botId"
                )
                items(systemEntries, key = { "sys_${it.first}" }) { (sysKey, sysVal) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0A0E14),
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = mutedFg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = sysKey,
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = mutedFg,
                                modifier = Modifier.width(68.dp)
                            )
                            Text(
                                text = sysVal,
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = codeFg.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScriptPresetRunnerDialog(
    preset: InteractiveScriptPreset,
    onRunWithEnv: (InteractiveScriptPreset, Map<String, String>) -> Unit,
    onLoadIntoEditor: (InteractiveScriptPreset, Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val paramValues = remember(preset.id) {
        mutableStateMapOf<String, String>().apply {
            preset.params.forEach { put(it.key, it.defaultValue) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Column {
                Text(
                    text = preset.title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${preset.language.label} · ${preset.filename}",
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            WithSafeTextToolbar {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    preset.params.forEach { param ->
                        OutlinedTextField(
                            value = paramValues[param.key].orEmpty(),
                            onValueChange = { paramValues[param.key] = it },
                            label = { Text("${param.label} (\$${param.key})") },
                            placeholder = { if (param.placeholder.isNotBlank()) Text(param.placeholder) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preset_param_${param.key}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            Button(
                onClick = {
                    val snapshot = paramValues.toMap()
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onRunWithEnv(preset, snapshot)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("preset_run_now_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Run Preset")
            }
        },
        dismissButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        val snapshot = paramValues.toMap()
                        dismissWithTextCleanup(focus, keyboard, toolbar) {
                            onLoadIntoEditor(preset, snapshot)
                            onDismiss()
                        }
                    }
                ) {
                    Text("Load")
                }
                TextButton(
                    onClick = { dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss) }
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
