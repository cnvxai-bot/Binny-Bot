package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.ui.components.AnimatedBotPreview
import com.example.ui.components.BotAvatar
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import kotlinx.coroutines.launch

@Composable
fun CreateSpecialistBotDialog(
    onConfirm: (title: String, role: String, shape: BotAvatarShape, accentHex: Long, instruction: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedShape by remember {
        mutableStateOf(SELECTABLE_BOT_SHAPES.random())
    }
    var selectedAccent by remember {
        // Skip white as random initial default for richer contrast on open, while keeping it selectable
        mutableLongStateOf(BOT_COLOR_PALETTE.drop(1).random())
    }
    var previewTrigger by remember { mutableIntStateOf(0) }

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
                "You are $trimmed, a specialized reverse engineering assistant in BinnyLab."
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
                .padding(horizontal = 20.dp)
                .widthIn(max = 400.dp)
                .graphicsLayer {
                    val p = sheetSlideProgress.value
                    translationY = (1f - p) * 260.dp.toPx()
                    alpha = p.coerceIn(0f, 1f)
                }
                .testTag("create_bot_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header: Circular Close Button + Centered Title
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = { animatedDismiss() },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("create_bot_close_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.create_bot_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 4-Phase Video-Matched Animated Interactive Hero Preview
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .testTag("create_bot_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedBotPreview(
                        shape = selectedShape,
                        accentHex = selectedAccent,
                        triggerKey = previewTrigger,
                        size = 148.dp,
                        interactive = true,
                        onTap = { previewTrigger++ }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Centered Rounded Name Field
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (title.isEmpty()) {
                            Text(
                                text = stringResource(R.string.create_bot_name_placeholder),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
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

                Spacer(modifier = Modifier.height(22.dp))

                // 13-Shape Picker Grid (5 + 5 + 3 centered)
                val row1Shapes = SELECTABLE_BOT_SHAPES.subList(0, 5)
                val row2Shapes = SELECTABLE_BOT_SHAPES.subList(5, 10)
                val row3Shapes = SELECTABLE_BOT_SHAPES.subList(10, 13)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ShapePickerRow(
                        shapes = row1Shapes,
                        selectedShape = selectedShape,
                        accentHex = selectedAccent,
                        onSelect = { shape ->
                            selectedShape = shape
                            previewTrigger++
                        }
                    )
                    ShapePickerRow(
                        shapes = row2Shapes,
                        selectedShape = selectedShape,
                        accentHex = selectedAccent,
                        onSelect = { shape ->
                            selectedShape = shape
                            previewTrigger++
                        }
                    )
                    ShapePickerRow(
                        shapes = row3Shapes,
                        selectedShape = selectedShape,
                        accentHex = selectedAccent,
                        onSelect = { shape ->
                            selectedShape = shape
                            previewTrigger++
                        },
                        centered = true
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // 12-Color Picker Grid (6 + 6)
                val row1Colors = BOT_COLOR_PALETTE.subList(0, 6)
                val row2Colors = BOT_COLOR_PALETTE.subList(6, 12)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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

                Spacer(modifier = Modifier.height(26.dp))

                // Full-width "Erstellen" Pill Button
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
                        .height(52.dp)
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
private fun ShapePickerRow(
    shapes: List<BotAvatarShape>,
    selectedShape: BotAvatarShape,
    accentHex: Long,
    onSelect: (BotAvatarShape) -> Unit,
    centered: Boolean = false
) {
    Row(
        modifier = if (centered) Modifier else Modifier.fillMaxWidth(),
        horizontalArrangement = if (centered) {
            Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        } else {
            Arrangement.SpaceEvenly
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        shapes.forEach { shape ->
            val isSelected = shape == selectedShape
            var bounceCount by remember { mutableStateOf(0) }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                    size = 40.dp,
                    tiltInPicker = true,
                    showSelectionRing = isSelected,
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
