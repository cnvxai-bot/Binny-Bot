package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.RemoteComputerConfig
import com.example.domain.model.RemoteSecurityLevel
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.viewmodel.RemoteDesktopUiState

@Composable
internal fun RemoteComputerPanel(
    remoteState: RemoteDesktopUiState,
    onConnect: (hostUrl: String, label: String, allowInsecureLan: Boolean, bearerToken: String?, clearToken: Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshScreen: () -> Unit,
    onSendPointer: (action: String, xNorm: Float, yNorm: Float) -> Unit,
    onSendKeyOrText: (key: String?, text: String?) -> Unit,
    onRunRemoteShell: (command: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    var hostUrl by remember(remoteState.config.hostUrl) { mutableStateOf(remoteState.config.hostUrl) }
    var label by remember(remoteState.config.label) { mutableStateOf(remoteState.config.label) }
    var allowInsecureLan by remember(remoteState.config.allowInsecureLan) { mutableStateOf(remoteState.config.allowInsecureLan) }
    var bearerToken by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showSetupForm by remember(remoteState.isConnected) { mutableStateOf(!remoteState.isConnected) }
    var showRemoteShell by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf("") }
    var shellInput by remember { mutableStateOf("") }

    val validation = remember(hostUrl, allowInsecureLan) {
        RemoteComputerConfig.validateHostUrl(hostUrl, allowInsecureLan)
    }
    val securityColor = when (validation.securityLevel) {
        RemoteSecurityLevel.TLS_HTTPS -> workspaceColors.success
        RemoteSecurityLevel.TRUSTED_TUNNEL_OR_LAN -> workspaceColors.warning
        RemoteSecurityLevel.UNTRUSTED_CLEARTEXT -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Security & Connection Header Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, securityColor.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (validation.isValid) Icons.Outlined.Lock else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = securityColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            remoteState.isConnected -> "Connected · ${remoteState.config.label}"
                            !remoteState.errorMessage.isNullOrBlank() -> remoteState.errorMessage
                            remoteState.isConnecting -> "Connecting securely…"
                            else -> "Remote PC Disconnected"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(validation.message)
                            if (remoteState.screenLatencyMs > 0L) {
                                append(" · ${remoteState.screenLatencyMs}ms")
                            }
                            if (remoteState.config.hasToken && bearerToken.isBlank()) {
                                append(" · Saved token ready")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { showSetupForm = !showSetupForm },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (showSetupForm) "Hide" else "Setup")
                }
            }
        }

        AnimatedVisibility(visible = showSetupForm || !remoteState.isConnected) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tunnel presets",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = hostUrl.contains(".ts.net"),
                            onClick = {
                                hostUrl = "https://workstation.tailnet.ts.net:8443"
                                label = "Tailscale Mac/PC"
                                allowInsecureLan = false
                            },
                            label = { Text("Tailscale HTTPS") }
                        )
                        FilterChip(
                            selected = hostUrl.contains("trycloudflare"),
                            onClick = {
                                hostUrl = "https://my-machine.trycloudflare.com"
                                label = "Cloudflare Tunnel"
                                allowInsecureLan = false
                            },
                            label = { Text("Cloudflare Tunnel") }
                        )
                        FilterChip(
                            selected = hostUrl.startsWith("http://100.") || hostUrl.startsWith("http://192.168."),
                            onClick = {
                                hostUrl = "http://100.64.0.10:8443"
                                label = "Private Tailnet / LAN"
                                allowInsecureLan = true
                            },
                            label = { Text("Private LAN / Tailnet") }
                        )
                    }

                    OutlinedTextField(
                        value = hostUrl,
                        onValueChange = { hostUrl = it },
                        label = { Text("Remote Bridge URL") },
                        placeholder = { Text("https://my-pc.tailnet.ts.net:8443") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        isError = hostUrl.isNotBlank() && !validation.isValid,
                        supportingText = { Text(validation.message) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_host_url_input")
                    )

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Workstation Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bearerToken,
                        onValueChange = { bearerToken = it },
                        label = {
                            Text(
                                if (remoteState.config.hasToken) {
                                    "Pairing Token (saved in Keystore — leave blank to keep)"
                                } else {
                                    "Encrypted Pairing Token"
                                }
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle token visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_token_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow private LAN / Tailnet HTTP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Still blocks unencrypted public internet HTTP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = allowInsecureLan,
                            onCheckedChange = { allowInsecureLan = it },
                            modifier = Modifier.testTag("remote_allow_lan_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onConnect(
                                    hostUrl,
                                    label,
                                    allowInsecureLan,
                                    bearerToken.trim().ifBlank { null },
                                    false
                                )
                            },
                            enabled = validation.isValid && !remoteState.isConnecting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("remote_connect_button")
                        ) {
                            if (remoteState.isConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(stringResource(R.string.remote_connect))
                            }
                        }
                        if (remoteState.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("remote_disconnect_button")
                            ) {
                                Text(stringResource(R.string.remote_disconnect))
                            }
                        }
                    }
                }
            }
        }

        // Live Screen Viewport
        if (remoteState.isConnected || remoteState.screenBitmap != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0A0C12),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("remote_screen_viewport")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (remoteState.isConnected) workspaceColors.success else workspaceColors.warning)
                            )
                            Text(
                                text = "Live Screen (tap = click, long-press = right-click)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onRefreshScreen,
                            modifier = Modifier.testTag("remote_refresh_screen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh remote screen",
                                tint = Color.White
                            )
                        }
                    }

                    val bmp = remoteState.screenBitmap
                    if (bmp != null) {
                        val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                            .coerceIn(0.6f, 2.2f)
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Remote workstation screen",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .pointerInput(remoteState.isConnected) {
                                    detectTapGestures(
                                        onTap = { pos ->
                                            val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            onSendPointer("click", nx, ny)
                                        },
                                        onLongPress = { pos ->
                                            val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            onSendPointer("right_click", nx, ny)
                                        },
                                        onDoubleTap = { pos ->
                                            val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            onSendPointer("double_click", nx, ny)
                                        }
                                    )
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Connected — waiting for /screen PNG/JPEG frame…",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            // Mobile Control Deck (Keys + Type-to-PC + Remote Shell)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Escape" to "Esc", "Tab" to "Tab", "Ctrl+C" to "Ctrl+C", "Return" to "Enter", "Up" to "Up", "Down" to "Down")
                    .forEach { (keyCode, display) ->
                        OutlinedButton(
                            onClick = { onSendKeyOrText(keyCode, null) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("remote_key_${display.lowercase()}")
                        ) {
                            Text(display, style = MonoSmallStyle)
                        }
                    }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("Send keyboard text to PC") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val txt = textInput
                        if (txt.isNotEmpty()) {
                            onSendKeyOrText(null, txt)
                            textInput = ""
                        }
                    },
                    enabled = textInput.isNotEmpty(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("remote_send_text_button")
                ) {
                    Text("Type")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showRemoteShell = !showRemoteShell },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (showRemoteShell) "Hide Remote Shell" else "Remote Shell (/shell)")
                }
            }

            AnimatedVisibility(visible = showRemoteShell) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = shellInput,
                            onValueChange = { shellInput = it },
                            label = { Text("Remote command") },
                            placeholder = { Text("opencode status || ls -la") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_shell_input")
                        )
                        Button(
                            onClick = {
                                val cmd = shellInput.trim()
                                if (cmd.isNotEmpty()) {
                                    onRunRemoteShell(cmd)
                                }
                            },
                            enabled = shellInput.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("remote_shell_run_button")
                        ) {
                            Text("Run")
                        }
                    }

                    if (remoteState.remoteShellHistory.isNotEmpty()) {
                        val renderedOutput = remember(remoteState.remoteShellHistory) {
                            remoteState.remoteShellHistory.takeLast(6).joinToString("\n\n") { entry ->
                                "$ ${entry.command}\n${entry.output}"
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = renderedOutput,
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
