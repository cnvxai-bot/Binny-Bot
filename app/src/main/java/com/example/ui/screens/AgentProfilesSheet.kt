package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.AGENT_PROFILE_COLOR_PALETTE
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.resolveAgentProfile
import com.example.ui.components.AnimatedBotPreview
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodingAgentProfilesSheet(
    agentProfiles: Map<CodingAgentKind, AgentProfileConfig>,
    threads: List<BotThread>,
    onSaveProfile: (AgentProfileConfig, applyToMatchingBots: Boolean) -> Unit,
    onResetProfile: (CodingAgentKind) -> Unit,
    onApplyProfileToBots: (CodingAgentKind) -> Unit,
    onImportAvatarPhoto: (CodingAgentKind, Uri, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    initialEditKind: CodingAgentKind? = null
) {
    val haptics = rememberWorkspaceHaptics()
    var editingKind by remember { mutableStateOf(initialEditKind) }
    var showOtherAgents by remember { mutableStateOf(false) }

    val botCountsByKind = remember(threads) {
        threads.filter { !it.isGroup }.groupingBy { it.agentKind }.eachCount()
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("agent_profiles_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Coding Agent Profiles",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Customize avatars, names, prompts & defaults",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("agent_profiles_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close agent profiles"
                    )
                }
            }

            // Primary featured agents: OpenCode, Claude Code, Grok Build
            Text(
                text = "Featured Coding Agents",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            CodingAgentKind.PRIMARY_CODING_AGENTS.forEach { kind ->
                val profile = resolveAgentProfile(kind, agentProfiles)
                val isCustomized = kind in agentProfiles
                val botCount = botCountsByKind[kind] ?: 0
                AgentProfileCard(
                    profile = profile,
                    isCustomized = isCustomized,
                    botCount = botCount,
                    onEdit = {
                        haptics.tap()
                        editingKind = kind
                    },
                    onApplyToBots = {
                        haptics.selectionTick()
                        onApplyProfileToBots(kind)
                    }
                )
            }

            // Expandable additional runtimes
            val otherAgents = remember {
                CodingAgentKind.entries.filter { it !in CodingAgentKind.PRIMARY_CODING_AGENTS }
            }
            Surface(
                onClick = {
                    haptics.selectionTick()
                    showOtherAgents = !showOtherAgents
                },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_profiles_toggle_more")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Other Runtimes (${otherAgents.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = if (showOtherAgents) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (showOtherAgents) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = showOtherAgents) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    otherAgents.forEach { kind ->
                        val profile = resolveAgentProfile(kind, agentProfiles)
                        val isCustomized = kind in agentProfiles
                        val botCount = botCountsByKind[kind] ?: 0
                        AgentProfileCard(
                            profile = profile,
                            isCustomized = isCustomized,
                            botCount = botCount,
                            onEdit = {
                                haptics.tap()
                                editingKind = kind
                            },
                            onApplyToBots = {
                                haptics.selectionTick()
                                onApplyProfileToBots(kind)
                            }
                        )
                    }
                }
            }
        }
    }

    editingKind?.let { kind ->
        val current = resolveAgentProfile(kind, agentProfiles)
        val matchingBots = botCountsByKind[kind] ?: 0
        EditAgentProfileDialog(
            profile = current,
            isCustomized = kind in agentProfiles,
            matchingBotCount = matchingBots,
            onImportPhoto = { uri, onSaved ->
                onImportAvatarPhoto(kind, uri, onSaved)
            },
            onSave = { updated, applyToBots ->
                onSaveProfile(updated, applyToBots)
                editingKind = null
            },
            onReset = {
                onResetProfile(kind)
                editingKind = null
            },
            onDismiss = { editingKind = null }
        )
    }
}

