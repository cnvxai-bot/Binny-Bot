package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.ui.components.LocalReducedMotion
import com.example.ui.theme.LocalWorkspaceColors
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.viewmodel.EndpointFormState
import com.example.ui.viewmodel.OPEN_AI_PRESETS
import com.example.ui.viewmodel.OpenAiPreset

@Composable
internal fun EndpointConfigFormContent(
    endpointForm: EndpointFormState,
    onApplyPreset: (OpenAiPreset) -> Unit,
    onEndpointTypeChange: (EndpointType) -> Unit,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onModelNameChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onToggleClearStoredApiKey: (Boolean) -> Unit,
    onTimeoutChange: (String) -> Unit,
    onHeaderKeyChange: (String) -> Unit,
    onFetchModels: () -> Unit,
    onValidateAndSave: () -> Unit,
    onProbeForm: () -> Unit,
    onResetForm: () -> Unit
) {
    val isOpenAi = endpointForm.endpointType == EndpointType.OPENAI_COMPATIBLE
    val showErrors = endpointForm.hasAttemptedSubmit ||
        endpointForm.url.isNotBlank() ||
        endpointForm.name.isNotBlank() ||
        endpointForm.modelName.isNotBlank()
    var showApiKey by remember { mutableStateOf(false) }
    val hasAdvancedErrors = showErrors && (
        endpointForm.validation.timeoutError != null ||
            endpointForm.validation.headerError != null
        )
    var showAdvanced by remember(endpointForm.editingId, endpointForm.endpointType) {
        mutableStateOf(!isOpenAi || hasAdvancedErrors)
    }
    val effectiveShowAdvanced = showAdvanced || hasAdvancedErrors
    val chevronAngle by animateFloatAsState(
        targetValue = if (effectiveShowAdvanced) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "advanced_chevron"
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        errorBorderColor = MaterialTheme.colorScheme.error
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

        // Quick Provider Presets for OpenAI-compatible servers
        if (isOpenAi) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OPEN_AI_PRESETS.forEach { preset ->
                        Surface(
                            onClick = { onApplyPreset(preset) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("openai_preset_${preset.label}")
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = endpointForm.name,
            onValueChange = onNameChange,
            label = { Text("Endpoint Name") },
            placeholder = {
                Text(if (isOpenAi) "e.g. Local Ollama or OpenRouter" else "e.g. Frida Symbol Bridge")
            },
            singleLine = true,
            isError = showErrors && endpointForm.validation.nameError != null,
            supportingText = if (showErrors && endpointForm.validation.nameError != null) {
                { Text(endpointForm.validation.nameError) }
            } else null,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("endpoint_name_input")
        )

        OutlinedTextField(
            value = endpointForm.url,
            onValueChange = onUrlChange,
            label = { Text(if (isOpenAi) "Base URL (/v1)" else "Endpoint URL") },
            placeholder = {
                Text(
                    if (isOpenAi) "https://api.openai.com/v1 or http://127.0.0.1:11434/v1"
                    else "https://api.example.com or http://127.0.0.1:27042"
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            isError = showErrors && endpointForm.validation.urlError != null,
            supportingText = if (showErrors && endpointForm.validation.urlError != null) {
                { Text(endpointForm.validation.urlError) }
            } else if (isOpenAi) {
                { Text("Supports /v1, /api/v1, /v1beta/openai, or full /chat/completions") }
            } else null,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("endpoint_url_input")
        )

        if (isOpenAi) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = endpointForm.modelName,
                    onValueChange = onModelNameChange,
                    label = { Text("Model ID") },
                    placeholder = { Text("gpt-4o-mini or llama3.2") },
                    singleLine = true,
                    isError = showErrors && endpointForm.validation.modelError != null,
                    supportingText = if (showErrors && endpointForm.validation.modelError != null) {
                        { Text(endpointForm.validation.modelError) }
                    } else null,
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("endpoint_model_input")
                )

                FilledTonalButton(
                    onClick = onFetchModels,
                    enabled = !endpointForm.isFetchingModels && endpointForm.url.isNotBlank(),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .testTag("fetch_models_button")
                ) {
                    if (endpointForm.isFetchingModels) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Fetch available models",
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(16.dp)
                        )
                        Text("Models")
                    }
                }
            }

            // Discovered Model Selection Chips
            if (endpointForm.availableModels.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Discovered models (${endpointForm.availableModels.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        endpointForm.availableModels.take(25).forEach { modelId ->
                            FilterChip(
                                selected = endpointForm.modelName == modelId,
                                onClick = { onModelNameChange(modelId) },
                                label = { Text(modelId, style = MonoSmallStyle) }
                            )
                        }
                    }
                }
            }

            // Optional Encrypted API Key Input
            OutlinedTextField(
                value = endpointForm.apiKeyInput,
                onValueChange = onApiKeyChange,
                label = {
                    Text(
                        if (endpointForm.hasStoredApiKey && !endpointForm.clearStoredApiKey) {
                            "API Key (Saved securely — enter to replace)"
                        } else {
                            "API Key (Optional for local servers)"
                        }
                    )
                },
                placeholder = { Text("sk-…") },
                singleLine = true,
                visualTransformation = if (showApiKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("endpoint_api_key_input")
            )

            if (endpointForm.hasStoredApiKey && endpointForm.apiKeyInput.isBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (endpointForm.clearStoredApiKey) {
                            "Stored API key will be removed on save."
                        } else {
                            "Encrypted API key stored on device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (endpointForm.clearStoredApiKey) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    TextButton(
                        onClick = { onToggleClearStoredApiKey(!endpointForm.clearStoredApiKey) }
                    ) {
                        Text(if (endpointForm.clearStoredApiKey) "Keep Key" else "Remove Key")
                    }
                }
            }
        }

        // Progressive Disclosure: Advanced Options (Type, Timeout Slider, Custom Header)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showAdvanced = !effectiveShowAdvanced }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advanced options",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${endpointForm.endpointType.displayName} · ${(endpointForm.timeoutMsText.toIntOrNull() ?: 30000) / 1000}s timeout",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = if (effectiveShowAdvanced) "Hide advanced options" else "Show advanced options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { rotationZ = chevronAngle }
                    )
                }

                AnimatedVisibility(
                    visible = effectiveShowAdvanced,
                    enter = expandVertically(
                        spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessLow
                        )
                    ) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val timeoutSeconds = ((endpointForm.timeoutMsText.toIntOrNull() ?: 30000) / 1000f)
                        .coerceIn(5f, 120f)
                    Column(
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            EndpointType.entries.forEachIndexed { index, type ->
                                SegmentedButton(
                                    selected = endpointForm.endpointType == type,
                                    onClick = { onEndpointTypeChange(type) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = EndpointType.entries.size
                                    ),
                                    label = {
                                        Text(
                                            text = type.displayName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("endpoint_type_chip_${type.name}")
                                )
                            }
                        }

                        // Intuitive M3 Slider for Timeout (5s – 120s)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Request timeout",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${timeoutSeconds.toInt()}s (${endpointForm.timeoutMsText.ifBlank { "30000" }} ms)",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = timeoutSeconds,
                                onValueChange = { secs ->
                                    val snappedMs = (secs.toInt() / 5 * 5).coerceIn(5, 120) * 1000
                                    onTimeoutChange(snappedMs.toString())
                                },
                                valueRange = 5f..120f,
                                steps = 22,
                                modifier = Modifier.testTag("endpoint_timeout_slider")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = endpointForm.timeoutMsText,
                                onValueChange = onTimeoutChange,
                                label = { Text("Exact ms") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = showErrors && endpointForm.validation.timeoutError != null,
                                supportingText = if (showErrors && endpointForm.validation.timeoutError != null) {
                                    { Text(endpointForm.validation.timeoutError) }
                                } else null,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("endpoint_timeout_input")
                            )

                            OutlinedTextField(
                                value = endpointForm.headerKey,
                                onValueChange = onHeaderKeyChange,
                                label = { Text("Custom Header (Opt)") },
                                placeholder = { Text("X-Title") },
                                singleLine = true,
                                isError = showErrors && endpointForm.validation.headerError != null,
                                supportingText = if (showErrors && endpointForm.validation.headerError != null) {
                                    { Text(endpointForm.validation.headerError) }
                                } else null,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("endpoint_header_input")
                            )
                        }
                    }
                }
            }
        }

        if (!endpointForm.probeBanner.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = endpointForm.probeBanner,
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onValidateAndSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("validate_save_endpoint_button")
            ) {
                Text(stringResource(R.string.btn_validate_endpoint))
            }

            FilledTonalButton(
                onClick = onProbeForm,
                enabled = !endpointForm.isProbing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("probe_form_endpoint_button")
            ) {
                if (endpointForm.isProbing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                    )
                    Text(stringResource(R.string.btn_test_connectivity))
                }
            }
        }

        if (endpointForm.editingId != null) {
            OutlinedButton(
                onClick = onResetForm,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel Editing")
            }
        }
    }
}

