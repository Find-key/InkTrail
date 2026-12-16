package com.inktrail.reader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import com.inktrail.reader.ui.theme.EinkDisabledContent
import com.inktrail.reader.ui.theme.EinkPrimary
import com.inktrail.reader.ui.theme.LocalInkDesignTokens

/**
 * Unified visual surface for overlays (sheets, drawers, dialogs, floating menus).
 *
 * Strictly a visual primitive: does not manage visibility, click/drag gestures, Back handling,
 * Window creation, or Insets. Non-E-Ink overlays default to `6.dp` elevation (higher than
 * standard `2.dp` card tokens for clear foreground separation), while E-Ink enforces `0.dp`.
 */
@Composable
fun InkOverlaySurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalInkDesignTokens.current.cardCornerRadius),
    containerColor: Color = LocalInkDesignTokens.current.cardBg,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    borderWidth: Dp = LocalInkDesignTokens.current.borderWidth,
    shadowElevation: Dp = if (LocalInkDesignTokens.current.isEink) 0.dp else 6.dp,
    content: @Composable () -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val resolvedShadow = if (tokens.isEink) 0.dp else shadowElevation
    val borderStroke = if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor) else null

    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = resolvedShadow,
        border = borderStroke,
        content = content
    )
}

/**
 * Unified visual header for overlays, supporting optional leading/trailing slots, subtitle, and
 * a close button backed by [InkGhostIconButton] (minimum 48dp accessible hit target).
 */
@Composable
fun InkOverlayHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleFontFamily: FontFamily? = null,
    closeIconTint: Color = titleColor,
    closeContentDescription: String = "关闭",
    contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = titleFontFamily,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingContent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = trailingContent
            )
        }

        if (onClose != null) {
            InkGhostIconButton(
                icon = Icons.Outlined.Close,
                contentDescription = closeContentDescription,
                tint = closeIconTint,
                onClick = onClose
            )
        }
    }
}

/**
 * Pure visual drag handle indicator for bottom sheets.
 * Does not handle drag gestures or sheet state.
 */
@Composable
fun InkSheetDragHandle(
    modifier: Modifier = Modifier,
    width: Dp = 36.dp,
    height: Dp = 4.dp,
    verticalPadding: Dp = 10.dp,
    color: Color = if (LocalInkDesignTokens.current.isEink) {
        EinkPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
    }
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/**
 * Controlled single-line search input primitive aligned with Paper / Dark / E-Ink tokens.
 * Does not own query state, focus lifecycle, IME handling, or search execution.
 *
 * Note: When supplying a custom [onClear], the caller is responsible for deciding whether to also
 * reset the query via [onValueChange].
 */
@Composable
fun InkSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(LocalInkDesignTokens.current.pillCornerRadius),
    focusedContainerColor: Color = LocalInkDesignTokens.current.windowBg,
    unfocusedContainerColor: Color = if (LocalInkDesignTokens.current.isEink) {
        LocalInkDesignTokens.current.windowBg
    } else {
        LocalInkDesignTokens.current.cardAltBg.copy(alpha = 0.55f)
    },
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    placeholderColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (LocalInkDesignTokens.current.isEink) 1f else 0.7f
    ),
    accentColor: Color = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor: Color = LocalInkDesignTokens.current.borderColor,
    clearContentDescription: String = "清空",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onClear: () -> Unit = { onValueChange("") },
    leadingContent: (@Composable () -> Unit)? = {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                inkDisabledContentColor(
                    isEink = LocalInkDesignTokens.current.isEink,
                    baseColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            modifier = Modifier.size(18.dp)
        )
    }
) {
    val tokens = LocalInkDesignTokens.current
    val disabledText = inkDisabledContentColor(tokens.isEink, textColor)
    val disabledBorder = if (tokens.isEink) {
        EinkDisabledContent
    } else {
        unfocusedBorderColor.copy(alpha = 0.5f)
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        shape = shape,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = leadingContent,
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(
                    onClick = onClear,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = clearContentDescription,
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            disabledText
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            null
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = focusedContainerColor,
            unfocusedContainerColor = unfocusedContainerColor,
            disabledContainerColor = unfocusedContainerColor,
            focusedTextColor = textColor,
            unfocusedTextColor = textColor,
            disabledTextColor = disabledText,
            cursorColor = accentColor,
            focusedBorderColor = accentColor,
            unfocusedBorderColor = unfocusedBorderColor,
            disabledBorderColor = disabledBorder,
            focusedPlaceholderColor = placeholderColor,
            unfocusedPlaceholderColor = placeholderColor,
            disabledPlaceholderColor = disabledText
        ),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier
    )
}

/**
 * Resolves the overlay scrim color from explicit theme semantics without altering global
 * [com.inktrail.reader.ui.theme.InkDesignTokens].
 *
 * - E-Ink always resolves to [Color.Transparent] (no grayscale scrim wash).
 * - Dark surfaces resolve to `48%` black; light surfaces resolve to `38%` black.
 */