@Composable
private fun AgentProfileCard(
    profile: AgentProfileConfig,
    isCustomized: Boolean,
    botCount: Int,
    onEdit: () -> Unit,
    onApplyToBots: () -> Unit
) {
    val accentColor = Color(profile.accentHex)
    val styleBadge = when {
        !profile.customAvatarPath.isNullOrBlank() -> "Photo"
        profile.avatarStyle == BotAvatarStyle.PLUSH -> "Plush"
        else -> "Flat"
    }

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isCustomized) accentColor.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_profile_card_${profile.kind.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BotAvatar(
                    shape = profile.avatarShape,
                    accentHex = profile.accentHex,
                    size = 50.dp,
                    style = profile.avatarStyle,
                    showAmbientGlow = profile.avatarStyle == BotAvatarStyle.PLUSH,
                    tiltInPicker = profile.avatarStyle == BotAvatarStyle.FLAT,
                    animated = true,
                    customAvatarPath = profile.customAvatarPath
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isCustomized) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accentColor.copy(alpha = 0.18f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = accentColor
                                )
                            }
                        }
                    }
                    Text(
                        text = profile.roleLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = "$styleBadge · ${profile.defaultModel}",
                            style = MonoCodeStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (botCount > 0) "$botCount active bot${if (botCount == 1) "" else "s"}" else "Default template",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (botCount > 0) {
                        TextButton(
                            onClick = onApplyToBots,
                            modifier = Modifier.testTag("agent_profile_apply_${profile.kind.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Apply", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("agent_profile_edit_${profile.kind.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Customize", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun EditAgentProfileDialog(
    profile: AgentProfileConfig,
    isCustomized: Boolean,
    matchingBotCount: Int,
    onImportPhoto: (Uri, onSaved: (String) -> Unit) -> Unit,
    onSave: (AgentProfileConfig, applyToMatchingBots: Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember(profile.kind) { mutableStateOf(profile.displayName) }
    var roleLabel by remember(profile.kind) { mutableStateOf(profile.roleLabel) }
    var systemPrompt by remember(profile.kind) { mutableStateOf(profile.systemPrompt) }
    var defaultModel by remember(profile.kind) { mutableStateOf(profile.defaultModel) }
    var defaultBaseUrl by remember(profile.kind) { mutableStateOf(profile.defaultBaseUrl) }
    var shape by remember(profile.kind) { mutableStateOf(profile.avatarShape) }
    var style by remember(profile.kind) { mutableStateOf(profile.avatarStyle) }
    var accentHex by remember(profile.kind) { mutableLongStateOf(profile.accentHex) }
    var customAvatarPath by remember(profile.kind) { mutableStateOf(profile.customAvatarPath) }
    var applyToMatching by remember(profile.kind) { mutableStateOf(matchingBotCount > 0) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportPhoto(uri) { savedPath ->
                customAvatarPath = savedPath
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WithSafeTextToolbar {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current

            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 24.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .testTag("edit_agent_profile_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Customize ${profile.kind.displayName}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = profile.kind.protocolHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    }

                    // Live Avatar Hero Preview + Photo Picker Actions
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedBotPreview(
                            shape = shape,
                            accentHex = accentHex,
                            triggerKey = shape.ordinal * 31 + style.ordinal + (accentHex.hashCode()),
                            size = 104.dp,
                            style = style,
                            showAmbientGlow = style == BotAvatarStyle.PLUSH,
                            interactive = true,
                            customAvatarPath = customAvatarPath
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("agent_profile_upload_photo")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (customAvatarPath.isNullOrBlank()) "Upload Photo" else "Change Photo",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (!customAvatarPath.isNullOrBlank()) {
                                TextButton(
                                    onClick = { customAvatarPath = null },
                                    modifier = Modifier.testTag("agent_profile_remove_photo")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Use Mascot",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    // Plush vs Flat style segmented toggle
                    BotStyleSegmentedControl(
                        selectedStyle = style,
                        onSelectStyle = { style = it }
                    )

                    // Mascot Shape picker
                    Text(
                        text = "Avatar Shape",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SELECTABLE_BOT_SHAPES.forEach { option ->
                            val selected = shape == option
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = if (selected) 1.5.dp else 0.dp,
                                        color = if (selected) Color(accentHex) else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { shape = option }
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BotAvatar(
                                    shape = option,
                                    accentHex = accentHex,
                                    size = 32.dp,
                                    style = style,
                                    eyeStyleArch = style == BotAvatarStyle.FLAT,
                                    animated = selected
                                )
                            }
                        }
                    }

                    // Accent color palette
                    Text(
                        text = "Signature Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AGENT_PROFILE_COLOR_PALETTE.forEach { hex ->
                            val selected = accentHex == hex
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { accentHex = hex }
                                    .padding(5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 30.dp else 24.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected color",
                                            tint = if (hex == 0xFFFFFFFFL || hex == 0xFFFFC800L) Color.Black else Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Profile metadata fields
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_profile_name_input")
                    )
                    OutlinedTextField(
                        value = roleLabel,
                        onValueChange = { roleLabel = it },
                        label = { Text("Role / Specialty") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_profile_role_input")
                    )
                    OutlinedTextField(
                        value = defaultModel,
                        onValueChange = { defaultModel = it },
                        label = { Text("Default Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = defaultBaseUrl,
                        onValueChange = { defaultBaseUrl = it },
                        label = { Text("Default Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it },
                        label = { Text("System Prompt / Coding Persona") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (matchingBotCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { applyToMatching = !applyToMatching }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update existing bots ($matchingBotCount)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = "Sync avatar, color, role & prompt to bots using ${profile.kind.shortBadge}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = applyToMatching,
                                onCheckedChange = { applyToMatching = it }
                            )
                        }
                    }

                    // Bottom actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (isCustomized) {
                            TextButton(
                                onClick = {
                                    dismissWithTextCleanup(focus, keyboard, toolbar, onReset)
                                },
                                modifier = Modifier.testTag("agent_profile_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                                }
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                                        onSave(
                                            profile.copy(
                                                displayName = displayName.trim().ifBlank { profile.kind.displayName },
                                                roleLabel = roleLabel.trim().ifBlank { profile.kind.defaultProfile().roleLabel },
                                                systemPrompt = systemPrompt.trim(),
                                                avatarShape = shape,
                                                avatarStyle = style,
                                                accentHex = accentHex,
                                                customAvatarPath = customAvatarPath,
                                                defaultModel = defaultModel.trim().ifBlank { profile.kind.suggestedModel },
                                                defaultBaseUrl = defaultBaseUrl.trim().ifBlank { profile.kind.suggestedBaseUrl }
                                            ),
                                            applyToMatching
                                        )
                                    }
                                },
                                enabled = displayName.isNotBlank(),
                                modifier = Modifier.testTag("agent_profile_save_button")
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact showcase card displayed inside Settings → Profiles so users can inspect
 * and jump straight into customizing OpenCode, Claude Code, and Grok Build avatars.
 */
@Composable
fun CodingAgentAvatarsCard(
    agentProfiles: Map<CodingAgentKind, AgentProfileConfig>,
    onOpenAgentProfile: (CodingAgentKind) -> Unit,
    onManageAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Coding Agent Avatars",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap an agent to customize its avatar, photo, name & prompt",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onManageAll,
                    modifier = Modifier.testTag("settings_manage_agent_profiles_button")
                ) {
                    Text("Manage")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CodingAgentKind.PRIMARY_CODING_AGENTS.forEach { kind ->
                    val profile = resolveAgentProfile(kind, agentProfiles)
                    val accent = Color(profile.accentHex)
                    Surface(
                        onClick = { onOpenAgentProfile(kind) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_agent_tile_${kind.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BotAvatar(
                                shape = profile.avatarShape,
                                accentHex = profile.accentHex,
                                size = 44.dp,
                                style = profile.avatarStyle,
                                showAmbientGlow = profile.avatarStyle == BotAvatarStyle.PLUSH,
                                tiltInPicker = profile.avatarStyle == BotAvatarStyle.FLAT,
                                animated = true,
                                customAvatarPath = profile.customAvatarPath
                            )
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (!profile.customAvatarPath.isNullOrBlank()) "Photo" else profile.avatarStyle.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = accent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
