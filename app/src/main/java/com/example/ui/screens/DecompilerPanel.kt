package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.decompiler.DecompilerInputMode
import com.example.domain.decompiler.PseudoCodeDecompiler
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecompilerPanel(
    initialSource: String,
    sourceTriggerKey: Int,
    onSavePseudoCode: (String, String) -> Unit,
    onAskBot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    val clipboard = LocalClipboardManager.current

    var rawInput by remember { mutableStateOf(initialSource) }
    var selectedMode by remember { mutableStateOf(DecompilerInputMode.AUTO) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var bannerText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceTriggerKey) {
        if (sourceTriggerKey > 0 && initialSource.isNotBlank()) {
            rawInput = initialSource
            selectedMode = DecompilerInputMode.AUTO
            selectedTab = 0
        }
    }

    val output = remember(rawInput, selectedMode) {
        PseudoCodeDecompiler.decompile(rawInput, selectedMode)
    }

    val viewTabs = listOf("Pseudo-Code", "Disasm", "Info")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("decompiler_panel")
    ) {
        // Toolbar: Input Mode Chips + Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DecompilerInputMode.entries.forEach { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode },
                    label = { Text(mode.label, style = MonoCodeStyle.copy(fontSize = 10.sp)) },
                    modifier = Modifier.testTag("decompiler_mode_${mode.name.lowercase()}")
                )
            }

            TextButton(
                onClick = {
                    rawInput = PseudoCodeDecompiler.SAMPLE_SMALI
                    selectedMode = DecompilerInputMode.SMALI
                    bannerText = "Loaded sample Smali method"
                },
                modifier = Modifier.testTag("decompiler_load_sample_button")
            ) {
                Text("Beispiel", style = MaterialTheme.typography.labelSmall)
            }

            IconButton(
                onClick = {
                    rawInput = ""
                    bannerText = null
                },
                modifier = Modifier.testTag("decompiler_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = "Clear decompiler input",
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    if (output.pseudoCode.isNotBlank()) {
                        clipboard.setText(AnnotatedString(output.pseudoCode))
                        bannerText = "Pseudo-code copied"
                    }
                },
                enabled = output.pseudoCode.isNotBlank(),
                modifier = Modifier.testTag("decompiler_copy_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy pseudo-code",
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    if (output.pseudoCode.isNotBlank()) {
                        onSavePseudoCode("decompiled/output.kt", output.pseudoCode)
                        bannerText = "Saved decompiled/output.kt"
                    }
                },
                enabled = output.pseudoCode.isNotBlank(),
                modifier = Modifier.testTag("decompiler_save_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = "Save pseudo-code to workspace",
                    tint = if (output.pseudoCode.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = {
                    if (rawInput.isNotBlank()) {
                        onAskBot(
                            "Refine this decompiled pseudo-code, suggest meaningful names, and highlight any security checks or bypasses:\n\n" +
                                "Raw (${output.detectedMode.label}):\n```\n${rawInput.take(2400)}\n```\n\n" +
                                "Initial Pseudo-Code:\n```kotlin\n${output.pseudoCode.take(2400)}\n```"
                        )
                    }
                },
                enabled = rawInput.isNotBlank(),
                modifier = Modifier.testTag("decompiler_ask_bot_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = "Ask bot to refine pseudo-code",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Source Input Editor (compact top split)
        OutlinedTextField(
            value = rawInput,
            onValueChange = {
                rawInput = it
                bannerText = null
            },
            placeholder = {
                Text(
                    "Smali-Code oder Dalvik-Hex (z. B. 12 10 0F 00) einfügen…",
                    style = MonoCodeStyle.copy(fontSize = 11.sp)
                )
            },
            textStyle = MonoCodeStyle.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
            minLines = 4,
            maxLines = 6,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("decompiler_raw_input")
        )

        if (!bannerText.isNullOrBlank()) {
            Text(
                text = bannerText.orEmpty(),
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = workspaceColors.success,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }
        if (!output.warning.isNullOrBlank()) {
            Text(
                text = output.warning,
                style = MonoCodeStyle.copy(fontSize = 10.sp),
                color = workspaceColors.warning,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }

        // Output Tabs
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            viewTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("decompiler_tab_${label.lowercase()}")
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Output Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(10.dp)
        ) {
            if (rawInput.isBlank()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Offline Pseudo-Code Decompiler",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Füge Smali oder rohes Dalvik-Hex ein, sende Bytes aus dem Hex-Editor oder tippe auf 'Beispiel'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> {
                        Text(
                            text = output.pseudoCode.ifBlank { "// No instructions translated" },
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .testTag("decompiler_pseudocode_output")
                        )
                    }

                    1 -> {
                        Text(
                            text = output.disassembly.ifBlank { "// No disassembly available" },
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        )
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DecompilerStatRow("Erkannter Modus", output.detectedMode.label)
                            output.stats.className?.let { DecompilerStatRow("Klasse", it) }
                            DecompilerStatRow("Methoden", output.stats.methodCount.toString())
                            DecompilerStatRow("Instruktionen", output.stats.instructionCount.toString())
                            DecompilerStatRow("Verzweigungen", output.stats.branchCount.toString())
                            DecompilerStatRow("Aufrufe", output.stats.callCount.toString())

                            if (output.stats.stringLiterals.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Gefundene Strings (${output.stats.stringLiterals.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                output.stats.stringLiterals.forEach { str ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "\"$str\"",
                                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                                            color = workspaceColors.success,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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

@Composable
private fun DecompilerStatRow(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
