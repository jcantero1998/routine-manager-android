package com.forge.workout.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forge.workout.R
import com.forge.workout.ui.i18n.LocalAppLocale
import com.forge.workout.ui.theme.ForgeNumericStyles
import com.forge.workout.ui.theme.ForgeThemeTokens

/**
 * Borderless Warm Monolith tonal well for focal spotlights and elevated sheets.
 */
@Composable
fun ForgeSurface(
    modifier: Modifier = Modifier,
    containerColor: Color = ForgeThemeTokens.colors.surfaceSubtle,
    borderColor: Color? = null,
    cornerRadius: Dp = 22.dp,
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    tooltip: String? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val surfaceBlock: @Composable (Modifier) -> Unit = { targetMod ->
        Surface(
            modifier = targetMod
                .clip(shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = shape,
            color = containerColor,
            border = borderColor?.let { BorderStroke(1.dp, it) },
            shadowElevation = elevation,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
    if (onClick != null && !tooltip.isNullOrBlank()) {
        ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
            surfaceBlock(Modifier)
        }
    } else {
        surfaceBlock(modifier)
    }
}

/**
 * Calm, borderless Warm Monolith focal container for the Home spotlight and primary onboarding hero.
 */
@Composable
fun ForgeHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    tooltip: String? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = ForgeThemeTokens.colors
    val shape = RoundedCornerShape(cornerRadius)
    val heroBlock: @Composable (Modifier) -> Unit = { targetMod ->
        Surface(
            modifier = targetMod
                .clip(shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = shape,
            color = c.surfaceSubtle,
            border = null,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
    if (onClick != null && !tooltip.isNullOrBlank()) {
        ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
            heroBlock(Modifier)
        }
    } else {
        heroBlock(modifier)
    }
}

@Composable
fun ForgeHairline(
    modifier: Modifier = Modifier,
    color: Color = ForgeThemeTokens.colors.hairline,
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = color,
    )
}

@Composable
fun ForgePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    containerColor: Color = ForgeThemeTokens.colors.inkPrimary,
    contentColor: Color = ForgeThemeTokens.colors.canvas,
    tooltip: String? = null,
) {
    val effectiveEnabled = enabled && !loading
    ForgeTooltipBox(
        tooltip = tooltip ?: text,
        modifier = modifier,
    ) {
        Button(
            onClick = onClick,
            enabled = effectiveEnabled,
            modifier = Modifier.heightIn(min = 54.dp),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = ForgeThemeTokens.colors.surfaceSubtle,
                disabledContentColor = ForgeThemeTokens.colors.inkMuted,
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ForgeThemeTokens.colors.inkMuted,
                )
                Spacer(Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ForgeAccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    tooltip: String? = null,
) {
    val c = ForgeThemeTokens.colors
    val effectiveEnabled = enabled && !loading
    ForgeTooltipBox(
        tooltip = tooltip ?: text,
        modifier = modifier,
    ) {
        Button(
            onClick = onClick,
            enabled = effectiveEnabled,
            modifier = Modifier.heightIn(min = 54.dp),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = c.onAccent,
                disabledContainerColor = c.surfaceSubtle,
                disabledContentColor = c.inkMuted,
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = c.inkMuted,
                )
                Spacer(Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ForgeTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = ForgeThemeTokens.colors.surfaceSubtle,
    contentColor: Color = ForgeThemeTokens.colors.inkPrimary,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelLarge,
    tooltip: String? = null,
) {
    val c = ForgeThemeTokens.colors
    val effectiveEnabled = enabled && !loading
    ForgeTooltipBox(
        tooltip = tooltip ?: text,
        modifier = modifier,
    ) {
        Button(
            onClick = onClick,
            enabled = effectiveEnabled,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = c.surfaceSubtle,
                disabledContentColor = c.inkMuted,
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = c.inkMuted,
                )
                Spacer(Modifier.width(8.dp))
            } else if (leadingContent != null) {
                leadingContent()
                Spacer(Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = textStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                color = c.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = c.inkMuted,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty() || isImeVisible) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.common_clear),
                            onClick = { onQueryChange("") },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_clear),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (isImeVisible) {
                        ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.common_hide_keyboard),
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardHide,
                                contentDescription = stringResource(R.string.common_hide_keyboard),
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            },
        ),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surfaceSubtle,
            unfocusedContainerColor = c.surfaceSubtle,
            focusedBorderColor = c.accent.copy(alpha = 0.35f),
            unfocusedBorderColor = Color.Transparent,
            cursorColor = c.accent,
            focusedTextColor = c.inkPrimary,
            unfocusedTextColor = c.inkPrimary,
            focusedLabelColor = c.accent,
            unfocusedLabelColor = c.inkSecondary,
        ),
        modifier = modifier,
    )
}

@Composable
fun forgeFieldColors(): TextFieldColors {
    val c = ForgeThemeTokens.colors
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.surfaceSheet,
        unfocusedContainerColor = c.surfaceSheet,
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.cardBorder,
        cursorColor = c.accent,
        focusedTextColor = c.inkPrimary,
        unfocusedTextColor = c.inkPrimary,
        focusedLabelColor = c.accent,
        unfocusedLabelColor = c.inkSecondary,
    )
}

