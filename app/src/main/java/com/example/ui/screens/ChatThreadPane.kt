package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageSenderType
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Stop
import com.example.domain.model.ApprovalResolution
import com.example.domain.model.BotMemory
import com.example.domain.model.ChatCollaborationHelper
import com.example.domain.model.CustomSlashTemplate
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.ReportFormat
import com.example.domain.model.SlashCommandAction
import com.example.domain.model.SlashCommandItem
import com.example.domain.model.CodeSnippetPayload
import com.example.ui.components.CodeSnippetInspectorSheet
import com.example.ui.components.MarkdownContentView
import com.example.ui.viewmodel.AiStreamState
import com.example.ui.viewmodel.MessageTransformState

@Composable
fun ChatThreadPane(
    activeThread: BotThread?,
    activeEngineLabel: String,
    activeEndpointDisplayUrl: String,
    activeEndpointIsCustom: Boolean,
    messages: List<ChatMessage>,
    aiState: AiStreamState,
    isTriageRunning: Boolean,
    attachedBitmap: Bitmap?,
    isFocusMode: Boolean,
    isSplitLayout: Boolean,
    onToggleFocusMode: (Boolean) -> Unit,
    onOpenMobileMenu: () -> Unit,
    onOpenBotProfile: () -> Unit,
    onOpenCrewOverview: () -> Unit,
    onOpenComputer: () -> Unit,
    onOpenSpawnedBot: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAttachmentSheet: () -> Unit,
    onClearAttachment: () -> Unit,
    onRunTriage: () -> Unit,
    onClearThread: () -> Unit,
    onSendMessage: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    autoScrollStreaming: Boolean = true,
    messageTransformState: MessageTransformState? = null,
    onEditBotMessage: (Long, String) -> Unit = { _, _ -> },
    onEnhanceBotMessage: (ChatMessage) -> Unit = {},
    onPlanBotMessage: (ChatMessage) -> Unit = {},
    onRegenerateBotMessage: (ChatMessage) -> Unit = {},
    onSaveWorkflowAsSkill: (ChatMessage, String, String) -> Unit = { _, _, _ -> },
    onExplainBotReasoning: (ChatMessage) -> Unit = {},
    availableBots: List<BotThread> = emptyList(),
    onForwardBotMessage: (ChatMessage, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onStopGenerating: () -> Unit = {},
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onSaveSnippetToWorkspace: ((String, String) -> Unit)? = null,
    customSlashTemplates: List<CustomSlashTemplate> = emptyList(),
    botSkills: List<BotMemory> = emptyList(),
    onSaveCustomTemplate: (CustomSlashTemplate) -> Unit = {},
    onDeleteCustomTemplate: (String) -> Unit = {},
    onDeleteBotSkill: (Long) -> Unit = {},
    onExportReport: (ReportFormat) -> Unit = {},
    runningThreadIds: Set<String> = emptySet(),
    pendingApprovals: List<PendingToolApproval> = emptyList(),
    onResolveToolApproval: (String, String, ApprovalResolution) -> Unit = { _, _, _ -> },
    onOpenRunningBots: () -> Unit = {},
    onAskReviewHelp: (ChatMessage?) -> Unit = {}
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var showTemplateManager by remember { mutableStateOf(false) }
    var inspectedSnippet by remember { mutableStateOf<CodeSnippetPayload?>(null) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val haptics = rememberWorkspaceHaptics()
    val otherBots = remember(availableBots, activeThread?.id) {
        availableBots.filter { it.id != activeThread?.id }
    }
    val showJumpToBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 4 && lastVisible < info.totalItemsCount - 2
        }
    }

    val streamingState = (aiState as? AiStreamState.Streaming)
        ?.takeIf { it.threadId == activeThread?.id }
    val streamingText = streamingState?.partialText

    LaunchedEffect(messages.size, reducedMotion) {
        if (messages.isNotEmpty()) {
            val targetIndex = messages.size + if (streamingState != null) 1 else 0
            if (reducedMotion) {
                listState.scrollToItem(targetIndex)
            } else {
                listState.animateScrollToItem(targetIndex)
            }
        }
    }

    LaunchedEffect(streamingText?.length, streamingState?.statusLabel, autoScrollStreaming) {
        if (!autoScrollStreaming || streamingState == null) return@LaunchedEffect
        val totalItems = messages.size + 1
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastVisible >= totalItems - 3) {
            listState.scrollToItem(totalItems)
        }
    }

    val workspaceColors = LocalWorkspaceColors.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var headerBounceCount by remember { mutableStateOf(0) }
    var isComposerFocused by remember { mutableStateOf(false) }
    val isBotThinking = aiState is AiStreamState.Loading || streamingState != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header Bar (matches Screenshot 1 & 2 right pane)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Sidebar Toggle Circle + Avatar + Two-Line Identity (Title + Status/Role · Engine)
            IconButton(
                onClick = {
                    if (isSplitLayout) {
                        onToggleFocusMode(!isFocusMode)
                    } else if (isFocusMode) {
                        onToggleFocusMode(false)
                    } else {
                        onOpenMobileMenu()
                    }
                },
                modifier = Modifier.testTag("header_sidebar_toggle_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(workspaceColors.controlSurface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SidebarToggleIcon(
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        headerBounceCount++
                        onOpenBotProfile()
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("header_active_thread_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeThread != null) {
                    BotAvatar(
                        shape = activeThread.avatarShape,
                        accentHex = activeThread.accentHex,
                        size = 30.dp,
                        style = activeThread.avatarStyle,
                        tiltInPicker = activeThread.avatarStyle == BotAvatarStyle.FLAT,
                        animated = true,
                        isThinking = isBotThinking,
                        externalReactionTrigger = headerBounceCount
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = activeThread?.title ?: "Workspace",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = if (isBotThinking) {
                        "Thinking…"
                    } else {
                        listOfNotNull(
                            activeThread?.roleLabel?.takeIf { it.isNotBlank() },
                            activeEngineLabel.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                    }
                    if (subtitleText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isBotThinking) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color(0xFF3FB950)
                                        }
                                    )
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (isBotThinking) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Concurrent running bots chip
            if (runningThreadIds.isNotEmpty()) {
                Surface(
                    onClick = onOpenRunningBots,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("header_running_bots_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${runningThreadIds.size} running",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Right: Circular Bordered Monitor & Overflow Menu Buttons
            IconButton(
                onClick = onOpenComputer,
                modifier = Modifier.testTag("header_computer_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(workspaceColors.controlSurface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DesktopWindows,
                        contentDescription = stringResource(R.string.cd_open_computer),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("header_more_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(workspaceColors.controlSurface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_more_chat_options),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_bot_profile)) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenBotProfile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_live_computer)) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenComputer()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_settings)) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("header_settings_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_browse_team_bots)) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenCrewOverview()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_ask_review_help)) },
                        enabled = otherBots.any { !it.isGroup },
                        onClick = {
                            showOverflowMenu = false
                            onAskReviewHelp(messages.lastOrNull { it.senderType == MessageSenderType.BOT })
                        },
                        modifier = Modifier.testTag("header_ask_review_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_structured_triage)) },
                        enabled = !isTriageRunning && aiState !is AiStreamState.Loading,
                        onClick = {
                            showOverflowMenu = false
                            onRunTriage()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_manage_templates)) },
                        onClick = {
                            showOverflowMenu = false
                            showTemplateManager = true
                        },
                        modifier = Modifier.testTag("header_manage_templates_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_export_markdown)) },
                        enabled = activeThread != null,
                        onClick = {
                            showOverflowMenu = false
                            onExportReport(ReportFormat.MARKDOWN)
                        },
                        modifier = Modifier.testTag("header_export_md_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_export_json)) },
                        enabled = activeThread != null,
                        onClick = {
                            showOverflowMenu = false
                            onExportReport(ReportFormat.JSON)
                        },
                        modifier = Modifier.testTag("header_export_json_button")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_clear_thread),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onClearThread()
                        }
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
        )

        // Group Chat member strip
        if (activeThread?.isGroup == true) {
            val members = remember(activeThread.groupMemberIds, availableBots) {
                activeThread.groupMemberIds.mapNotNull { id -> availableBots.find { it.id == id } }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("group_members_strip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Groups,
                    contentDescription = "Group chat",
                    tint = Color(activeThread.accentHex),
                    modifier = Modifier.size(16.dp)
                )
                members.forEach { member ->
                    Surface(
                        onClick = { onOpenSpawnedBot(member.id) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, Color(member.accentHex).copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("group_member_chip_${member.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            BotAvatar(
                                shape = member.avatarShape,
                                accentHex = member.accentHex,
                                size = 16.dp,
                                style = member.avatarStyle,
                                animated = false
                            )
                            Text(
                                text = "${member.title} · ${member.agentKind.shortBadge}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (pendingApprovals.isNotEmpty()) {
            PendingApprovalsBanner(
                pendingApprovals = pendingApprovals,
                activeThreadId = activeThread?.id,
                onJumpToThread = onOpenSpawnedBot,
                onResolve = onResolveToolApproval
            )
        }

        // Message Stream Container (Constrained to 768.dp in Focus Mode)
        val contentMaxWidth = if (isFocusMode) 768.dp else 900.dp

        Box(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            if (messages.isEmpty() && aiState is AiStreamState.Idle) {
                EmptyThreadState(
                    thread = activeThread,
                    endpointDisplayUrl = activeEndpointDisplayUrl,
                    isCustomEndpoint = activeEndpointIsCustom,
                    engineLabel = activeEngineLabel,
                    isThinking = isBotThinking,
                    onEndpointClick = onOpenSettings,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    reverseLayout = false
                ) {
                    item(key = "timestamp_header", contentType = "timestamp") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.today_timestamp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { it.senderType.name }
                    ) { msg ->
                        val itemAnimModifier = if (reducedMotion) {
                            Modifier
                        } else {
                            Modifier.animateItem(
                                fadeInSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                fadeOutSpec = tween(durationMillis = 120)
                            )
                        }
                        ChatMessageRow(
                            message = msg,
                            transformState = messageTransformState,
                            availableBots = otherBots,
                            onEditBotMessage = onEditBotMessage,
                            onEnhanceBotMessage = onEnhanceBotMessage,
                            onPlanBotMessage = onPlanBotMessage,
                            onRegenerateBotMessage = onRegenerateBotMessage,
                            onSaveWorkflowAsSkill = onSaveWorkflowAsSkill,
                            onExplainBotReasoning = onExplainBotReasoning,
                            onForwardBotMessage = onForwardBotMessage,
                            onAskReviewHelp = { replyMsg -> onAskReviewHelp(replyMsg) },
                            onResolveToolApproval = onResolveToolApproval,
                            onRunCodeInConsole = onRunCodeInConsole,
                            onInspectCode = { lang, code ->
                                inspectedSnippet = CodeSnippetPayload(languageTag = lang, code = code)
                            },
                            onDetailsClick = onOpenSettings,
                            onOpenSpawnedBot = onOpenSpawnedBot,
                            modifier = itemAnimModifier
                        )
                    }

                    if (aiState is AiStreamState.Loading) {
                        item(key = "ai_loading_indicator", contentType = "streaming") {
                            StreamingStatusBubble(
                                botName = activeThread?.title ?: "Assistant",
                                text = null,
                                statusLabel = null,
                                onRunCodeInConsole = onRunCodeInConsole,
                                onInspectCode = { lang, code ->
                                    inspectedSnippet = CodeSnippetPayload(languageTag = lang, code = code)
                                }
                            )
                        }
                    } else if (streamingState != null) {
                        item(key = "ai_streaming_bubble", contentType = "streaming") {
                            StreamingStatusBubble(
                                botName = activeThread?.title ?: "Assistant",
                                text = streamingText,
                                statusLabel = streamingState.statusLabel,
                                onRunCodeInConsole = onRunCodeInConsole,
                                onInspectCode = { lang, code ->
                                    inspectedSnippet = CodeSnippetPayload(languageTag = lang, code = code)
                                }
                            )
                        }
                    }

                    if (aiState is AiStreamState.Error && aiState.threadId == activeThread?.id) {
                        item(key = "ai_error_banner", contentType = "error") {
                            AiErrorBanner(
                                message = aiState.message,
                                onDismiss = onDismissError
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showJumpToBottom,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = spring(stiffness = Spring.StiffnessMedium)),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Surface(
                        onClick = {
                            haptics.selectionTick()
                            val target = (messages.size + if (streamingState != null) 1 else 0).coerceAtLeast(0)
                            coroutineScope.launch {
                                if (reducedMotion) {
                                    listState.scrollToItem(target)
                                } else {
                                    listState.animateScrollToItem(target)
                                }
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 3.dp,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("jump_to_latest_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = "Jump to latest message",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Latest",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }



        // Attached Image Preview Chip
        if (attachedBitmap != null) {
            Row(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            bitmap = attachedBitmap.asImageBitmap(),
                            contentDescription = "Attached image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Text(
                            text = "Image attached for vision analysis",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = onClearAttachment
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove attached image",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        val activeMentionQuery = remember(inputText) {
            ChatCollaborationHelper.findActiveMentionQuery(inputText)
        }
        val mentionCandidates = remember(activeMentionQuery, availableBots, activeThread?.id) {
            if (activeMentionQuery != null) {
                ChatCollaborationHelper.filterMentionCandidates(
                    query = activeMentionQuery,
                    threads = availableBots,
                    currentThreadId = activeThread?.id
                )
            } else {
                emptyList()
            }
        }
        val activeSlashQuery = remember(inputText) {
            ChatCollaborationHelper.findActiveSlashQuery(inputText)
        }
        val slashMatches = remember(activeSlashQuery, customSlashTemplates, botSkills) {
            if (activeSlashQuery != null) {
                ChatCollaborationHelper.matchSlashCommands(
                    query = activeSlashQuery,
                    customTemplates = customSlashTemplates,
                    botSkills = botSkills
                )
            } else {
                emptyList()
            }
        }
        val handleSelectSlashCommand: (SlashCommandItem) -> Unit = { cmd ->
            haptics.selectionTick()
            when (cmd.action) {
                SlashCommandAction.RUN_TRIAGE -> {
                    inputText = ""
                    onRunTriage()
                }
                SlashCommandAction.OPEN_DESKTOP -> {
                    inputText = ""
                    onOpenComputer()
                }
                SlashCommandAction.CLEAR_THREAD -> {
                    inputText = ""
                    onClearThread()
                }
                SlashCommandAction.INSERT_TEMPLATE -> {
                    inputText = cmd.templatePrompt
                }
            }
        }
        val dispatchComposerSubmit: () -> Unit = {
            val exactAction = ChatCollaborationHelper.findExactSlashCommand(
                rawInput = inputText,
                customTemplates = customSlashTemplates,
                botSkills = botSkills
            )
            if (exactAction != null && exactAction.action != SlashCommandAction.INSERT_TEMPLATE) {
                handleSelectSlashCommand(exactAction)
            } else if (inputText.isNotBlank() || attachedBitmap != null) {
                onSendMessage(inputText)
                inputText = ""
            }
        }

        MentionSuggestionsPopup(
            visible = activeMentionQuery != null,
            candidates = mentionCandidates,
            maxWidth = contentMaxWidth,
            onSelectBot = { bot ->
                haptics.selectionTick()
                inputText = ChatCollaborationHelper.replaceActiveMentionToken(inputText, bot.title)
            }
        )

        SlashCommandsPopup(
            visible = activeSlashQuery != null,
            commands = slashMatches,
            maxWidth = contentMaxWidth,
            onSelectCommand = handleSelectSlashCommand,
            onManageTemplates = {
                haptics.selectionTick()
                showTemplateManager = true
            }
        )

        if (showTemplateManager) {
            SlashTemplateManagerDialog(
                customTemplates = customSlashTemplates,
                botSkills = botSkills,
                onSaveTemplate = onSaveCustomTemplate,
                onDeleteTemplate = onDeleteCustomTemplate,
                onDeleteSkill = onDeleteBotSkill,
                onRunPrompt = { prompt -> inputText = prompt },
                onDismiss = { showTemplateManager = false }
            )
        }

        // Bottom Composer Row: Standalone Circular "+" + Pill Input ("Ask <BotName>") with Slash button & Send arrow
        Row(
            modifier = Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onOpenAttachmentSheet,
                modifier = Modifier.testTag("composer_attach_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(workspaceColors.composerSurface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_attach_context),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            val composerBorderColor by animateColorAsState(
                targetValue = if (isComposerFocused || activeSlashQuery != null) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                },
                animationSpec = if (reducedMotion) tween(0) else tween(180),
                label = "composer_border_color"
            )

            Surface(
                shape = CircleShape,
                color = workspaceColors.composerSurface,
                border = BorderStroke(1.dp, composerBorderColor),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptics.selectionTick()
                            inputText = if (inputText.startsWith("/")) "" else "/"
                        },
                        modifier = Modifier.testTag("composer_slash_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = stringResource(R.string.cd_open_slash_commands),
                            tint = if (activeSlashQuery != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = stringResource(
                                    R.string.composer_ask_placeholder,
                                    activeThread?.title ?: "workspace"
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { dispatchComposerSubmit() }
                            ),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isComposerFocused = it.isFocused }
                                .testTag("composer_text_input")
                        )
                    }

                    val isGenerating = aiState is AiStreamState.Loading || streamingState != null
                    val canSend = (inputText.isNotBlank() || attachedBitmap != null) && !isGenerating
                    val sendBg by animateColorAsState(
                        targetValue = when {
                            isGenerating -> MaterialTheme.colorScheme.errorContainer
                            canSend -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = if (reducedMotion) tween(0) else tween(180),
                        label = "send_button_bg"
                    )
                    val sendScale by animateFloatAsState(
                        targetValue = if (canSend || isGenerating) 1f else 0.92f,
                        animationSpec = if (reducedMotion) {
                            tween(0)
                        } else {
                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                        },
                        label = "send_button_scale"
                    )
                    IconButton(
                        onClick = {
                            if (isGenerating) {
                                haptics.longPressConfirm()
                                onStopGenerating()
                            } else if (canSend) {
                                haptics.tap()
                                dispatchComposerSubmit()
                            }
                        },
                        enabled = isGenerating || canSend,
                        modifier = Modifier.testTag(
                            if (isGenerating) "composer_stop_button" else "composer_send_button"
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer {
                                    scaleX = sendScale
                                    scaleY = sendScale
                                }
                                .clip(CircleShape)
                                .background(sendBg),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isGenerating -> {
                                    Icon(
                                        imageVector = Icons.Outlined.Stop,
                                        contentDescription = stringResource(R.string.cd_stop_generating),
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                isTriageRunning -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Outlined.ArrowUpward,
                                        contentDescription = stringResource(R.string.cd_send_message),
                                        tint = if (canSend) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedSnippet?.let { snippet ->
        CodeSnippetInspectorSheet(
            snippet = snippet,
            onDismiss = { inspectedSnippet = null },
            onSaveToWorkspace = onSaveSnippetToWorkspace,
            onRunInConsole = onRunCodeInConsole,
            onAskBotReverseEngineer = onSendMessage
        )
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    transformState: MessageTransformState?,
    availableBots: List<BotThread>,
    onEditBotMessage: (Long, String) -> Unit,
    onEnhanceBotMessage: (ChatMessage) -> Unit,
    onPlanBotMessage: (ChatMessage) -> Unit,
    onRegenerateBotMessage: (ChatMessage) -> Unit,
    onSaveWorkflowAsSkill: (ChatMessage, String, String) -> Unit,
    onExplainBotReasoning: (ChatMessage) -> Unit,
    onForwardBotMessage: (ChatMessage, String, String, Boolean) -> Unit,
    onAskReviewHelp: (ChatMessage) -> Unit = {},
    onResolveToolApproval: (String, String, ApprovalResolution) -> Unit = { _, _, _ -> },
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null,
    onDetailsClick: () -> Unit,
    onOpenSpawnedBot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    when (message.senderType) {
        MessageSenderType.USER -> {
            val formattedUserContent = remember(message.content, message.isMonospace) {
                val raw = message.content
                val hasFence = raw.contains("```") || raw.contains("~~~") ||
                    raw.contains("'''") || raw.contains("\"\"\"")
                if (message.isMonospace && !hasFence) {
                    "```\n$raw\n```"
                } else {
                    raw
                }
            }
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.widthIn(min = 56.dp, max = 580.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.hasImageAttachment) {
                            Text(
                                text = "[Image Attached]",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        MarkdownContentView(
                            text = formattedUserContent,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            onRunCodeInConsole = onRunCodeInConsole,
                            onInspectCode = onInspectCode,
                            enableFolding = true,
                            startCollapsedIfLong = true
                        )
                    }
                }
            }
        }

        MessageSenderType.BOT -> {
            BotReplyBubble(
                message = message,
                transformState = transformState,
                availableBots = availableBots,
                onEditMessage = onEditBotMessage,
                onEnhanceMessage = onEnhanceBotMessage,
                onPlanMessage = onPlanBotMessage,
                onRegenerateMessage = onRegenerateBotMessage,
                onSaveWorkflowAsSkill = onSaveWorkflowAsSkill,
                onExplainReasoning = onExplainBotReasoning,
                onForwardMessage = onForwardBotMessage,
                onRunCodeInConsole = onRunCodeInConsole,
                onInspectCode = onInspectCode,
                onAskReviewHelp = onAskReviewHelp,
                modifier = modifier
            )
        }

        MessageSenderType.STATUS_CARD, MessageSenderType.ANALYSIS_CARD -> {
            val isAnalysis = message.senderType == MessageSenderType.ANALYSIS_CARD
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isAnalysis) {
                                Icons.Outlined.AutoAwesome
                            } else {
                                Icons.Outlined.WarningAmber
                            },
                            contentDescription = null,
                            tint = if (isAnalysis) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                workspaceColors.warning
                            },
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isAnalysis) {
                                Text(
                                    text = message.senderName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            MarkdownContentView(
                                text = message.content,
                                textColor = MaterialTheme.colorScheme.onSurface,
                                onRunCodeInConsole = onRunCodeInConsole,
                                onInspectCode = onInspectCode,
                                enableFolding = true,
                                startCollapsedIfLong = isAnalysis
                            )
                        }
                    }

                    if (!message.actionLabel.isNullOrBlank()) {
                        Text(
                            text = message.actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onDetailsClick)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("status_card_details_button")
                        )
                    }
                }
            }
        }

        MessageSenderType.TOOL_CARD -> {
            ToolExecutionCard(
                message = message,
                onOpenSpawnedBot = onOpenSpawnedBot,
                onRunCodeInConsole = onRunCodeInConsole,
                onInspectCode = onInspectCode
            )
        }

        MessageSenderType.APPROVAL_CARD -> {
            AnimatedApprovalCard(
                message = message,
                onResolve = onResolveToolApproval,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun ToolExecutionCard(
    message: ChatMessage,
    onOpenSpawnedBot: (String) -> Unit,
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null
) {
    val label = message.senderName.lowercase()
    val icon = when {
        "shell" in label || "command" in label -> Icons.Outlined.Terminal
        "browser" in label || "browse" in label -> Icons.Outlined.Language
        "memory" in label -> Icons.Outlined.Memory
        "spawn" in label -> Icons.Outlined.SmartToy
        "delegat" in label -> Icons.Outlined.Hub
        "helper" in label -> Icons.Outlined.Psychology
        "list" in label || "search" in label -> Icons.Outlined.Folder
        else -> Icons.Outlined.Description
    }
    val spawnedThreadId = message.actionLabel
        ?.takeIf { it.startsWith("OPEN_BOT:") }
        ?.removePrefix("OPEN_BOT:")
        ?.takeIf { it.isNotBlank() }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tool_execution_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color(message.accentHex),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (spawnedThreadId != null) {
                    TextButton(
                        onClick = { onOpenSpawnedBot(spawnedThreadId) },
                        modifier = Modifier.testTag("open_spawned_bot_button")
                    ) {
                        Text(
                            text = "Open Bot",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            if (message.content.isNotBlank()) {
                val formattedToolContent = remember(message.content, message.isMonospace) {
                    val raw = message.content
                    val hasFence = raw.contains("```") || raw.contains("~~~") ||
                        raw.contains("'''") || raw.contains("\"\"\"")
                    if (message.isMonospace && !hasFence) {
                        "```\n$raw\n```"
                    } else {
                        raw
                    }
                }
                MarkdownContentView(
                    text = formattedToolContent,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    onRunCodeInConsole = onRunCodeInConsole,
                    onInspectCode = onInspectCode,
                    enableFolding = true,
                    startCollapsedIfLong = true
                )
            }
        }
    }
}

@Composable
private fun StreamingStatusBubble(
    botName: String,
    text: String?,
    statusLabel: String?,
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.widthIn(max = 620.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = statusLabel ?: if (text.isNullOrEmpty()) "$botName thinking…" else "$botName streaming…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!text.isNullOrEmpty()) {
                MarkdownContentView(
                    text = text,
                    onRunCodeInConsole = onRunCodeInConsole,
                    onInspectCode = onInspectCode,
                    enableFolding = false
                )
            }
        }
    }
}

@Composable
private fun AiErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun EmptyThreadState(
    thread: BotThread?,
    endpointDisplayUrl: String,
    isCustomEndpoint: Boolean,
    engineLabel: String,
    isThinking: Boolean,
    onEndpointClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    val accentColor = thread?.let { Color(it.accentHex) } ?: MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (thread != null) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.22f),
                                accentColor.copy(alpha = 0.05f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                BotAvatar(
                    shape = thread.avatarShape,
                    accentHex = thread.accentHex,
                    size = 96.dp,
                    style = thread.avatarStyle,
                    showAmbientGlow = thread.avatarStyle == BotAvatarStyle.PLUSH,
                    tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
                    animated = true,
                    interactive = true,
                    isThinking = isThinking,
                    modifier = Modifier.testTag("empty_state_hero_avatar")
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = thread?.title ?: "Workspace",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            thread?.roleLabel?.takeIf { it.isNotBlank() }?.let { role ->
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = role,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Surface(
            onClick = onEndpointClick,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("empty_state_endpoint_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCustomEndpoint) MaterialTheme.colorScheme.primary else Color(0xFF3FB950)
                        )
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.empty_endpoint_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = endpointDisplayUrl,
                        style = MonoCodeStyle.copy(fontSize = 12.5.sp),
                        color = workspaceColors.endpointText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCustomEndpoint) {
                            stringResource(R.string.empty_endpoint_custom_hint)
                        } else {
                            stringResource(R.string.empty_endpoint_gemini_hint, engineLabel)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
    }
}

@Composable
private fun SidebarToggleIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.1f
        val inset = strokeWidth / 2f
        val rectW = size.width - strokeWidth
        val rectH = size.height - strokeWidth
        val corner = size.minDimension * 0.22f

        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset + rectH * 0.08f),
            size = Size(rectW, rectH * 0.84f),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeWidth)
        )
        val dividerX = inset + rectW * 0.36f
        drawLine(
            color = tint,
            start = Offset(dividerX, inset + rectH * 0.08f),
            end = Offset(dividerX, inset + rectH * 0.92f),
            strokeWidth = strokeWidth
        )
    }
}
