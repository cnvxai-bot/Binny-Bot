package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.ShellCommandResult
import com.example.domain.model.resolveAgentProfile
import com.example.ui.components.BotAvatar
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCodingAgentSheet(
    activeThread: BotThread,
    activeEngineLabel: String,
    endpoints: List<EndpointConfig>,
    onSwitchAgentKind: (CodingAgentKind) -> Unit,
    onAssignExistingEndpoint: (String?) -> Unit,
    onQuickConnectEndpoint: (
        kind: CodingAgentKind,
        endpointName: String,
        rawUrl: String,
        modelName: String,
        apiKey: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit
    ) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    agentProfiles: Map<CodingAgentKind, AgentProfileConfig> = emptyMap(),
    onOpenProfilesSheet: (CodingAgentKind) -> Unit = {}
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var selectedKind by remember(activeThread.id, activeThread.agentKind) {
        mutableStateOf(activeThread.agentKind)
    }
    val selectedProfile = remember(selectedKind, agentProfiles) {
        resolveAgentProfile(selectedKind, agentProfiles)
    }
    var endpointName by remember(selectedKind, selectedProfile.displayName) {
        mutableStateOf(selectedProfile.displayName)
    }
    var baseUrl by remember(selectedKind, selectedProfile.defaultBaseUrl) {
        mutableStateOf(
            if (selectedKind == CodingAgentKind.GEMINI_NATIVE) "" else selectedProfile.defaultBaseUrl
        )
    }
    var modelName by remember(selectedKind, selectedProfile.defaultModel) {
        mutableStateOf(selectedProfile.defaultModel)
    }
    var apiKey by remember(selectedKind) { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val openAiEndpoints = remember(endpoints) {
        endpoints.filter { it.type == EndpointType.OPENAI_COMPATIBLE }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("quick_coding_agent_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Hub,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Connect Coding Agent",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeThread.title} · $activeEngineLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close agent hub"
                    )
                }
            }

            // Agent runtime selector pills
            Text(
                text = "Agent Runtime",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CodingAgentKind.entries.forEach { kind ->
                    val isSelected = selectedKind == kind
                    val chipProfile = resolveAgentProfile(kind, agentProfiles)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            haptics.selectionTick()
                            selectedKind = kind
                            errorMessage = null
                        },
                        leadingIcon = {
                            BotAvatar(
                                shape = chipProfile.avatarShape,
                                accentHex = chipProfile.accentHex,
                                size = 18.dp,
                                style = chipProfile.avatarStyle,
                                animated = false,
                                customAvatarPath = chipProfile.customAvatarPath
                            )
                        },
                        label = { Text(chipProfile.displayName) },
                        modifier = Modifier.testTag("agent_hub_chip_${kind.name.lowercase()}")
                    )
                }
            }

            // Selected agent summary card with custom avatar & Customize action
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, Color(selectedProfile.accentHex).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BotAvatar(
                            shape = selectedProfile.avatarShape,
                            accentHex = selectedProfile.accentHex,
                            size = 42.dp,
                            style = selectedProfile.avatarStyle,
                            showAmbientGlow = selectedProfile.avatarStyle == BotAvatarStyle.PLUSH,
                            tiltInPicker = selectedProfile.avatarStyle == BotAvatarStyle.FLAT,
                            animated = true,
                            customAvatarPath = selectedProfile.customAvatarPath
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedProfile.displayName} · ${selectedKind.protocolHint}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedProfile.roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(selectedProfile.accentHex),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = selectedKind.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenProfilesSheet(selectedKind)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_hub_customize_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Customize ${selectedProfile.displayName} Avatar & Profile")
                    }
                }
            }

            // Saved endpoints quick-assign row
            if (openAiEndpoints.isNotEmpty()) {
                Text(
                    text = "Saved Endpoints",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeThread.assignedEndpointId == null,
                        onClick = {
                            haptics.selectionTick()
                            onAssignExistingEndpoint(null)
                            onDismiss()
                        },
                        label = { Text("Global Default") }
                    )
                    openAiEndpoints.forEach { ep ->
                        val assigned = activeThread.assignedEndpointId == ep.id
                        FilterChip(
                            selected = assigned,
                            onClick = {
                                haptics.selectionTick()
                                onSwitchAgentKind(selectedKind)
                                onAssignExistingEndpoint(ep.id)
                                onDismiss()
                            },
                            leadingIcon = if (assigned) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = workspaceColors.success,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = ep.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("agent_hub_saved_${ep.id}")
                        )
                    }
                }
            }

            // Inline endpoint setup for external coding agents
            AnimatedVisibility(visible = selectedKind != CodingAgentKind.GEMINI_NATIVE) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = "Quick Connect URL",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            errorMessage = null
                        },
                        label = { Text("Base URL (/v1)") },
                        placeholder = { Text(selectedKind.suggestedBaseUrl) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_hub_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = modelName,
                            onValueChange = {
                                modelName = it
                                errorMessage = null
                            },
                            label = { Text("Model ID") },
                            placeholder = { Text(selectedKind.suggestedModel) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("agent_hub_model_input")
                        )
                        OutlinedTextField(
                            value = endpointName,
                            onValueChange = { endpointName = it },
                            label = { Text("Label") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key / Token (optional for local)") },
                        placeholder = { Text("sk-… or bridge token") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_hub_apikey_input")
                    )
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("agent_hub_open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text("All Settings")
                }

                Button(
                    onClick = {
                        haptics.tap()
                        if (selectedKind == CodingAgentKind.GEMINI_NATIVE) {
                            onSwitchAgentKind(CodingAgentKind.GEMINI_NATIVE)
                            onDismiss()
                        } else {
                            onQuickConnectEndpoint(
                                selectedKind,
                                endpointName,
                                baseUrl,
                                modelName,
                                apiKey,
                                { err -> errorMessage = err },
                                { onDismiss() }
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_hub_connect_button")
                ) {
                    Text(
                        if (selectedKind == CodingAgentKind.GEMINI_NATIVE) {
                            "Use Built-in Gemini"
                        } else {
                            "Connect & Assign"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (selectedKind != CodingAgentKind.GEMINI_NATIVE && selectedKind != activeThread.agentKind) {
                TextButton(
                    onClick = {
                        haptics.selectionTick()
                        onSwitchAgentKind(selectedKind)
                        onDismiss()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("agent_hub_switch_persona_only_button")
                ) {
                    Text("Switch badge only (keep current endpoint)")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCommandSheet(
    botTitle: String,
    isRunning: Boolean,
    lastResult: ShellCommandResult?,
    onRunCommand: (command: String, postToChat: Boolean) -> Unit,
    onOpenFullTerminal: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var commandText by remember { mutableStateOf("") }
    var postToChat by remember { mutableStateOf(true) }
    val presetCommands = remember {
        listOf("ls -la", "tree", "pwd", "env", "ls /shared", "help")
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("quick_command_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1F3B28)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = Color(0xFF69F0AE),
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Run Workspace Command",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Sandboxed shell for $botTitle",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close command sheet"
                    )
                }
            }

            // Quick command chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetCommands.forEach { preset ->
                    Surface(
                        onClick = {
                            haptics.selectionTick()
                            commandText = preset
                            onRunCommand(preset, postToChat)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0D1117),
                        border = BorderStroke(1.dp, Color(0xFF30363D)),
                        modifier = Modifier.testTag("quick_cmd_chip_$preset")
                    ) {
                        Text(
                            text = "$ $preset",
                            style = MonoCodeStyle.copy(fontSize = 11.5.sp),
                            color = Color(0xFF69F0AE),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                label = { Text("Command") },
                placeholder = { Text("ls -la, cat notes.md, grep TODO .") },
                singleLine = true,
                textStyle = MonoCodeStyle.copy(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (commandText.isNotBlank() && !isRunning) {
                            haptics.tap()
                            onRunCommand(commandText, postToChat)
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_command_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Post output to chat thread",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Lets the coding agent inspect stdout/stderr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = postToChat,
                    onCheckedChange = { postToChat = it },
                    modifier = Modifier.testTag("quick_command_post_toggle")
                )
            }

            // Live output preview
            if (lastResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(
                        1.dp,
                        if (lastResult.isSuccess) Color(0xFF30363D) else Color(0xFFFF453A)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$ ${lastResult.command}",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = workspaceColors.success
                            )
                            Text(
                                text = "${lastResult.durationMs}ms",
                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                color = Color(0xFF8B949E)
                            )
                        }
                        Text(
                            text = lastResult.output.ifBlank { "(no output)" },
                            style = MonoCodeStyle.copy(fontSize = 11.sp),
                            color = if (lastResult.isSuccess) Color(0xFFE6EDF3) else Color(0xFFFF7B72)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenFullTerminal()
                    },
                    modifier = Modifier.testTag("quick_command_open_desktop_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DesktopWindows,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text("Terminal")
                }

                Button(
                    onClick = {
                        haptics.tap()
                        onRunCommand(commandText, postToChat)
                    },
                    enabled = commandText.isNotBlank() && !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_command_run_button")
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                    }
                    Text("Run Command")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCodeReviewSheet(
    botTitle: String,
    onInspectSnippet: (languageTag: String, code: String) -> Unit,
    onAskBotReview: (prompt: String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val languages = remember {
        listOf("kotlin", "python", "typescript", "javascript", "bash", "json", "sql")
    }
    var selectedLang by remember { mutableStateOf("kotlin") }
    var codeText by remember { mutableStateOf("") }
    var focusNote by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("quick_code_review_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Review Code Snippet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Inspect syntax/diff or ask $botTitle to review",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close code review sheet"
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                languages.forEach { lang ->
                    FilterChip(
                        selected = selectedLang == lang,
                        onClick = {
                            haptics.selectionTick()
                            selectedLang = lang
                        },
                        label = { Text(lang) }
                    )
                }
            }

            OutlinedTextField(
                value = codeText,
                onValueChange = { codeText = it },
                label = { Text("Paste code or diff") },
                placeholder = { Text("Paste a function, stack trace, or git diff to review…") },
                textStyle = MonoCodeStyle.copy(fontSize = 12.sp),
                minLines = 5,
                maxLines = 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_review_code_input")
            )

            OutlinedTextField(
                value = focusNote,
                onValueChange = { focusNote = it },
                label = { Text("Review focus (optional)") },
                placeholder = { Text("e.g. Check concurrency, null safety, or perf") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        onDismiss()
                        onInspectSnippet(selectedLang, codeText.trim())
                    },
                    enabled = codeText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_review_inspect_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text("Inspect & Diff")
                }

                Button(
                    onClick = {
                        haptics.tap()
                        val noteLine = focusNote.trim().takeIf { it.isNotEmpty() }
                            ?.let { "Focus on: $it\n\n" }
                            .orEmpty()
                        val prompt = buildString {
                            appendLine("Review this $selectedLang snippet for bugs, edge cases, security issues, and improvements:")
                            append(noteLine)
                            appendLine("```$selectedLang")
                            appendLine(codeText.trim())
                            append("```")
                        }
                        onDismiss()
                        onAskBotReview(prompt)
                    },
                    enabled = codeText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_review_send_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text("Review")
                }
            }
        }
    }
}
