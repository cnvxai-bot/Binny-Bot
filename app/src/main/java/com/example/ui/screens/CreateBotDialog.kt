package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.CodingAgentKind
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.ToolApprovalPolicy
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.pickRandomAgentPreset
import com.example.ui.components.AnimatedBotPreview
import com.example.ui.components.BotAvatar
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.PlushAvatarCache
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.components.dismissWithTextCleanup
import com.example.ui.components.rememberWorkspaceHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        section: String?,
        agentKind: CodingAgentKind,
        workspaceFolder: String?,
        approvalPolicy: ToolApprovalPolicy
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberWorkspaceHaptics()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current

    var title by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Specialist Bot") }
    var systemPrompt by remember { mutableStateOf("") }
    var selectedShape by remember { mutableStateOf(BotAvatarShape.CIRCLE) }
    var selectedAccent by remember {
        mutableLongStateOf(
            listOf(0xFFFF3E30L, 0xFF1CC8A4L, 0xFFFF881AL, 0xFF2B6CFFL, 0xFF7C4DFFL).random()
        )
    }
    var selectedStyle by remember { mutableStateOf(BotAvatarStyle.PLUSH) }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    var selectedAgentKind by remember { mutableStateOf(CodingAgentKind.OPENCODE) }
    var workspaceFolder by remember { mutableStateOf("") }
    var selectedApprovalPolicy by remember { mutableStateOf(ToolApprovalPolicy.ASK_SENSITIVE) }
    var previewTrigger by remember { mutableIntStateOf(0) }
    var shuffleCount by remember { mutableIntStateOf(0) }
    var shuffleIconTargetDeg by remember { mutableFloatStateOf(0f) }

    val availableSections = remember(customSections) {
        WorkspaceSections.BUILT_IN + customSections.sorted() + WorkspaceSections.UNASSIGNED
    }

    // Off-thread plush bitmap pre-warming so color/shuffle transitions never stutter the UI thread.
    val pickerThumbPx = remember(density) {
        with(density) { (38.dp.toPx() * PlushAvatarCache.paddingRatio).coerceAtLeast(48f) }
    }
    var readyPickerAccent by remember { mutableLongStateOf(selectedAccent) }
    LaunchedEffect(selectedAccent, selectedStyle, pickerThumbPx) {
        if (selectedStyle != BotAvatarStyle.PLUSH) {
            readyPickerAccent = selectedAccent
            return@LaunchedEffect
        }
        val target = selectedAccent
        withContext(Dispatchers.Default) {
            // Warm hero preview first so it pops in almost instantaneously during morph.
            PlushAvatarCache.prewarmPlushBody(selectedShape, target, 260f)
            SELECTABLE_BOT_SHAPES.forEach { shape ->
                PlushAvatarCache.prewarmPlushBody(shape, target, pickerThumbPx)
            }
        }
        readyPickerAccent = target
    }

    // GPU-accelerated color, spin, and field pulse animations.
    val animatedAccentColor by animateColorAsState(
        targetValue = Color(selectedAccent),
        animationSpec = if (reducedMotion) tween(0) else tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "create_bot_accent_color"
    )
    val shuffleIconRotation by animateFloatAsState(
        targetValue = shuffleIconTargetDeg,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "shuffle_icon_rotation"
    )
    val fieldPopAnim = remember { Animatable(1f) }
    val promptBorderGlowAnim = remember { Animatable(0f) }

    LaunchedEffect(shuffleCount, reducedMotion) {
        if (shuffleCount == 0 || reducedMotion) return@LaunchedEffect
        launch {
            fieldPopAnim.snapTo(0.975f)
            fieldPopAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        launch {
            promptBorderGlowAnim.snapTo(1f)
            promptBorderGlowAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        }
    }

    val sheetSlideProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            sheetSlideProgress.snapTo(1f)
        } else {
            sheetSlideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
    }

    val animatedDismiss = {
        dismissWithTextCleanup(focusManager, keyboardController, textToolbar) {
            if (reducedMotion) {
                onDismiss()
            } else {
                scope.launch {
                    sheetSlideProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                    onDismiss()
                }
            }
        }
    }

    val randomizeAgent: () -> Unit = {
        haptics.tap()
        val preset = pickRandomAgentPreset(
            currentName = title,
            currentShape = selectedShape,
            currentAccent = selectedAccent,
            availableSections = availableSections
        )
        title = preset.name
        role = preset.role
        systemPrompt = preset.systemPrompt
        selectedShape = preset.shape
        selectedAccent = preset.accentHex
        if (preset.section != null) {
            selectedSection = preset.section
        }
        shuffleIconTargetDeg += 180f
        shuffleCount++
        previewTrigger++
    }

    val submit = {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isNotEmpty()) {
            haptics.success()
            val finalPrompt = systemPrompt.trim().ifBlank {
                "You are $trimmedTitle, a helpful general chat, coding, and app-building assistant in OpenCode Bot."
            }
            onConfirm(
                trimmedTitle,
                role.trim().ifBlank { "Specialist Bot" },
                selectedShape,
                selectedAccent,
                finalPrompt,
                selectedStyle,
                selectedSection,
                selectedAgentKind,
                workspaceFolder.trim().ifBlank { null },
                selectedApprovalPolicy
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
                        translationY = (1f - p) * 200.dp.toPx()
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

                    // Hero Plush / Flat Preview with Smoothly Animated Radial Ambient Glow
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(166.dp)
                            .drawBehind {
                                if (selectedStyle == BotAvatarStyle.PLUSH) {
                                    val r = size.minDimension * 0.96f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to animatedAccentColor.copy(alpha = 0.32f),
                                                0.45f to animatedAccentColor.copy(alpha = 0.14f),
                                                0.82f to animatedAccentColor.copy(alpha = 0.03f),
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
                            size = 144.dp,
                            style = selectedStyle,
                            showAmbientGlow = false,
                            interactive = true,
                            onTap = { previewTrigger++ }
                        )
                    }

                    // Animated Expert Role Badge (shown once shuffled or customized)
                    AnimatedVisibility(
                        visible = role != "Specialist Bot" && title.isNotBlank(),
                        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(160)) + shrinkVertically(tween(160)),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = animatedAccentColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, animatedAccentColor.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .testTag("create_bot_role_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = animatedAccentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                AnimatedContent(
                                    targetState = role,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + slideInVertically { it / 2 }) togetherWith
                                            (fadeOut(tween(120)) + slideOutVertically { -it / 2 })
                                    },
                                    label = "role_badge_text"
                                ) { currentRole ->
                                    Text(
                                        text = currentRole,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // "Name" Label + Quick Shuffle Hint
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.create_bot_name_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val highlightGlow = promptBorderGlowAnim.value
                    val inputBorderColor = if (highlightGlow > 0.02f) {
                        animatedAccentColor.copy(alpha = 0.28f + highlightGlow * 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, inputBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .graphicsLayer {
                                val s = fieldPopAnim.value
                                scaleX = s
                                scaleY = s
                            }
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
                                cursorBrush = SolidColor(animatedAccentColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onDone = { submit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_bot_name_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // "System Prompt" Label + Editable Smooth-Animated Prompt Field
                    Text(
                        text = stringResource(R.string.create_bot_prompt_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, inputBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 76.dp)
                            .graphicsLayer {
                                val s = fieldPopAnim.value
                                scaleX = s
                                scaleY = s
                            }
                            .animateContentSize(
                                animationSpec = if (reducedMotion) {
                                    tween(0)
                                } else {
                                    spring(stiffness = Spring.StiffnessMediumLow)
                                }
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.TopStart
                        ) {
                            if (systemPrompt.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.create_bot_prompt_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = systemPrompt,
                                onValueChange = { systemPrompt = it },
                                minLines = 2,
                                maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(animatedAccentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_bot_prompt_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // "Style" Label + Plush / Flat Smooth Sliding Segmented Pill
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
                                haptics.selectionTick()
                                selectedStyle = style
                                previewTrigger++
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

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
                                onClick = {
                                    haptics.selectionTick()
                                    previewTrigger++
                                },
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
                                onClick = randomizeAgent,
                                modifier = Modifier.testTag("create_bot_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shuffle,
                                    contentDescription = stringResource(R.string.cd_randomize_bot),
                                    tint = animatedAccentColor,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            rotationZ = shuffleIconRotation
                                        }
                                )
                            }
                        }
                    }

                    // Shape Card Container using off-thread pre-warmed accent for zero lag
                    val row1Shapes = SELECTABLE_BOT_SHAPES.subList(0, 5)
                    val row2Shapes = SELECTABLE_BOT_SHAPES.subList(5, 10)
                    val row3Shapes = SELECTABLE_BOT_SHAPES.subList(10, 13)
                    val pickerRenderAccent = if (selectedStyle == BotAvatarStyle.PLUSH) {
                        readyPickerAccent
                    } else {
                        selectedAccent
                    }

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
                                accentHex = pickerRenderAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    haptics.selectionTick()
                                    selectedShape = shape
                                    previewTrigger++
                                }
                            )
                            ShapePickerRow(
                                shapes = row2Shapes,
                                selectedShape = selectedShape,
                                accentHex = pickerRenderAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    haptics.selectionTick()
                                    selectedShape = shape
                                    previewTrigger++
                                }
                            )
                            ShapePickerRow(
                                shapes = row3Shapes,
                                selectedShape = selectedShape,
                                accentHex = pickerRenderAccent,
                                style = selectedStyle,
                                onSelect = { shape ->
                                    haptics.selectionTick()
                                    selectedShape = shape
                                    previewTrigger++
                                },
                                centered = true
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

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
                                haptics.selectionTick()
                                selectedAccent = hex
                                previewTrigger++
                            }
                        )
                        ColorPickerRow(
                            colors = row2Colors,
                            selectedHex = selectedAccent,
                            onSelect = { hex ->
                                haptics.selectionTick()
                                selectedAccent = hex
                                previewTrigger++
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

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
                                    haptics.selectionTick()
                                    selectedSection = if (isSelected) null else sectionName
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = animatedAccentColor.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    selectedBorderColor = animatedAccentColor.copy(alpha = 0.55f)
                                ),
                                label = {
                                    Text(
                                        text = sectionName,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag(
                                    "create_bot_section_${sectionName.lowercase().replace(' ', '_')}"
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Coding Agent Runtime
                    Text(
                        text = stringResource(R.string.create_bot_agent_label),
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
                        CodingAgentKind.entries.forEach { agent ->
                            val isSelected = selectedAgentKind == agent
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    haptics.selectionTick()
                                    selectedAgentKind = agent
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = animatedAccentColor.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    selectedBorderColor = animatedAccentColor.copy(alpha = 0.55f)
                                ),
                                label = { Text(agent.displayName, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("create_bot_agent_${agent.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Dedicated Workspace Folder
                    Text(
                        text = stringResource(R.string.create_bot_workspace_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, inputBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (workspaceFolder.isEmpty()) {
                                val autoSlug = title.trim().lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').ifBlank { "workspace" }
                                Text(
                                    text = "bots/$autoSlug",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            }
                            BasicTextField(
                                value = workspaceFolder,
                                onValueChange = { workspaceFolder = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(animatedAccentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_bot_workspace_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Permission Approval Policy
                    Text(
                        text = stringResource(R.string.create_bot_approval_label),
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
                        ToolApprovalPolicy.entries.forEach { policy ->
                            val isSelected = selectedApprovalPolicy == policy
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    haptics.selectionTick()
                                    selectedApprovalPolicy = policy
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = animatedAccentColor.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    selectedBorderColor = animatedAccentColor.copy(alpha = 0.55f)
                                ),
                                label = { Text(policy.displayLabel, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("create_bot_policy_${policy.name.lowercase()}")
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
    val reducedMotion = LocalReducedMotion.current
    val targetFraction = if (selectedStyle == BotAvatarStyle.PLUSH) 0f else 1f
    val slideFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "style_pill_slide"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val pillWidth = maxWidth / 2
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = slideFraction * size.width
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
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
    val reducedMotion = LocalReducedMotion.current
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
            val selectionScale by animateFloatAsState(
                targetValue = if (isSelected) 1.06f else 1f,
                animationSpec = if (reducedMotion) {
                    tween(0)
                } else {
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                },
                label = "shape_tile_scale_${shape.name}"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(56.dp)
                    .graphicsLayer {
                        scaleX = selectionScale
                        scaleY = selectionScale
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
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
    val reducedMotion = LocalReducedMotion.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { hex ->
            val isSelected = hex == selectedHex
            val swatchColor = Color(hex)
            val swatchScale by animateFloatAsState(
                targetValue = if (isSelected) 1.08f else 1f,
                animationSpec = if (reducedMotion) {
                    tween(0)
                } else {
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                },
                label = "color_swatch_scale_${java.lang.Long.toHexString(hex)}"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = swatchScale
                        scaleY = swatchScale
                    }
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