@Composable
internal fun SavedEndpointCard(
    endpoint: EndpointConfig,
    isActiveEngine: Boolean,
    assignedBotCount: Int = 0,
    onUseAsEngine: () -> Unit,
    onAssignToBots: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onProbe: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val workspaceColors = LocalWorkspaceColors.current
    val reducedMotion = LocalReducedMotion.current
    val isOpenAi = endpoint.type == EndpointType.OPENAI_COMPATIBLE
    val borderColor by animateColorAsState(
        targetValue = if (isActiveEngine) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        animationSpec = tween(220),
        label = "endpoint_card_border"
    )
    val cardColor by animateColorAsState(
        targetValue = if (isActiveEngine) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
        animationSpec = tween(220),
        label = "endpoint_card_bg"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(if (isActiveEngine) 1.5.dp else 1.dp, borderColor),
        tonalElevation = if (isActiveEngine) 2.dp else 1.dp,
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .testTag("endpoint_card_${endpoint.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = endpoint.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isOpenAi) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = if (isOpenAi) "OpenAI" else "Bridge",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOpenAi) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (assignedBotCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$assignedBotCount bot${if (assignedBotCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = endpoint.baseUrl,
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isOpenAi && endpoint.modelName.isNotBlank()) {
                        val keyTag = if (endpoint.hasApiKey) " • Key encrypted" else " • No key"
                        Text(
                            text = "Model: ${endpoint.modelName}$keyTag",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onProbe,
                        modifier = Modifier.testTag("probe_endpoint_${endpoint.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NetworkCheck,
                            contentDescription = "Probe endpoint",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.testTag("duplicate_endpoint_${endpoint.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Duplicate profile",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_endpoint_${endpoint.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit endpoint",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_endpoint_${endpoint.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete endpoint",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val statusIcon = when (endpoint.lastProbeSuccess) {
                        true -> Icons.Outlined.CheckCircle
                        false -> Icons.Outlined.ErrorOutline
                        null -> Icons.Outlined.NetworkCheck
                    }
                    val statusColor = when (endpoint.lastProbeSuccess) {
                        true -> workspaceColors.success
                        false -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    if (endpoint.lastProbeSuccess == true) {
                        LiveStatusBeacon(
                            color = statusColor,
                            isActive = !reducedMotion,
                            size = 6.dp
                        )
                    } else {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    val latencyLabel = endpoint.lastLatencyMs?.let { " • ${it}ms" }.orEmpty()
                    Text(
                        text = "${endpoint.lastProbeStatus ?: "Ready"}$latencyLabel • ${endpoint.timeoutMs}ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isOpenAi) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(
                            onClick = onAssignToBots,
                            modifier = Modifier.testTag("assign_bots_endpoint_${endpoint.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Hub,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(16.dp)
                            )
                            Text("Assign")
                        }
                        if (isActiveEngine) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            TextButton(
                                onClick = onUseAsEngine,
                                modifier = Modifier.testTag("use_endpoint_${endpoint.id}")
                            ) {
                                Text("Set Default")
                            }
                        }
                    }
                }
            }
        }
    }
}
