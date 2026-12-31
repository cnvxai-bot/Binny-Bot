package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.MarkdownBlock
import com.example.domain.model.MarkdownParser
import com.example.domain.model.MarkdownSectionNode
import com.example.ui.theme.OutfitFontFamily

private const val MESSAGE_LONG_PREVIEW_BLOCKS = 4
private const val MESSAGE_FOLD_BLOCK_THRESHOLD = 9

@Composable
fun MarkdownContentView(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onRunCodeInConsole: ((String, String) -> Unit)? = null,
    onInspectCode: ((String?, String) -> Unit)? = null,
    enableFolding: Boolean = true,
    startCollapsedIfLong: Boolean = false
) {
    val blocks = remember(text) { MarkdownParser.parse(text) }
    val sections = remember(blocks, enableFolding) {
        if (enableFolding) {
            MarkdownParser.groupIntoSections(blocks)
        } else {
            blocks.mapIndexed { idx, block -> MarkdownSectionNode.Single(idx, block) }
        }
    }
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    val inlineCodeColor = MaterialTheme.colorScheme.secondary
    val linkColor = MaterialTheme.colorScheme.primary
    val reducedMotion = LocalReducedMotion.current
    val haptics = rememberWorkspaceHaptics()

    val isVeryLongMessage = remember(text, blocks.size, startCollapsedIfLong) {
        startCollapsedIfLong && (
            blocks.size >= MESSAGE_FOLD_BLOCK_THRESHOLD ||
                text.length > 750 ||
                text.count { it == '\n' } >= 18
            )
    }
    var isMessageFolded by rememberSaveable(text.hashCode(), isVeryLongMessage) {
        mutableStateOf(isVeryLongMessage)
    }

    // Track per-heading collapsed state inside this message
    val collapsedHeadings = remember(text.hashCode()) { mutableStateMapOf<Int, Boolean>() }

    Column(
        modifier = modifier.animateContentSize(
            animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow)
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isMessageFolded) {
            val previewBlocks = blocks.take(MESSAGE_LONG_PREVIEW_BLOCKS)
            previewBlocks.forEachIndexed { idx, block ->
                RenderMarkdownBlock(
                    block = block,
                    index = idx,
                    textColor = textColor,
                    inlineCodeBg = inlineCodeBg,
                    inlineCodeColor = inlineCodeColor,
                    linkColor = linkColor,
                    onRunCodeInConsole = onRunCodeInConsole,
                    onInspectCode = onInspectCode
                )
            }
            val hiddenCount = (blocks.size - previewBlocks.size).coerceAtLeast(0)
            Surface(
                onClick = {
                    haptics.selectionTick()
                    isMessageFolded = false
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("markdown_expand_message_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = "Expand message",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (hiddenCount > 0) "Show full message (+$hiddenCount blocks)" else "Show full message",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        } else {
            sections.forEach { node ->
                when (node) {
                    is MarkdownSectionNode.Single -> {
                        RenderMarkdownBlock(
                            block = node.block,
                            index = node.index,
                            textColor = textColor,
                            inlineCodeBg = inlineCodeBg,
                            inlineCodeColor = inlineCodeColor,
                            linkColor = linkColor,
                            onRunCodeInConsole = onRunCodeInConsole,
                            onInspectCode = onInspectCode
                        )
                    }

                    is MarkdownSectionNode.Section -> {
                        val isCollapsed = collapsedHeadings[node.headingIndex] == true
                        FoldableSectionHeader(
                            heading = node.heading,
                            isTopBlock = node.headingIndex == 0,
                            isCollapsed = isCollapsed,
                            hiddenBlockCount = node.children.size,
                            textColor = textColor,
                            inlineCodeBg = inlineCodeBg,
                            inlineCodeColor = inlineCodeColor,
                            linkColor = linkColor,
                            onToggle = {
                                haptics.selectionTick()
                                collapsedHeadings[node.headingIndex] = !isCollapsed
                            },
                            headingIndex = node.headingIndex
                        )
                        if (!isCollapsed) {
                            node.children.forEach { (childIndex, childBlock) ->
                                RenderMarkdownBlock(
                                    block = childBlock,
                                    index = childIndex,
                                    textColor = textColor,
                                    inlineCodeBg = inlineCodeBg,
                                    inlineCodeColor = inlineCodeColor,
                                    linkColor = linkColor,
                                    onRunCodeInConsole = onRunCodeInConsole,
                                    onInspectCode = onInspectCode
                                )
                            }
                        }
                    }
                }
            }

            if (isVeryLongMessage) {
                Surface(
                    onClick = {
                        haptics.selectionTick()
                        isMessageFolded = true
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("markdown_collapse_message_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = "Collapse message",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = 180f }
                        )
                        Text(
                            text = "Show less",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoldableSectionHeader(
    heading: MarkdownBlock.Heading,
    isTopBlock: Boolean,
    isCollapsed: Boolean,
    hiddenBlockCount: Int,
    textColor: Color,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color,
    onToggle: () -> Unit,
    headingIndex: Int
) {
    val reducedMotion = LocalReducedMotion.current
    val rotation by animateFloatAsState(
        targetValue = if (isCollapsed) -90f else 0f,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "section_heading_chevron"
    )
    val headingStyle = headingTextStyle(heading.level)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isTopBlock) 0.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .minimumInteractiveComponentSize()
                .padding(horizontal = 2.dp, vertical = 4.dp)
                .testTag("markdown_section_toggle_$headingIndex"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = if (isCollapsed) "Expand section" else "Collapse section",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = rotation }
            )
            Text(
                text = rememberInlineMarkdown(heading.text, inlineCodeBg, inlineCodeColor, linkColor),
                style = headingStyle,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isCollapsed) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
                ) {
                    Text(
                        text = "$hiddenBlockCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (heading.level <= 2) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun RenderMarkdownBlock(
    block: MarkdownBlock,
    index: Int,
    textColor: Color,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color,
    onRunCodeInConsole: ((String, String) -> Unit)?,
    onInspectCode: ((String?, String) -> Unit)?
) {
    when (block) {
        is MarkdownBlock.Heading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (index == 0) 0.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                    style = headingTextStyle(block.level),
                    color = textColor
                )
                if (block.level <= 2) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }

        is MarkdownBlock.Paragraph -> {
            Text(
                text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp
                ),
                color = textColor
            )
        }

        is MarkdownBlock.TaskItem -> {
            val indentPad = (block.indent * 16).dp
            Row(
                modifier = Modifier.padding(start = indentPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (block.isChecked) {
                        Icons.Outlined.CheckBox
                    } else {
                        Icons.Outlined.CheckBoxOutlineBlank
                    },
                    contentDescription = if (block.isChecked) "Completed task" else "Open task",
                    tint = if (block.isChecked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(17.dp)
                )
                Text(
                    text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        textDecoration = if (block.isChecked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (block.isChecked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        textColor
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is MarkdownBlock.BulletItem -> {
            val indentPad = (block.indent * 16).dp
            val bulletGlyph = when (block.indent % 3) {
                0 -> "•"
                1 -> "◦"
                else -> "▪"
            }
            Row(
                modifier = Modifier.padding(start = indentPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = bulletGlyph,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    ),
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is MarkdownBlock.NumberedItem -> {
            val indentPad = (block.indent * 16).dp
            Row(
                modifier = Modifier.padding(start = indentPad),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "${block.number}.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = rememberInlineMarkdown(block.text, inlineCodeBg, inlineCodeColor, linkColor),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    ),
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is MarkdownBlock.BlockQuote -> {
            MarkdownAlertQuoteCard(
                block = block,
                inlineCodeBg = inlineCodeBg,
                inlineCodeColor = inlineCodeColor,
                linkColor = linkColor
            )
        }

        is MarkdownBlock.Table -> {
            MarkdownTableCard(
                table = block,
                inlineCodeBg = inlineCodeBg,
                inlineCodeColor = inlineCodeColor,
                linkColor = linkColor,
                textColor = textColor
            )
        }

        is MarkdownBlock.Details -> {
            MarkdownDetailsCard(
                block = block,
                blockIndex = index,
                textColor = textColor,
                onRunCodeInConsole = onRunCodeInConsole,
                onInspectCode = onInspectCode
            )
        }

        MarkdownBlock.Divider -> {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
        }

        is MarkdownBlock.CodeBlock -> {
            MarkdownCodeBlockCard(
                languageTag = block.language,
                code = block.code,
                isClosed = block.isClosed,
                blockIndex = index,
                onRunInConsole = onRunCodeInConsole,
                onInspectCode = onInspectCode
            )
        }
    }
}

@Composable
private fun headingTextStyle(level: Int) = when (level) {
    1 -> MaterialTheme.typography.titleLarge.copy(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    )
    2 -> MaterialTheme.typography.titleMedium.copy(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.5.sp,
        lineHeight = 22.sp
    )
    3 -> MaterialTheme.typography.titleSmall.copy(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    )
    else -> MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
}