@Composable
fun forgeSwitchColors(): SwitchColors {
    val c = ForgeThemeTokens.colors
    return SwitchDefaults.colors(
        checkedThumbColor = c.onAccent,
        checkedTrackColor = c.accent,
        uncheckedThumbColor = c.inkMuted,
        uncheckedTrackColor = c.surfaceSubtle,
        uncheckedBorderColor = c.hairline,
    )
}

@Composable
fun ForgeSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    actionTooltip: String? = null,
) {
    val c = ForgeThemeTokens.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title.uppercase(LocalAppLocale.current),
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
        )
        if (actionLabel != null && onActionClick != null) {
            ForgeTooltipBox(tooltip = actionTooltip ?: "$actionLabel · $title") {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
fun ForgeSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tooltips: List<String>? = null,
) {
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(percent = 50),
        color = c.surfaceSubtle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val bgColor by animateColorAsState(
                    targetValue = if (selected) c.surfaceSheet else Color.Transparent,
                    label = "segment_bg",
                )
                val labelColor by animateColorAsState(
                    targetValue = if (selected) c.inkPrimary else c.inkSecondary,
                    label = "segment_fg",
                )
                ForgeTooltipBox(
                    tooltip = tooltips?.getOrNull(idx) ?: label,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(percent = 50))
                            .background(bgColor)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = c.accent),
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(idx)
                                    }
                                },
                            )
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ForgeTonalChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tooltip: String? = null,
) {
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    ForgeTooltipBox(
        tooltip = tooltip ?: label,
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .clickable(enabled = enabled, role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            shape = RoundedCornerShape(percent = 50),
            color = when {
                !enabled -> c.surfaceSubtle.copy(alpha = 0.6f)
                selected -> c.accentTint
                else -> c.surfaceSubtle
            },
            border = null,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                    !enabled -> c.inkMuted
                    selected -> c.onAccentTint
                    else -> c.inkSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun ForgeEmptyBlock(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    iconContainerColor: Color = ForgeThemeTokens.colors.surfaceSubtle,
    iconTint: Color = ForgeThemeTokens.colors.inkSecondary,
    primaryActionTooltip: String? = null,
    secondaryActionTooltip: String? = null,
) {
    val c = ForgeThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = c.inkPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = c.inkSecondary,
            textAlign = TextAlign.Center,
        )
        if (primaryActionLabel != null && onPrimaryAction != null) {
            Spacer(Modifier.height(22.dp))
            ForgePrimaryButton(
                text = primaryActionLabel,
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth(),
                tooltip = primaryActionTooltip,
            )
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(Modifier.height(10.dp))
            ForgeTonalButton(
                text = secondaryActionLabel,
                onClick = onSecondaryAction,
                modifier = Modifier.fillMaxWidth(),
                tooltip = secondaryActionTooltip,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgeTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val c = ForgeThemeTokens.colors
    CenterAlignedTopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (onBack != null) {
                ForgeTooltipIconButton(
                    tooltip = stringResource(R.string.common_back),
                    onClick = onBack,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = c.inkPrimary,
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = c.canvas,
            titleContentColor = c.inkPrimary,
        ),
    )
}

@Composable
fun ForgeConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = stringResource(R.string.common_cancel),
    isDestructive: Boolean = false,
    dismissible: Boolean = true,
) {
    val c = ForgeThemeTokens.colors
    AlertDialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )
        },
        confirmButton = {
            ForgeTooltipBox(tooltip = confirmLabel) {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDestructive) c.destructive else c.inkPrimary,
                        contentColor = if (isDestructive) c.surfaceSheet else c.canvas,
                    ),
                ) {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = {
            ForgeTooltipBox(tooltip = dismissLabel) {
                TextButton(onClick = onDismiss) {
                    Text(dismissLabel, color = c.inkSecondary)
                }
            }
        },
    )
}

