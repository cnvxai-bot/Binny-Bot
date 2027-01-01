package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors

private data class SidebarSectionUiModel(
    val key: String,
    val label: String,
    val hasOverflowMenu: Boolean,
    val isCustom: Boolean,
    val bots: List<BotThread>
)

@Composable
fun WorkspaceSidebar(
    threads: List<BotThread>,
    activeThreadId: String?,
    isSearchVisible: Boolean,
    searchQuery: String,
    customSections: Set<String>,
    expandedSections: Set<String>,
    onSelectThread: (String) -> Unit,
    onOpenCrewOverview: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenComputerTerminal: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenCreateBot: (String?) -> Unit,
    onToggleSectionExpanded: (String) -> Unit,
    onAddCustomSection: (String) -> Unit,
    onDeleteCustomSection: (String) -> Unit,
    onMoveBotToSection: (String, String) -> Unit,
    endpoints: List<EndpointConfig> = emptyList(),
    sectionWorkflows: Map<String, SectionWorkflow> = emptyMap(),
    globalActiveOpenAiId: String? = null,
    globalGeminiTier: GeminiModelTier = GeminiModelTier.HYDROGEN_BALANCED,
    onAssignEndpointToBot: (String, String?) -> Unit = { _, _ -> },
    onUpsertSectionWorkflow: (SectionWorkflow) -> Unit = {},
    onRenameCustomSection: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    thinkingThreadId: String? = null,
    runningThreadIds: Set<String> = emptySet(),
    pendingApprovalThreadIds: Set<String> = emptySet(),
    onOpenCreateGroupChat: () -> Unit = {},
    onOpenUnifiedSearch: () -> Unit = {}
) {
    val workspaceColors = LocalWorkspaceColors.current
    val haptics = rememberWorkspaceHaptics()
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var assignBotsSection by remember { mutableStateOf<String?>(null) }
    var moveTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var endpointTargetBot by remember { mutableStateOf<BotThread?>(null) }
    var editingWorkflow by remember { mutableStateOf<SectionWorkflow?>(null) }

    val orderedThreads = remember(threads) {
        threads.sortedWith(compareByDescending<BotThread> { it.isFeatured }.thenBy { it.sortOrder })
    }
    val featuredBots = remember(orderedThreads) { orderedThreads.take(5) }
    val sections = remember(orderedThreads, customSections) {
        buildSidebarSections(orderedThreads, customSections)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(workspaceColors.sidebarSurface)
    ) {
        // Top Right Action Buttons (Search & +)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularSidebarButton(
                icon = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.cd_toggle_search),
                onClick = onToggleSearch,
                modifier = Modifier.testTag("sidebar_search_button")
            )
            Spacer(modifier = Modifier.width(6.dp))
            var showAddMenu by remember { mutableStateOf(false) }
            Box {
                CircularSidebarButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.cd_add_workspace),
                    onClick = { showAddMenu = true },
                    modifier = Modifier.testTag("sidebar_add_bot_button")
                )

                DropdownMenu(
                    expanded = showAddMenu,
                    onDismissRequest = { showAddMenu = false },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_new_bot),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            showAddMenu = false
                            onOpenCreateBot(null)
                        },
                        modifier = Modifier.testTag("menu_new_bot_item")
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.menu_new_group_chat),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            showAddMenu = false
                            onOpenCreateGroupChat()
                        },
                        modifier = Modifier.testTag("menu_new_group_chat_item")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_browse_team_bots),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            showAddMenu = false
                            onOpenCrewOverview()
                        },
                        modifier = Modifier.testTag("menu_browse_team_bots_item")
                    )
                }
            }
        }

        // Collapsible Search Input + Global Search Action
        AnimatedVisibility(visible = isSearchVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = if (searchQuery.isNotEmpty()) 2.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_bots_placeholder),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sidebar_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("sidebar_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = onOpenUnifiedSearch,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sidebar_unified_search_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "Deep search \"$searchQuery\" in chats & files…"
                            } else {
                                "Global Search (Chats · Files · Logs)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Scrollable Featured 2-Column Avatar Grid + Collapsible Sections
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Featured Bot Avatar Grid (2 + 2 + centered 1 for 5 items)
            if (featuredBots.isNotEmpty()) {
                item(key = "featured_bot_grid", contentType = "featured_grid") {
                    val rows = featuredBots.chunked(2)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        rows.forEachIndexed { rowIdx, rowBots ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (rowBots.size == 1) {
                                    Arrangement.Center
                                } else {
                                    Arrangement.SpaceEvenly
                                },
                                verticalAlignment = Alignment.Top
                            ) {
                                rowBots.forEachIndexed { colIdx, bot ->
                                    val absoluteIdx = rowIdx * 2 + colIdx
                                    val isBotBusy = bot.id == thinkingThreadId || bot.id in runningThreadIds
                                    FeaturedGridBotItem(
                                        thread = bot,
                                        isActive = bot.id == activeThreadId,
                                        isThinking = isBotBusy,
                                        needsApproval = bot.id in pendingApprovalThreadIds,
                                        showStarBadge = absoluteIdx == 0,
                                        onClick = { onSelectThread(bot.id) },
                                        onMoveBot = { moveTargetBot = bot },
                                        onAssignEndpoint = { endpointTargetBot = bot },
                                        modifier = Modifier.width(108.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible Section Accordion Rows
            sections.forEach { section ->
                item(key = "section_${section.key}", contentType = "section_row") {
                    val workflow = sectionWorkflows[section.key]
                    SidebarSectionRow(
                        section = section,
                        workflow = workflow,
                        isExpanded = section.key in expandedSections || searchQuery.isNotBlank(),
                        activeThreadId = activeThreadId,
                        thinkingThreadId = thinkingThreadId,
                        runningThreadIds = runningThreadIds,
                        pendingApprovalThreadIds = pendingApprovalThreadIds,
                        onToggleExpand = {
                            haptics.selectionTick()
                            onToggleSectionExpanded(section.key)
                        },
                        onSelectThread = onSelectThread,
                        onOpenCreateBot = { onOpenCreateBot(section.key) },
                        onAssignBots = { assignBotsSection = section.key },
                        onEditWorkflow = {
                            editingWorkflow = workflow ?: SectionWorkflow(sectionName = section.key)
                        },
                        onMoveBot = { thread -> moveTargetBot = thread },
                        onAssignEndpoint = { thread -> endpointTargetBot = thread },
                        onOpenCrewOverview = onOpenCrewOverview,
                        onDeleteSection = { onDeleteCustomSection(section.key) }
                    )
                }
            }

            // "+ Section" Pill Button
            item(key = "add_section_button", contentType = "add_section_button") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 8.dp)
                ) {
                    Surface(
                        onClick = { showAddSectionDialog = true },
                        shape = CircleShape,
                        color = workspaceColors.controlSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sidebar_add_section_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.section_add_button),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Bottom Profile & Quick-Action Bar
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        SidebarFooterBar(
            onOpenSettings = onOpenSettings,
            onOpenComputerTerminal = onOpenComputerTerminal,
            onOpenNotifications = onOpenNotifications,
            onOpenCrewOverview = onOpenCrewOverview,
            onOpenCreateBot = { onOpenCreateBot(null) }
        )
    }

    if (showAddSectionDialog) {
        AddSectionDialog(
            onConfirm = { name ->
                onAddCustomSection(name)
                showAddSectionDialog = false
            },
            onDismiss = { showAddSectionDialog = false }
        )
    }

    assignBotsSection?.let { secName ->
        AssignBotsToSectionDialog(
            sectionName = secName,
            threads = orderedThreads,
            customSections = customSections,
            onMoveBotToSection = onMoveBotToSection,
            onDismiss = { assignBotsSection = null }
        )
    }

    moveTargetBot?.let { bot ->
        MoveBotSectionDialog(
            botTitle = bot.title,
            currentSection = resolveBotSection(bot, customSections),
            customSections = customSections,
            onSelectSection = { targetSection ->
                onMoveBotToSection(bot.id, targetSection)
            },
            onDismiss = { moveTargetBot = null }
        )
    }

    endpointTargetBot?.let { bot ->
        val inherited = resolveBotEngine(
            thread = bot.copy(assignedEndpointId = null),
            endpoints = endpoints,
            sectionWorkflows = sectionWorkflows,
            customSections = customSections,
            globalActiveOpenAiId = globalActiveOpenAiId,
            globalGeminiTier = globalGeminiTier
        )
        AssignBotEndpointDialog(
            botTitle = bot.title,
            currentEndpointId = bot.assignedEndpointId,
            inheritedLabel = inherited.displayLabel,
            endpoints = endpoints,
            onSelectEndpoint = { epId -> onAssignEndpointToBot(bot.id, epId) },
            onDismiss = { endpointTargetBot = null }
        )
    }

    editingWorkflow?.let { workflow ->
        val isCustom = workflow.sectionName in customSections
        EditSectionWorkflowDialog(
            workflow = workflow,
            isCustomSection = isCustom,
            endpoints = endpoints,
            onSave = { updated, renamedTo ->
                if (renamedTo != null) {
                    onRenameCustomSection(workflow.sectionName, renamedTo)
                }
                onUpsertSectionWorkflow(updated)
            },
            onDismiss = { editingWorkflow = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeaturedGridBotItem(
    thread: BotThread,
    isActive: Boolean,
    isThinking: Boolean,
    needsApproval: Boolean,
    showStarBadge: Boolean,
    onClick: () -> Unit,
    onMoveBot: () -> Unit,
    onAssignEndpoint: () -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    val haptics = rememberWorkspaceHaptics()
    var bounceCount by remember { mutableStateOf(0) }
    var showQuickMenu by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = {
                        haptics.tap()
                        bounceCount++
                        onClick()
                    },
                    onLongClick = {
                        haptics.longPressConfirm()
                        bounceCount++
                        showQuickMenu = true
                    }
                )
                .padding(vertical = 4.dp, horizontal = 4.dp)
                .testTag("bot_item_${thread.id}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(72.dp)
            ) {
                BotAvatar(
                    shape = thread.avatarShape,
                    accentHex = thread.accentHex,
                    size = 68.dp,
                    style = thread.avatarStyle,
                    tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
                    animated = true,
                    isThinking = isThinking,
                    externalReactionTrigger = bounceCount,
                    customAvatarPath = thread.customAvatarPath,
                    onAvatarLongPress = {
                        bounceCount++
                        showQuickMenu = true
                    }
                )
                if (needsApproval) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(workspaceColors.warning)
                            .border(2.dp, workspaceColors.sidebarSurface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Approval needed",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else if (isThinking) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 1.dp, y = (-1).dp)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(workspaceColors.success)
                            .border(2.dp, workspaceColors.sidebarSurface, CircleShape)
                    )
                }
                if (showStarBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-1).dp, y = (-1).dp)
                            .size(23.dp)
                            .clip(CircleShape)
                            .background(workspaceColors.starBadge)
                            .border(2.dp, workspaceColors.sidebarSurface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else if (thread.assignedEndpointId != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-2).dp, y = (-2).dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(2.dp, workspaceColors.sidebarSurface, CircleShape)
                    )
                }
            }
            Text(
                text = thread.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.5.sp
                ),
                color = if (isActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    workspaceColors.endpointText
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (thread.isGroup) {
                    "Group · ${thread.groupMemberIds.size}"
                } else {
                    thread.agentKind.shortBadge
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (isThinking) workspaceColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        BotQuickActionsMenu(
            expanded = showQuickMenu,
            thread = thread,
            onDismiss = { showQuickMenu = false },
            onOpenChat = {
                showQuickMenu = false
                onClick()
            },
            onMoveToSection = {
                showQuickMenu = false
                onMoveBot()
            },
            onAssignEndpoint = {
                showQuickMenu = false
                onAssignEndpoint()
            }
        )
    }
}

@Composable
private fun BotQuickActionsMenu(
    expanded: Boolean,
    thread: BotThread,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onMoveToSection: () -> Unit,
    onAssignEndpoint: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text("Open Chat") },
            onClick = onOpenChat,
            modifier = Modifier.testTag("bot_quick_open_${thread.id}")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = { Text("Move to Section") },
            onClick = onMoveToSection,
            modifier = Modifier.testTag("bot_quick_move_${thread.id}")
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = {
                Text(
                    if (thread.assignedEndpointId != null) {
                        "Assign AI Endpoint (Override)"
                    } else {
                        "Assign AI Endpoint"
                    }
                )
            },
            onClick = onAssignEndpoint,
            modifier = Modifier.testTag("bot_quick_endpoint_${thread.id}")
        )
    }
}

@Composable
private fun SidebarSectionRow(
    section: SidebarSectionUiModel,
    workflow: SectionWorkflow?,
    isExpanded: Boolean,
    activeThreadId: String?,
    thinkingThreadId: String?,
    runningThreadIds: Set<String>,
    pendingApprovalThreadIds: Set<String>,
    onToggleExpand: () -> Unit,
    onSelectThread: (String) -> Unit,
    onOpenCreateBot: () -> Unit,
    onAssignBots: () -> Unit,
    onEditWorkflow: () -> Unit,
    onMoveBot: (BotThread) -> Unit,
    onAssignEndpoint: (BotThread) -> Unit,
    onOpenCrewOverview: () -> Unit,
    onDeleteSection: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val chevronTarget = if (isExpanded) 180f else 0f
    val chevronRotation by animateFloatAsState(
        targetValue = chevronTarget,
        label = "section_chevron_rotation"
    )
    val effectiveRotation = if (reducedMotion) chevronTarget else chevronRotation
    val hasConfiguredWorkflow = workflow != null && (
        workflow.description.isNotBlank() ||
            workflow.workflowInstruction.isNotBlank() ||
            !workflow.defaultEndpointId.isNullOrBlank()
        )
    var showMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleExpand)
                .padding(start = 2.dp, end = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = section.label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp
                    ),
                    color = if (isExpanded) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasConfiguredWorkflow) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                if (section.bots.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = section.bots.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(effectiveRotation)
                )
            }

            if (section.hasOverflowMenu) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("section_menu_${section.key}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_section_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AccountTree,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = { Text("Workflow & Routing") },
                            onClick = {
                                showMenu = false
                                onEditWorkflow()
                            },
                            modifier = Modifier.testTag("section_workflow_${section.key}")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.section_assign_bots)) },
                            onClick = {
                                showMenu = false
                                onAssignBots()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_new_bot)) },
                            onClick = {
                                showMenu = false
                                onOpenCreateBot()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_browse_team_bots)) },
                            onClick = {
                                showMenu = false
                                onOpenCrewOverview()
                            }
                        )
                        if (section.isCustom) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.section_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onDeleteSection()
                                }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val wfDescription = workflow?.description
                if (hasConfiguredWorkflow && !wfDescription.isNullOrBlank()) {
                    Text(
                        text = wfDescription,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (section.bots.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onAssignBots)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.section_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.section_assign_short),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    section.bots.forEach { thread ->
                        CompactSectionBotRow(
                            thread = thread,
                            isActive = thread.id == activeThreadId,
                            isThinking = thread.id == thinkingThreadId || thread.id in runningThreadIds,
                            needsApproval = thread.id in pendingApprovalThreadIds,
                            onClick = { onSelectThread(thread.id) },
                            onMoveClick = { onMoveBot(thread) },
                            onAssignEndpoint = { onAssignEndpoint(thread) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSectionBotRow(
    thread: BotThread,
    isActive: Boolean,
    isThinking: Boolean,
    needsApproval: Boolean,
    onClick: () -> Unit,
    onMoveClick: () -> Unit,
    onAssignEndpoint: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    val haptics = rememberWorkspaceHaptics()
    val shape = RoundedCornerShape(12.dp)
    var bounceCount by remember { mutableStateOf(0) }
    var showQuickMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    if (isActive) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
                )
                .then(
                    if (isActive) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = {
                        haptics.tap()
                        bounceCount++
                        onClick()
                    },
                    onLongClick = {
                        haptics.longPressConfirm()
                        bounceCount++
                        showQuickMenu = true
                    }
                )
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                .testTag("section_bot_item_${thread.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                BotAvatar(
                    shape = thread.avatarShape,
                    accentHex = thread.accentHex,
                    size = 26.dp,
                    style = thread.avatarStyle,
                    tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
                    animated = isThinking,
                    isThinking = isThinking,
                    externalReactionTrigger = bounceCount,
                    customAvatarPath = thread.customAvatarPath,
                    onAvatarLongPress = {
                        bounceCount++
                        showQuickMenu = true
                    }
                )
                if (thread.assignedEndpointId != null) {
                    Box(
                        modifier = Modifier
                            .offset(x = 2.dp, y = 2.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(1.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (thread.isGroup) {
                        "Group · ${thread.groupMemberIds.size} bots"
                    } else {
                        "${thread.agentKind.shortBadge} · bots/${thread.effectiveWorkspaceSlug}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (needsApproval) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = "Approval needed",
                    tint = workspaceColors.warning,
                    modifier = Modifier.size(15.dp)
                )
            } else if (isThinking) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(workspaceColors.success)
                )
            } else {
                Text(
                    text = thread.timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            IconButton(
                onClick = { showQuickMenu = true },
                modifier = Modifier.testTag("move_bot_section_button_${thread.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = stringResource(R.string.cd_move_bot_section),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        BotQuickActionsMenu(
            expanded = showQuickMenu,
            thread = thread,
            onDismiss = { showQuickMenu = false },
            onOpenChat = {
                showQuickMenu = false
                onClick()
            },
            onMoveToSection = {
                showQuickMenu = false
                onMoveClick()
            },
            onAssignEndpoint = {
                showQuickMenu = false
                onAssignEndpoint()
            }
        )
    }
}

@Composable
private fun SidebarFooterBar(
    onOpenSettings: () -> Unit,
    onOpenComputerTerminal: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenCrewOverview: () -> Unit,
    onOpenCreateBot: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("sidebar_profile_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.sidebar_profile_initial),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = workspaceColors.endpointText
                )
            }
            Text(
                text = stringResource(R.string.sidebar_profile_name),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Surface(
            shape = CircleShape,
            color = workspaceColors.controlSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                FooterMiniBadge(
                    label = "G",
                    backgroundColor = workspaceColors.badgeGreen,
                    contentDescription = stringResource(R.string.cd_footer_terminal),
                    onClick = onOpenComputerTerminal,
                    testTag = "sidebar_footer_terminal_badge"
                )
                FooterMiniBadge(
                    label = "31",
                    backgroundColor = workspaceColors.badgeBlue,
                    contentDescription = stringResource(R.string.cd_footer_activity),
                    onClick = onOpenNotifications,
                    testTag = "sidebar_footer_activity_badge"
                )
                FooterMiniBadge(
                    label = "N",
                    backgroundColor = workspaceColors.badgeDark,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    contentDescription = stringResource(R.string.cd_footer_crew),
                    onClick = onOpenCrewOverview,
                    testTag = "sidebar_footer_crew_badge"
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenCreateBot)
                        .testTag("sidebar_footer_add_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_add_workspace),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FooterMiniBadge(
    label: String,
    backgroundColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    borderColor: Color? = null
) {
    val badgeShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(badgeShape)
            .background(backgroundColor)
            .then(
                if (borderColor != null) {
                    Modifier.border(1.dp, borderColor, badgeShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClickLabel = contentDescription, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (label.length > 1) 10.sp else 11.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CircularSidebarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    IconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(workspaceColors.controlSurface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddSectionDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var sectionName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = stringResource(R.string.section_add_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            WithSafeTextToolbar {
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.section_add_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_section_input")
                )
            }
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            Button(
                onClick = {
                    dismissWithTextCleanup(focus, keyboard, toolbar) {
                        onConfirm(sectionName)
                    }
                },
                enabled = sectionName.isNotBlank(),
                modifier = Modifier.testTag("add_section_confirm_button")
            ) {
                Text(stringResource(R.string.section_add_confirm))
            }
        },
        dismissButton = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            TextButton(
                onClick = {
                    dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
                }
            ) {
                Text(stringResource(R.string.cd_cancel))
            }
        }
    )
}

private fun buildSidebarSections(
    threads: List<BotThread>,
    customSections: Set<String>
): List<SidebarSectionUiModel> {
    val buckets = linkedMapOf<String, MutableList<BotThread>>()
    WorkspaceSections.BUILT_IN.forEach { buckets[it] = mutableListOf() }
    customSections.sorted().forEach { buckets[it] = mutableListOf() }
    buckets[WorkspaceSections.UNASSIGNED] = mutableListOf()

    threads.forEach { thread ->
        val resolved = resolveBotSection(thread, customSections)
        buckets.getOrPut(resolved) { mutableListOf() }.add(thread)
    }

    val result = mutableListOf<SidebarSectionUiModel>()
    WorkspaceSections.BUILT_IN.forEach { sec ->
        result.add(
            SidebarSectionUiModel(
                key = sec,
                label = sec,
                hasOverflowMenu = true,
                isCustom = false,
                bots = buckets[sec].orEmpty()
            )
        )
    }

    customSections.sorted().forEach { name ->
        result.add(
            SidebarSectionUiModel(
                key = name,
                label = name,
                hasOverflowMenu = true,
                isCustom = true,
                bots = buckets[name].orEmpty()
            )
        )
    }

    result.add(
        SidebarSectionUiModel(
            key = WorkspaceSections.UNASSIGNED,
            label = WorkspaceSections.UNASSIGNED,
            hasOverflowMenu = false,
            isCustom = false,
            bots = buckets[WorkspaceSections.UNASSIGNED].orEmpty()
        )
    )

    return result
}
