package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotMemory
import androidx.compose.material.icons.outlined.DeleteOutline
import com.example.domain.model.AgentProfileConfig
import com.example.domain.model.BotThread
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.ToolApprovalPolicy
import com.example.domain.model.resolveAgentProfile
import com.example.domain.model.resolveBotSection
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import com.example.ui.components.AnimatedBotPreview
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup

@Composable
fun BotProfileSheet(
    thread: BotThread,
    memories: List<BotMemory>,
    availableBots: List<BotThread> = emptyList(),
    customSections: Set<String> = emptySet(),
    computerStatusLabel: String,
    isComputerActive: Boolean,
    notificationsEnabled: Boolean,
    onOpenComputer: (DesktopApp, Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onMoveToSection: (String) -> Unit = {},
    endpoints: List<com.example.domain.model.EndpointConfig> = emptyList(),
    activeEngineLabel: String = "",
    inheritedEndpointLabel: String = "Global default",
    onAssignEndpoint: (String?) -> Unit = {},
    onUpdateProfile: (
        String,
        String,
        BotAvatarShape,
        Long,
        String,
        BotAvatarStyle,
        CodingAgentKind,
        String?,
        ToolApprovalPolicy,
        List<String>?
    ) -> Unit,
    onOpenCrewOverview: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearThread: () -> Unit,
    onDismiss: () -> Unit,
    agentProfiles: Map<CodingAgentKind, AgentProfileConfig> = emptyMap(),
    onUploadAvatarPhoto: (Uri) -> Unit = {},
    onRemoveAvatarPhoto: () -> Unit = {},
    onOpenAgentProfiles: (CodingAgentKind) -> Unit = {}
) {
    val context = LocalContext.current
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) onUploadAvatarPhoto(uri)
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showMoveSectionDialog by remember { mutableStateOf(false) }
    var showEndpointPickerDialog by remember { mutableStateOf(false) }
    val resolvedSection = remember(thread, customSections) {
        resolveBotSection(thread, customSections)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        WithSafeTextToolbar {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("bot_profile_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top Action Bar (Close left, Share + Overflow pill right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.testTag("profile_close_button")
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Box {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val shareText = buildString {
                                                appendLine("${thread.title} (${thread.roleLabel})")
                                                appendLine("Memories: ${memories.size}")
                                                append(thread.systemInstruction.take(280))
                                            }
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            context.startActivity(
                                                Intent.createChooser(intent, thread.title)
                                            )
                                        },
                                        modifier = Modifier.testTag("profile_share_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = stringResource(R.string.cd_share_bot),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("profile_overflow_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MoreHoriz,
                                            contentDescription = stringResource(R.string.cd_bot_options),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Team Bots") },
                                    leadingIcon = { Icon(Icons.Outlined.GridView, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onDismiss()
                                        onOpenCrewOverview()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onDismiss()
                                        onOpenSettings()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Clear chat history",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onClearThread()
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Animated Interactive Bot Hero Avatar
                    AnimatedBotPreview(
                        shape = thread.avatarShape,
                        accentHex = thread.accentHex,
                        triggerKey = thread.id.hashCode() + thread.avatarShape.ordinal + thread.avatarStyle.ordinal,
                        size = 114.dp,
                        style = thread.avatarStyle,
                        showAmbientGlow = thread.avatarStyle == BotAvatarStyle.PLUSH,
                        interactive = true,
                        isThinking = isComputerActive,
                        customAvatarPath = thread.customAvatarPath
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = thread.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showEditDialog = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.testTag("profile_edit_button")
                        ) {
                            Text(
                                text = stringResource(R.string.profile_edit),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.testTag("profile_upload_photo_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = "Upload avatar photo",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (thread.customAvatarPath.isNullOrBlank()) "Photo" else "Change",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    if (!thread.customAvatarPath.isNullOrBlank()) {
                        TextButton(
                            onClick = onRemoveAvatarPhoto,
                            modifier = Modifier.testTag("profile_remove_photo_button")
                        ) {
                            Text(
                                text = "Use Mascot Avatar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Primary Group: Library + Scripts + Computer
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            ProfileRowItem(
                                icon = Icons.Outlined.Folder,
                                label = stringResource(R.string.profile_library),
                                trailingValue = null,
                                onClick = {
                                    onDismiss()
                                    onOpenComputer(DesktopApp.FILES, false)
                                },
                                modifier = Modifier.testTag("profile_row_library")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Code,
                                label = "Scripts",
                                trailingValue = "Python & Bash",
                                onClick = {
                                    onDismiss()
                                    onOpenComputer(DesktopApp.SCRIPT_CONSOLE, false)
                                },
                                modifier = Modifier.testTag("profile_row_scripts")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Computer,
                                label = stringResource(R.string.profile_computer),
                                trailingValue = computerStatusLabel,
                                trailingAccent = if (isComputerActive) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                onClick = {
                                    onDismiss()
                                    onOpenComputer(DesktopApp.TERMINAL, true)
                                },
                                modifier = Modifier.testTag("profile_row_computer")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Section Title
                    Text(
                        text = stringResource(R.string.profile_configure_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, bottom = 8.dp)
                    )

                    // Secondary Group: Memories + Skills + Section + Notifications
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            ProfileRowItem(
                                icon = Icons.Outlined.Memory,
                                label = stringResource(R.string.profile_memories),
                                trailingValue = "${memories.size} active",
                                onClick = {
                                    onDismiss()
                                    onOpenComputer(DesktopApp.MEMORY, false)
                                },
                                modifier = Modifier.testTag("profile_row_memories")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Extension,
                                label = stringResource(R.string.profile_skills),
                                trailingValue = thread.roleLabel,
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("profile_row_skills")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                                label = stringResource(R.string.profile_section),
                                trailingValue = resolvedSection,
                                onClick = { showMoveSectionDialog = true },
                                modifier = Modifier.testTag("profile_row_section")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Settings,
                                label = "AI Endpoint Profile",
                                trailingValue = activeEngineLabel.ifBlank {
                                    if (thread.assignedEndpointId != null) "Override" else inheritedEndpointLabel
                                },
                                onClick = { showEndpointPickerDialog = true },
                                modifier = Modifier.testTag("profile_row_endpoint")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Code,
                                label = "Agent Runtime",
                                trailingValue = resolveAgentProfile(thread.agentKind, agentProfiles).displayName,
                                onClick = {
                                    onDismiss()
                                    onOpenAgentProfiles(thread.agentKind)
                                },
                                modifier = Modifier.testTag("profile_row_agent_kind")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Folder,
                                label = "Workspace Folder",
                                trailingValue = "bots/${thread.effectiveWorkspaceSlug}",
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("profile_row_workspace")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ProfileRowItem(
                                icon = Icons.Outlined.Description,
                                label = "Tool Approvals",
                                trailingValue = thread.approvalPolicy.displayLabel,
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("profile_row_approval_policy")
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleNotifications(!notificationsEnabled) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                                Text(
                                    text = stringResource(R.string.profile_notifications),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = onToggleNotifications,
                                    modifier = Modifier.testTag("profile_notifications_switch")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
        }
    }

    if (showEditDialog) {
        EditBotProfileDialog(
            thread = thread,
            availableBots = availableBots,
            onSave = { title, role, shape, accent, instruction, style, agentKind, workspaceFolder, approvalPolicy, groupMembers ->
                onUpdateProfile(
                    title,
                    role,
                    shape,
                    accent,
                    instruction,
                    style,
                    agentKind,
                    workspaceFolder,
                    approvalPolicy,
                    groupMembers
                )
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showMoveSectionDialog) {
        MoveBotSectionDialog(
            botTitle = thread.title,
            currentSection = resolvedSection,
            customSections = customSections,
            onSelectSection = onMoveToSection,
            onDismiss = { showMoveSectionDialog = false }
        )
    }

    if (showEndpointPickerDialog) {
        AssignBotEndpointDialog(
            botTitle = thread.title,
            currentEndpointId = thread.assignedEndpointId,
            inheritedLabel = inheritedEndpointLabel,
            endpoints = endpoints,
            onSelectEndpoint = onAssignEndpoint,
            onDismiss = { showEndpointPickerDialog = false }
        )
    }
}

@Composable
private fun ProfileRowItem(
    icon: ImageVector,
    label: String,
    trailingValue: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAccent: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = trailingAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp)
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun EditBotProfileDialog(
    thread: BotThread,
    availableBots: List<BotThread>,
    onSave: (
        String,
        String,
        BotAvatarShape,
        Long,
        String,
        BotAvatarStyle,
        CodingAgentKind,
        String?,
        ToolApprovalPolicy,
        List<String>?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(thread.id) { mutableStateOf(thread.title) }
    var role by remember(thread.id) { mutableStateOf(thread.roleLabel) }
    var instruction by remember(thread.id) { mutableStateOf(thread.systemInstruction) }
    var shape by remember(thread.id) { mutableStateOf(thread.avatarShape) }
    var accent by remember(thread.id) { mutableLongStateOf(thread.accentHex) }
    var avatarStyle by remember(thread.id) { mutableStateOf(thread.avatarStyle) }
    var agentKind by remember(thread.id) { mutableStateOf(thread.agentKind) }
    var workspaceFolder by remember(thread.id) { mutableStateOf(thread.workspaceFolder.orEmpty()) }
    var approvalPolicy by remember(thread.id) { mutableStateOf(thread.approvalPolicy) }
    var groupMembers by remember(thread.id) { mutableStateOf(thread.groupMemberIds) }

    Dialog(onDismissRequest = onDismiss) {
        WithSafeTextToolbar {
        val dialogFocus = LocalFocusManager.current
        val dialogKeyboard = LocalSoftwareKeyboardController.current
        val dialogToolbar = LocalTextToolbar.current
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Edit Bot",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                BotStyleSegmentedControl(
                    selectedStyle = avatarStyle,
                    onSelectStyle = { avatarStyle = it }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SELECTABLE_BOT_SHAPES.forEach { option ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (shape == option) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else Color.Transparent
                                )
                                .clickable { shape = option }
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BotAvatar(
                                shape = option,
                                accentHex = accent,
                                size = 32.dp,
                                style = avatarStyle,
                                showSelectionRing = false,
                                eyeStyleArch = avatarStyle == BotAvatarStyle.FLAT,
                                animated = shape == option
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BOT_COLOR_PALETTE.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { accent = hex }
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (accent == hex) 28.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role / Skill") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("System Instruction") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = workspaceFolder,
                    onValueChange = { workspaceFolder = it },
                    label = { Text("Workspace Folder (under bots/)") },
                    placeholder = { Text(thread.effectiveWorkspaceSlug) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Coding Agent Runtime",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CodingAgentKind.entries.forEach { kind ->
                        FilterChip(
                            selected = agentKind == kind,
                            onClick = { agentKind = kind },
                            label = { Text(kind.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text(
                    text = "Tool Approval Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolApprovalPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = approvalPolicy == policy,
                            onClick = { approvalPolicy = policy },
                            label = { Text(policy.displayLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (thread.isGroup) {
                    val candidates = availableBots.filter { !it.isGroup && it.id != thread.id }
                    Text(
                        text = "Group Members (${groupMembers.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    candidates.forEach { bot ->
                        val checked = bot.id in groupMembers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    groupMembers = if (checked) groupMembers - bot.id else groupMembers + bot.id
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    groupMembers = if (isChecked) groupMembers + bot.id else groupMembers - bot.id
                                }
                            )
                            Text(
                                text = "${bot.title} · ${bot.agentKind.shortBadge}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            dismissWithTextCleanup(dialogFocus, dialogKeyboard, dialogToolbar, onDismiss)
                        }
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            dismissWithTextCleanup(dialogFocus, dialogKeyboard, dialogToolbar) {
                                onSave(
                                    title,
                                    role,
                                    shape,
                                    accent,
                                    instruction,
                                    avatarStyle,
                                    agentKind,
                                    workspaceFolder.trim().ifBlank { null },
                                    approvalPolicy,
                                    if (thread.isGroup) groupMembers else null
                                )
                            }
                        },
                        enabled = title.isNotBlank() && (!thread.isGroup || groupMembers.size >= 2)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
        }
    }
}