@Composable
fun inkOverlayScrimColor(
    isEink: Boolean = LocalInkDesignTokens.current.isEink,
    isDark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f
): Color {
    return when {
        isEink -> Color.Transparent
        isDark -> Color.Black.copy(alpha = 0.48f)
        else -> Color.Black.copy(alpha = 0.38f)
    }
}

/**
 * Pure visual backdrop scrim for overlays.
 * Does not hold visibility state, handle clicks, intercept gestures, or manage Back/animations.
 */
@Composable
fun InkOverlayScrim(
    modifier: Modifier = Modifier,
    color: Color = inkOverlayScrimColor()
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(color)
    )
}

/**
 * Lightweight Material 3 [BasicAlertDialog] adapter backed by [InkOverlaySurface].
 *
 * Preserves standalone Android Dialog window modality, [DialogProperties], and Compose
 * CompositionLocal propagation while enforcing Paper / Dark / E-Ink border, corner, and
 * zero-shadow rules. Scrollable [text] body keeps action buttons pinned and reachable under
 * small screens, large font scales, or IME expansion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InkAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    shape: Shape = RoundedCornerShape(LocalInkDesignTokens.current.cardCornerRadius),
    containerColor: Color = LocalInkDesignTokens.current.cardBg,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    borderWidth: Dp = LocalInkDesignTokens.current.borderWidth,
    shadowElevation: Dp = if (LocalInkDesignTokens.current.isEink) 0.dp else 6.dp,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null
) {
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        properties = properties
    ) {
        InkOverlaySurface(
            shape = shape,
            containerColor = containerColor,
            contentColor = textContentColor,
            borderColor = borderColor,
            borderWidth = borderWidth,
            shadowElevation = shadowElevation,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(min = 280.dp, max = 560.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        icon()
                    }
                }

                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart
                            ) {
                                title()
                            }
                        }
                    }
                }

                if (text != null) {
                    CompositionLocalProvider(LocalContentColor provides textContentColor) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                text()
                            }
                        }
                    }
                }

                if (confirmButton != null || dismissButton != null) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dismissButton?.invoke()
                        confirmButton?.invoke()
                    }
                }
            }
        }
    }
}

/**
 * Lightweight Material 3 [DropdownMenu] adapter aligned with Paper / Dark / E-Ink tokens.
 *
 * Preserves native M3 Popup positioning, focus/dismiss behavior, and [DropdownMenuItem] DSL
 * while unifying container surface, corner shape, hairline border, and E-Ink zero-shadow rules.
 */
@Composable
fun InkDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = RoundedCornerShape(LocalInkDesignTokens.current.cardCornerRadius),
    containerColor: Color = LocalInkDesignTokens.current.cardBg,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    borderWidth: Dp = LocalInkDesignTokens.current.borderWidth,
    shadowElevation: Dp = if (LocalInkDesignTokens.current.isEink) 0.dp else 6.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val resolvedShadow = if (tokens.isEink) 0.dp else shadowElevation
    val borderStroke = if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor) else null

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        properties = properties,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = resolvedShadow,
        border = borderStroke,
        content = content
    )
}

@Composable
fun InkSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier,
    actionOnNewLine: Boolean = false,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color? = null,
    contentColor: Color? = null,
    actionColor: Color? = null,
    borderColor: Color? = null,
    borderWidth: Dp? = null
) {
    val tokens = LocalInkDesignTokens.current
    val resolvedContainerColor = containerColor ?: tokens.cardBg
    val resolvedContentColor = contentColor ?: MaterialTheme.colorScheme.onSurface
    val resolvedActionColor = actionColor ?: MaterialTheme.colorScheme.primary
    val resolvedBorderColor = borderColor ?: tokens.borderColor
    val resolvedBorderWidth = borderWidth ?: tokens.borderWidth

    if (tokens.isEink) {
        Box(
            modifier = modifier
                .padding(12.dp)
                .clip(shape)
                .border(resolvedBorderWidth, resolvedBorderColor, shape)
        ) {
            Snackbar(
                snackbarData = snackbarData,
                modifier = Modifier,
                actionOnNewLine = actionOnNewLine,
                shape = shape,
                containerColor = resolvedContainerColor,
                contentColor = resolvedContentColor,
                actionColor = resolvedActionColor,
                actionContentColor = resolvedActionColor,
                dismissActionContentColor = resolvedContentColor
            )
        }
    } else {
        Snackbar(
            snackbarData = snackbarData,
            modifier = modifier.padding(12.dp),
            actionOnNewLine = actionOnNewLine,
            shape = shape,
            containerColor = resolvedContainerColor,
            contentColor = resolvedContentColor,
            actionColor = resolvedActionColor,
            actionContentColor = resolvedActionColor,
            dismissActionContentColor = resolvedContentColor
        )
    }
}