@Composable
fun ForgeNumericStepper(
    label: String,
    valueText: String,
    onValueTextChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    suffix: String = "",
) {
    val c = ForgeThemeTokens.colors
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSecondary,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ForgeTooltipBox(tooltip = stringResource(R.string.common_decrease_param, label)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(c.surfaceSubtle)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onStep(-1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = stringResource(R.string.common_decrease_param, label),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = onValueTextChange,
                singleLine = true,
                textStyle = ForgeNumericStyles.metricMedium.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() },
                ),
                suffix = if (suffix.isNotEmpty()) {
                    {
                        Text(
                            text = suffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
                modifier = Modifier.weight(1f),
            )

            ForgeTooltipBox(tooltip = stringResource(R.string.common_increase_param, label)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(c.surfaceSubtle)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onStep(1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.common_increase_param, label),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun KeepScreenOnEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled, view) {
        val window = view.context.findActivity()?.window
        if (enabled && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (enabled && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeImeBackHandler(onAfterHide: () -> Unit = {}) {
    val isImeVisible = WindowInsets.isImeVisible
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onAfterHide()
    }
}

private class ForgeTooltipCoordinator {
    var pendingOwner: Any? = null
    var dismissActive: (() -> Unit)? = null
}

private val LocalForgeTooltipCoordinator = staticCompositionLocalOf { ForgeTooltipCoordinator() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgeTooltipBox(
    tooltip: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (tooltip.isBlank()) {
        Box(modifier = modifier, propagateMinConstraints = true) { content() }
        return
    }
    val c = ForgeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val coordinator = LocalForgeTooltipCoordinator.current
    val ownerToken = remember { Any() }
    var visible by remember(tooltip) { mutableStateOf(false) }
    var isHolding by remember(tooltip) { mutableStateOf(false) }
    var showNonce by remember(tooltip) { mutableIntStateOf(0) }
    val dismissSelf: () -> Unit = remember(tooltip) { { visible = false } }

    DisposableEffect(dismissSelf) {
        onDispose {
            if (coordinator.dismissActive === dismissSelf) {
                coordinator.dismissActive = null
            }
        }
    }

    LaunchedEffect(visible, isHolding, showNonce) {
        if (visible && !isHolding) {
            delay(2800L)
            visible = false
        }
    }

    Box(
        modifier = modifier
            .semantics {
                onLongClick(label = tooltip) {
                    coordinator.dismissActive?.invoke()
                    coordinator.dismissActive = dismissSelf
                    showNonce++
                    visible = true
                    true
                }
            }
            .pointerInput(tooltip) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Parent-to-child pass: deepest touched ForgeTooltipBox wins so nested tooltips don't double-pop.
                    coordinator.pendingOwner = ownerToken
                    val downPos = down.position
                    var releasedOrMoved = false
                    try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val tracked = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (tracked == null || !tracked.pressed) {
                                    releasedOrMoved = true
                                    break
                                }
                                if ((tracked.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                    releasedOrMoved = true
                                    break
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        if (!releasedOrMoved && coordinator.pendingOwner === ownerToken) {
                            coordinator.dismissActive?.invoke()
                            coordinator.dismissActive = dismissSelf
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            isHolding = true
                            showNonce++
                            visible = true
                            // Swallow subsequent pointer events until release so long-press does not fire onClick
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                                if (event.changes.none { it.pressed }) {
                                    break
                                }
                            }
                            isHolding = false
                        }
                    }
                }
            },
        propagateMinConstraints = true,
    ) {
        content()
        if (visible) {
            Popup(
                popupPositionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                onDismissRequest = { visible = false },
                properties = PopupProperties(focusable = false),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.inkPrimary,
                    contentColor = c.canvas,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .widthIn(max = 280.dp)
                        .clickable { visible = false },
                ) {
                    Text(
                        text = tooltip,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.canvas,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ForgeTooltipTextButton(
    tooltip: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
        TextButton(onClick = onClick, enabled = enabled, content = content)
    }
}

@Composable
fun ForgeTooltipIconButton(
    tooltip: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    ForgeTooltipBox(tooltip = tooltip, modifier = modifier) {
        IconButton(onClick = onClick, enabled = enabled) {
            content()
        }
    }
}

@Composable
fun ForgeCustomNumberDialog(
    title: String,
    initialValue: String,
    unitSuffix: String,
    minValue: Double,
    maxValue: Double,
    allowDecimal: Boolean = false,
    subtitle: String? = null,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ForgeThemeTokens.colors
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    var showError by remember { mutableStateOf(false) }

    fun trySubmit() {
        val normalized = text.trim().replace(',', '.')
        val parsed = normalized.toDoubleOrNull()
        if (parsed != null && parsed >= minValue && parsed <= maxValue) {
            onConfirm(parsed)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceSheet,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ForgeImeBackHandler()
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = if (allowDecimal) {
                            raw.filter { it.isDigit() || it == '.' || it == ',' }
                        } else {
                            raw.filter { it.isDigit() }
                        }
                        showError = false
                    },
                    singleLine = true,
                    isError = showError,
                    textStyle = ForgeNumericStyles.metricMedium,
                    suffix = if (unitSuffix.isNotBlank()) {
                        {
                            Text(
                                text = unitSuffix,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkMuted,
                            )
                        }
                    } else null,
                    supportingText = {
                        Text(
                            text = if (showError) {
                                stringResource(R.string.common_custom_invalid_number)
                            } else if (allowDecimal) {
                                stringResource(
                                    R.string.common_custom_range_decimal,
                                    minValue.toString().removeSuffix(".0"),
                                    maxValue.toString().removeSuffix(".0"),
                                )
                            } else {
                                stringResource(
                                    R.string.common_custom_range_int,
                                    minValue.toInt(),
                                    maxValue.toInt(),
                                )
                            },
                            color = if (showError) c.destructive else c.inkMuted,
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { trySubmit() },
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            ForgeTooltipBox(tooltip = stringResource(R.string.common_apply)) {
                Button(
                    onClick = { trySubmit() },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.canvas,
                    ),
                ) {
                    Text(stringResource(R.string.common_apply))
                }
            }
        },
        dismissButton = {
            ForgeTooltipBox(tooltip = stringResource(R.string.common_cancel)) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel), color = c.inkSecondary)
                }
            }
        },
    )
}
