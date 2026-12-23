package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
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
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotSection
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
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
    modifier: Modifier = Modifier,
    thinkingThreadId: String? = null
) {
    val workspaceColors = LocalWorkspaceColors.current
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var assignBotsSection by remember { mutableStateOf<String?>(null) }
    var moveTargetBot by remember { mutableStateOf<BotThread?>(null) }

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

        // Collapsible Search Input
        AnimatedVisibility(visible = isSearchVisible) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .height(42.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_bots_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                item(key = "featured_bot_grid") {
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
                                    FeaturedGridBotItem(
                                        thread = bot,
                                        isActive = bot.id == activeThreadId,
                                        isThinking = bot.id == thinkingThreadId,
                                        showStarBadge = absoluteIdx == 0,
                                        onClick = { onSelectThread(bot.id) },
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
                item(key = "section_${section.key}") {
                    SidebarSectionRow(
                        section = section,
                        isExpanded = section.key in expandedSections || searchQuery.isNotBlank(),
                        activeThreadId = activeThreadId,
                        thinkingThreadId = thinkingThreadId,
                        onToggleExpand = { onToggleSectionExpanded(section.key) },
                        onSelectThread = onSelectThread,
                        onOpenCreateBot = { onOpenCreateBot(section.key) },
                        onAssignBots = { assignBotsSection = section.key },
                        onMoveBot = { thread -> moveTargetBot = thread },
                        onOpenCrewOverview = onOpenCrewOverview,
                        onDeleteSection = { onDeleteCustomSection(section.key) }
                    )
                }
            }

            // "+ Section" Pill Button
            item(key = "add_section_button") {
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
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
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
}

@Composable
private fun FeaturedGridBotItem(
    thread: BotThread,
    isActive: Boolean,
    isThinking: Boolean,
    showStarBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val workspaceColors = LocalWorkspaceColors.current
    var bounceCount by remember { mutableStateOf(0) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                bounceCount++
                onClick()
            }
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
                externalReactionTrigger = bounceCount
            )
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
    }
}

@Composable
private fun SidebarSectionRow(
    section: SidebarSectionUiModel,
    isExpanded: Boolean,
    activeThreadId: String?,
    thinkingThreadId: String?,
    onToggleExpand: () -> Unit,
    onSelectThread: (String) -> Unit,
    onOpenCreateBot: () -> Unit,
    onAssignBots: () -> Unit,
    onMoveBot: (BotThread) -> Unit,
    onOpenCrewOverview: () -> Unit,
    onDeleteSection: () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "section_chevron_rotation"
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
                        .rotate(chevronRotation)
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
                            isThinking = thread.id == thinkingThreadId,
                            onClick = { onSelectThread(thread.id) },
                            onMoveClick = { onMoveBot(thread) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSectionBotRow(
    thread: BotThread,
    isActive: Boolean,
    isThinking: Boolean,
    onClick: () -> Unit,
    onMoveClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    var bounceCount by remember { mutableStateOf(0) }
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
            .clickable {
                bounceCount++
                onClick()
            }
            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
            .testTag("section_bot_item_${thread.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BotAvatar(
            shape = thread.avatarShape,
            accentHex = thread.accentHex,
            size = 26.dp,
            style = thread.avatarStyle,
            tiltInPicker = thread.avatarStyle == BotAvatarStyle.FLAT,
            animated = true,
            isThinking = isThinking,
            externalReactionTrigger = bounceCount
        )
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
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = thread.timestampLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        IconButton(
            onClick = onMoveClick,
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
