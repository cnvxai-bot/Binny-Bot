package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.WorkspaceSections
import com.example.ui.components.AnimatedBotPreview
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import kotlinx.coroutines.launch

@Composable
fun CreateSpecialistBotDialog(
    customSections: Set<String> = emptySet(),
    initialSection: String? = null,
    onConfirm: (
        title: String,
        role: String,
        shape: BotAvatarShape,
        accentHex: Long,
        instruction: String,
        style: BotAvatarStyle,
        section: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedShape by remember { mutableStateOf(BotAvatarShape.CIRCLE) }
    var selectedAccent by remember {
        mutableLongStateOf(
            listOf(0xFFFF3E30L, 0xFF1CC8A4L, 0xFFFF881AL, 0xFF2B6CFFL, 0xFF7C4DFFL).random()
        )
    }
    var selectedStyle by remember { mutableStateOf(BotAvatarStyle.PLUSH) }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    var previewTrigger by remember { mutableIntStateOf(0) }
    val availableSections = remember(customSections) {
        WorkspaceSections.BUILT_IN + customSections.sorted() + WorkspaceSections.UNASSIGNED
    }

    val sheetSlideProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current

    LaunchedEffect(Unit) {
        sheetSlideProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
        )
    }

    val animatedDismiss = {
        dismissWithTextCleanup(focusManager, keyboardController, textToolbar) {
            scope.launch {
                sheetSlideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
                onDismiss()
            }
        }
    }

    val submit = {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            onConfirm(
                trimmed,
                "Specialist Bot",
                selectedShape,
                selectedAccent,
                "You are $trimmed, a specialized reverse engineering assistant in BinnyLab.",
                selectedStyle,
                selectedSection
            )
            animatedDismiss()
        }
    }

    Dialog(
        onDismissRequest = { animatedDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WithSafeTextToolbar {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .widthIn(max = 440.dp)
                    .graphicsLayer {
                        val p = sheetSlideProgress.value
                        translationY = (1f - p) * 240.dp.toPx()
                        alpha = p.coerceIn(0f, 1f)
                    }
                    .testTag("create_bot_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    // Top Bar: X close | Title | Checkmark confirm
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { animatedDismiss() },
                            modifier = Modifier.testTag("create_bot_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Text(
                            text = stringResource(R.string.create_bot_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )

                        val isValid = title.isNotBlank()
                        IconButton(
                            onClick = submit,
                            enabled = isValid,
                            modifier = Modifier.testTag("create_bot_top_confirm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = stringResource(R.string.cd_confirm),
                                tint = if (isValid) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Hero Plush / Flat Preview with Soft Ambient Radial Glow
                    val glowAccent = Color(selectedAccent)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .drawBehind {
                                if (selectedStyle == BotAvatarStyle.PLUSH) {
                                    val r = size.minDimension * 0.96f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to glowAccent.copy(alpha = 0.30f),
                                                0.45f to glowAccent.copy(alpha = 0.13f),
                                                0.82f to glowAccent.copy(alpha = 0.03f),
                                                1.0f to Color.Transparent
                                            ),
                                            center = Offset(size.width / 2f, size.height / 2f),
                                            radius = r
                                        ),
                                        radius = r,
                                        center = Offset(size.width / 2f, size.height / 2f)
                                    )
                                }
                            }
                            .testTag("create_bot_preview"),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedBotPreview(
                            shape = selectedShape,
                            accentHex = selectedAccent,
                            triggerKey = previewTrigger,
                            size = 148.dp,
                            style = selectedStyle,
                            showAmbientGlow = false,
                            interactive = true,
                            onTap = { previewTrigger++ }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // "Name" Label + Rounded Input Field
                    Text(
                        text = stringResource(R.string.create_bot_name_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (title.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.create_bot_name_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            }
                            BasicTextField(
                                value = title,
                                onValueChange = { title = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(Color(selectedAccent)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_bot_name_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // "Style" Label + Plush / Flat Segmented Pill
                    Text(
                        text = stringResource(R.string.create_bot_style_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                    )

                    BotStyleSegmentedControl(
                        selectedStyle = selectedStyle,
                        onSelectStyle = { style ->
                            if (selectedStyle != style) {
                                selectedStyle = style
                                previewTrigger++
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // "Shape" Header + Replay & Shuffle Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.create_bot_shape_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { previewTrigger++ },
                                modifier = Modifier.testTag("create_bot_replay_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.cd_replay_animation),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val otherShapes = SELECTABLE_BOT_SHAPES.filter { it != selectedShape }
                                    selectedShape = (otherShapes.ifEmpty { SELECTABLE_BOT_SHAPES }).random()
                                    val nonWhiteColors = BOT_COLOR_PALETTE.drop(1).filter { it != selectedAccent }
                                    selectedAccent = (nonWhiteColors.ifEmpty { BOT_COLOR_PALETTE }).random()
                                    previewTrigger++
                                },
                                modifier = Modifier.testTag("create_bot_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shuffle,
                                    contentDescription = stringResource(R.string.cd_randomize_bot),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Shape Card Container matching Screenshot Dark Card + Highlighted Square Selection
                    val row1Shapes = SELECTABLE_BOT_SHAPES.subList(0, 5)
                    val row2Shapes = SELECTABLE_BOT_SHAPES.subList(5, 10)
                    val row3Shapes = SELECTABLE_BOT_SHAPES.subList(10, 13)

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShapePickerRow(
                                shapes = row1Shapes,
                                selectedShape = selectedShape,
                                accentHex = selectedAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    selectedShape = shape
                                    previewTrigger++
                                }
                            )
                            ShapePickerRow(
                                shapes = row2Shapes,
                                selectedShape = selectedShape,
                                accentHex = selectedAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    selectedShape = shape
                                    previewTrigger++
                                }
                            )
                            ShapePickerRow(
                                shapes = row3Shapes,
                                selectedShape = selectedShape,
                                accentHex = selectedAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    selectedShape = shape
                                    previewTrigger++
                                },
                                centered = true
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Color Label + 12-Color Picker Grid (6 + 6)
                    Text(
                        text = stringResource(R.string.create_bot_color_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                    )

                    val row1Colors = BOT_COLOR_PALETTE.subList(0, 6)
                    val row2Colors = BOT_COLOR_PALETTE.subList(6, 12)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ColorPickerRow(
                            colors = row1Colors,
                            selectedHex = selectedAccent,
                            onSelect = { hex ->
                                selectedAccent = hex
                                previewTrigger++
                            }
                        )
                        ColorPickerRow(
                            colors = row2Colors,
                            selectedHex = selectedAccent,
                            onSelect = { hex ->
                                selectedAccent = hex
                                previewTrigger++
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // "Section" Label + Horizontal Section Chips
                    Text(
                        text = stringResource(R.string.create_bot_section_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableSections.forEach { sectionName ->
                            val isSelected = selectedSection == sectionName
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedSection = if (isSelected) null else sectionName
                                },
                                label = {
                                    Text(
                                        text = sectionName,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag("create_bot_section_${sectionName.lowercase().replace(' ', '_')}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Full-width "Create" Pill Button
                    val isValid = title.isNotBlank()
                    Button(
                        onClick = submit,
                        enabled = isValid,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_bot_confirm_button")
                    ) {
                        Text(
                            text = stringResource(R.string.create_bot_confirm),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BotStyleSegmentedControl(
    selectedStyle: BotAvatarStyle,
    onSelectStyle: (BotAvatarStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleSegmentButton(
                label = stringResource(R.string.create_bot_style_plush),
                isSelected = selectedStyle == BotAvatarStyle.PLUSH,
                onClick = { onSelectStyle(BotAvatarStyle.PLUSH) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("style_segment_plush")
            )
            StyleSegmentButton(
                label = stringResource(R.string.create_bot_style_flat),
                isSelected = selectedStyle == BotAvatarStyle.FLAT,
                onClick = { onSelectStyle(BotAvatarStyle.FLAT) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("style_segment_flat")
            )
        }
    }
}

@Composable
private fun StyleSegmentButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (isSelected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ShapePickerRow(
    shapes: List<BotAvatarShape>,
    selectedShape: BotAvatarShape,
    accentHex: Long,
    style: BotAvatarStyle,
    onSelect: (BotAvatarShape) -> Unit,
    centered: Boolean = false
) {
    Row(
        modifier = if (centered) Modifier else Modifier.fillMaxWidth(),
        horizontalArrangement = if (centered) {
            Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        } else {
            Arrangement.SpaceBetween
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        shapes.forEach { shape ->
            val isSelected = shape == selectedShape
            var bounceCount by remember { mutableIntStateOf(0) }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                        } else {
                            Color.Transparent
                        }
                    )
                    .clickable {
                        bounceCount++
                        onSelect(shape)
                    }
                    .testTag("shape_picker_${shape.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                BotAvatar(
                    shape = shape,
                    accentHex = accentHex,
                    size = 38.dp,
                    style = style,
                    tiltInPicker = style == BotAvatarStyle.FLAT,
                    showSelectionRing = false,
                    animated = isSelected,
                    externalReactionTrigger = bounceCount
                )
            }
        }
    }
}

@Composable
private fun ColorPickerRow(
    colors: List<Long>,
    selectedHex: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { hex ->
            val isSelected = hex == selectedHex
            val swatchColor = Color(hex)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(hex) }
                    .testTag("color_picker_${java.lang.Long.toHexString(hex)}"),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Canvas(modifier = Modifier.size(34.dp)) {
                        drawCircle(
                            color = swatchColor,
                            radius = size.minDimension / 2f,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = swatchColor,
                            radius = size.minDimension * 0.34f
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                    )
                }
            }
        }
    }
}
