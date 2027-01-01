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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.FileScope
import com.example.domain.model.SearchFileHit
import com.example.domain.model.SearchMessageHit
import com.example.domain.model.SearchToolLogHit
import com.example.domain.model.UnifiedSearchCategory
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.UnifiedSearchUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UnifiedSearchSheet(
    searchState: UnifiedSearchUiState,
    onQueryChange: (String) -> Unit,
    onSelectBot: (String) -> Unit,
    onSelectMessageHit: (SearchMessageHit) -> Unit,
    onSelectFileHit: (SearchFileHit) -> Unit,
    onSelectToolLogHit: (SearchToolLogHit) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val workspaceColors = LocalWorkspaceColors.current
    var selectedCategory by remember { mutableStateOf(UnifiedSearchCategory.ALL) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        WithSafeTextToolbar {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val toolbar = LocalTextToolbar.current
            val safeDismiss = {
                dismissWithTextCleanup(focus, keyboard, toolbar, onDismiss)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("unified_search_sheet"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                ) {
                    // Search Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = safeDismiss,
                            modifier = Modifier.testTag("unified_search_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Close search"
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = if (searchState.query.isNotEmpty()) 2.dp else 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchState.query.isEmpty()) {
                                        Text(
                                            text = "Search chats, workspace files, tool logs, and bots…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchState.query,
                                        onValueChange = onQueryChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                            .testTag("unified_search_input")
                                    )
                                }
                                if (searchState.isSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else if (searchState.query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onQueryChange("") },
                                        modifier = Modifier.testTag("unified_search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Category Filter Chips
                    val results = searchState.results
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UnifiedSearchCategory.entries.forEach { cat ->
                            val count = when (cat) {
                                UnifiedSearchCategory.ALL -> results.totalCount
                                UnifiedSearchCategory.CHATS -> results.messageHits.size
                                UnifiedSearchCategory.FILES -> results.fileHits.size
                                UnifiedSearchCategory.LOGS -> results.logHits.size
                                UnifiedSearchCategory.BOTS -> results.botHits.size
                            }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    haptics.selectionTick()
                                    selectedCategory = cat
                                },
                                label = {
                                    Text(
                                        text = if (searchState.query.isNotBlank()) "${cat.label} ($count)" else cat.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag("unified_search_cat_${cat.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (searchState.query.isBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Quick Jump Queries",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Search across every bot's conversation history, sandboxed files (bot & shared), and tool execution logs in one place.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("error", "scripts", "handoff", "TODO", "audit").forEach { suggestion ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            haptics.selectionTick()
                                            onQueryChange(suggestion)
                                        },
                                        label = { Text(suggestion) }
                                    )
                                }
                            }
                        }
                    } else if (!searchState.isSearching && results.totalCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No matches for \"${searchState.query.trim()}\"",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Try searching a bot name, keyword, filename, or tool name.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val showBots = selectedCategory == UnifiedSearchCategory.ALL || selectedCategory == UnifiedSearchCategory.BOTS
                        val showChats = selectedCategory == UnifiedSearchCategory.ALL || selectedCategory == UnifiedSearchCategory.CHATS
                        val showFiles = selectedCategory == UnifiedSearchCategory.ALL || selectedCategory == UnifiedSearchCategory.FILES
                        val showLogs = selectedCategory == UnifiedSearchCategory.ALL || selectedCategory == UnifiedSearchCategory.LOGS

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("unified_search_results_list"),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showBots && results.botHits.isNotEmpty()) {
                                item(key = "sec_bots") {
                                    SearchSectionHeader(
                                        title = "Bots (${results.botHits.size})",
                                        icon = Icons.Outlined.SmartToy
                                    )
                                }
                                items(results.botHits, key = { "bot_${it.id}" }) { bot ->
                                    BotSearchResultCard(
                                        bot = bot,
                                        onClick = {
                                            safeDismiss()
                                            onSelectBot(bot.id)
                                        }
                                    )
                                }
                            }

                            if (showChats && results.messageHits.isNotEmpty()) {
                                item(key = "sec_chats") {
                                    SearchSectionHeader(
                                        title = "Chat Messages (${results.messageHits.size})",
                                        icon = Icons.Outlined.ChatBubbleOutline
                                    )
                                }
                                items(results.messageHits, key = { "msg_${it.messageId}" }) { hit ->
                                    MessageSearchResultCard(
                                        hit = hit,
                                        onClick = {
                                            safeDismiss()
                                            onSelectMessageHit(hit)
                                        }
                                    )
                                }
                            }

                            if (showFiles && results.fileHits.isNotEmpty()) {
                                item(key = "sec_files") {
                                    SearchSectionHeader(
                                        title = "Workspace Files (${results.fileHits.size})",
                                        icon = Icons.Outlined.Description
                                    )
                                }
                                items(
                                    items = results.fileHits,
                                    key = { "file_${it.scope.name}_${it.threadId}_${it.relativePath}" }
                                ) { hit ->
                                    FileSearchResultCard(
                                        hit = hit,
                                        onClick = {
                                            safeDismiss()
                                            onSelectFileHit(hit)
                                        }
                                    )
                                }
                            }

                            if (showLogs && results.logHits.isNotEmpty()) {
                                item(key = "sec_logs") {
                                    SearchSectionHeader(
                                        title = "Tool Logs (${results.logHits.size})",
                                        icon = Icons.Outlined.Terminal
                                    )
                                }
                                items(results.logHits, key = { "log_${it.logId}" }) { hit ->
                                    ToolLogSearchResultCard(
                                        hit = hit,
                                        successColor = workspaceColors.success,
                                        onClick = {
                                            safeDismiss()
                                            onSelectToolLogHit(hit)
                                        }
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

@Composable
private fun SearchSectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun BotSearchResultCard(
    bot: BotThread,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_bot_hit_${bot.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BotAvatar(
                shape = bot.avatarShape,
                accentHex = bot.accentHex,
                size = 36.dp,
                style = bot.avatarStyle,
                animated = false
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bot.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = bot.roleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(bot.accentHex),
                    maxLines = 1
                )
                if (bot.lastPreview.isNotBlank()) {
                    Text(
                        text = bot.lastPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageSearchResultCard(
    hit: SearchMessageHit,
    onClick: () -> Unit
) {
    val timeLabel = remember(hit.createdAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(hit.createdAt))
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_msg_hit_${hit.messageId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(hit.botAccentHex))
                )
                Text(
                    text = "${hit.botTitle} · ${hit.senderName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = hit.snippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FileSearchResultCard(
    hit: SearchFileHit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_file_hit_${hit.relativePath}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (hit.scope == FileScope.SHARED) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (hit.scope == FileScope.SHARED) "SHARED" else hit.botTitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = hit.relativePath,
                    style = MonoCodeStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${hit.sizeBytes} B",
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hit.snippet.isNotBlank()) {
                Text(
                    text = hit.snippet,
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToolLogSearchResultCard(
    hit: SearchToolLogHit,
    successColor: Color,
    onClick: () -> Unit
) {
    val badgeColor = if (hit.isSuccess) successColor else MaterialTheme.colorScheme.error
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_log_hit_${hit.logId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Text(
                    text = "${hit.botTitle} · ${hit.toolName}",
                    style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${hit.durationMs}ms",
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = hit.summary,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hit.outputPreview.isNotBlank()) {
                Text(
                    text = hit.outputPreview,
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
