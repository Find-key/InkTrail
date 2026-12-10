package com.inktrail.reader.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inktrail.reader.ui.theme.EinkBg
import com.inktrail.reader.ui.theme.EinkDisabledContent
import com.inktrail.reader.ui.theme.EinkOnPrimary
import com.inktrail.reader.ui.theme.EinkOutline
import com.inktrail.reader.ui.theme.EinkPrimary
import com.inktrail.reader.ui.theme.EinkSurfaceVariant
import com.inktrail.reader.ui.theme.LocalInkDesignTokens

internal val InkMinimumTouchSize: Dp = 48.dp

internal fun inkDisabledContentColor(isEink: Boolean, baseColor: Color): Color =
    if (isEink) EinkDisabledContent else baseColor.copy(alpha = 0.62f)

internal fun inkDisabledContainerColor(isEink: Boolean, anchorTextColor: Color): Color =
    if (isEink) {
        EinkSurfaceVariant
    } else {
        anchorTextColor.copy(alpha = if (anchorTextColor.luminance() > 0.5f) 0.14f else 0.10f)
    }

/**
 * Ensures an accessible outer touch target of at least [minTouchSize] without vertically bloating
 * compact visual pills or breaking caller-supplied fixed widths (e.g., `Modifier.weight(1f)`).
 */
@Composable
private fun InkTouchTargetBox(
    modifier: Modifier = Modifier,
    minTouchSize: Dp = InkMinimumTouchSize,
    interactiveModifier: Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier.then(interactiveModifier)
    ) { measurables, constraints ->
        val minPx = minTouchSize.roundToPx()
        val childConstraints = constraints.copy(
            minHeight = if (constraints.hasFixedHeight) constraints.minHeight else 0
        )
        val placeable = measurables.first().measure(childConstraints)
        val layoutWidth = maxOf(placeable.width, minPx, constraints.minWidth)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutHeight = maxOf(placeable.height, minPx, constraints.minHeight)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(layoutWidth, layoutHeight) {
            placeable.placeRelative(
                x = (layoutWidth - placeable.width) / 2,
                y = (layoutHeight - placeable.height) / 2
            )
        }
    }
}

/**
 * Readest-inspired boxed container (`window -> view -> card`) with disciplined 1px hairline border
 * and zero heavy drop shadows. Works across both app-level MaterialTheme and ReaderPalette scopes.
 */
@Composable
fun InkBoxedGroup(
    modifier: Modifier = Modifier,
    sectionTitle: String? = null,
    containerColor: Color = LocalInkDesignTokens.current.cardBg,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    titleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    cornerRadius: Dp = LocalInkDesignTokens.current.cardCornerRadius,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(cornerRadius)

    Column(modifier = modifier.fillMaxWidth()) {
        if (!sectionTitle.isNullOrBlank()) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                modifier = Modifier
                    .padding(start = 4.dp, bottom = 6.dp)
                    .semantics { heading() }
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(containerColor)
                .border(tokens.borderWidth, borderColor, shape),
            content = content
        )
    }
}

/**
 * Hairline divider aligned inside [InkBoxedGroup] rows.
 */
@Composable
fun InkGroupDivider(
    color: Color = LocalInkDesignTokens.current.borderColor,
    insetStart: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val tokens = LocalInkDesignTokens.current
    HorizontalDivider(
        color = color.copy(alpha = if (tokens.isEink) 0.45f else 0.7f),
        thickness = 0.7.dp,
        modifier = modifier.padding(start = insetStart)
    )
}

@Composable
private fun InkRowContent(
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    titleColor: Color,
    subtitleColor: Color,
    iconTint: Color,
    trailing: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = InkMinimumTouchSize)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = if (trailing != null) 12.dp else 0.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor
                )
            }
        }

        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailing
            )
        }
    }
}

/**
 * Adwaita / Readest-inspired `ActionRow` anatomy:
 * optional prefix icon -> title & optional subtitle -> trailing accessory slot.
 *
 * Interactive descendants in [trailing] (for example an independent secondary action button)
 * maintain separate Compose clickable subtrees so row clicks and trailing button clicks never collide.
 */
@Composable
fun InkActionRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledTitleColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, titleColor),
    disabledSubtitleColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, subtitleColor),
    disabledIconTint: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, iconTint),
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val resolvedTitleColor: Color
    val resolvedSubtitleColor: Color
    val resolvedIconTint: Color
    val rowModifier: Modifier

    if (onClick == null) {
        resolvedTitleColor = titleColor
        resolvedSubtitleColor = subtitleColor
        resolvedIconTint = iconTint
        rowModifier = modifier.semantics(mergeDescendants = true) {}
    } else {
        resolvedTitleColor = if (enabled) titleColor else disabledTitleColor
        resolvedSubtitleColor = if (enabled) subtitleColor else disabledSubtitleColor
        resolvedIconTint = if (enabled) iconTint else disabledIconTint
        rowModifier = modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
    }

    InkRowContent(
        title = title,
        subtitle = subtitle,
        icon = icon,
        titleColor = resolvedTitleColor,
        subtitleColor = resolvedSubtitleColor,
        iconTint = resolvedIconTint,
        trailing = trailing,
        modifier = rowModifier
    )
}

/**
 * Compact switch row adhering to [InkActionRow] geometry, single-node `Role.Switch` semantics,
 * and Light / Dark / E-Ink contrast contracts.
 */
@Composable
fun InkSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onAccentColor: Color = MaterialTheme.colorScheme.onPrimary,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    disabledContainerColor: Color = inkDisabledContainerColor(LocalInkDesignTokens.current.isEink, titleColor),
    disabledContentColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, titleColor),
    disabledSubtitleColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, subtitleColor)
) {
    val tokens = LocalInkDesignTokens.current
    val resolvedTitleColor = if (enabled) titleColor else disabledContentColor
    val resolvedSubtitleColor = if (enabled) subtitleColor else disabledSubtitleColor
    val resolvedIconTint = when {
        !enabled -> disabledContentColor
        checked -> accentColor
        else -> subtitleColor
    }

    val switchColors = if (tokens.isEink) {
        SwitchDefaults.colors(
            checkedThumbColor = EinkOnPrimary,
            checkedTrackColor = EinkPrimary,
            checkedBorderColor = EinkPrimary,
            uncheckedThumbColor = EinkPrimary,
            uncheckedTrackColor = EinkBg,
            uncheckedBorderColor = EinkOutline,
            disabledCheckedThumbColor = EinkBg,
            disabledCheckedTrackColor = EinkDisabledContent,
            disabledCheckedBorderColor = EinkDisabledContent,
            disabledUncheckedThumbColor = EinkDisabledContent,
            disabledUncheckedTrackColor = EinkSurfaceVariant,
            disabledUncheckedBorderColor = EinkDisabledContent
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = onAccentColor,
            checkedTrackColor = accentColor,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = subtitleColor,
            uncheckedTrackColor = surfaceColor,
            uncheckedBorderColor = subtitleColor.copy(alpha = 0.55f),
            disabledCheckedThumbColor = disabledContentColor,
            disabledCheckedTrackColor = disabledContainerColor,
            disabledCheckedBorderColor = borderColor,
            disabledUncheckedThumbColor = disabledContentColor,
            disabledUncheckedTrackColor = surfaceColor,
            disabledUncheckedBorderColor = borderColor
        )
    }

    InkRowContent(
        title = title,
        subtitle = subtitle,
        icon = icon,
        titleColor = resolvedTitleColor,
        subtitleColor = resolvedSubtitleColor,
        iconTint = resolvedIconTint,
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        ),
        trailing = {
            // `onCheckedChange = null` delegates toggle handling and accessibility semantics
            // cleanly to the parent row while rendering enabled/disabled Switch visuals.
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = switchColors
            )
        }
    )
}

/**
 * ReadYou-inspired capsule filter chip avoiding M3 `Surface(onClick)` + `border` double-box quirk,
 * exposing `Role.Tab` + selection/enabled semantics and a 48dp minimum touch cushion.
 */
@Composable
fun InkFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    unselectedContainerColor: Color = LocalInkDesignTokens.current.cardBg,
    unselectedContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    disabledContainerColor: Color = inkDisabledContainerColor(LocalInkDesignTokens.current.isEink, unselectedContentColor),
    disabledContentColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, unselectedContentColor),
    leadingIcon: ImageVector? = null
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(tokens.pillCornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val bg = when {
        !enabled -> disabledContainerColor
        selected && tokens.isEink -> EinkPrimary
        selected -> selectedContainerColor
        else -> unselectedContainerColor
    }
    val fg = when {
        !enabled -> disabledContentColor
        selected && tokens.isEink -> EinkOnPrimary
        selected -> selectedContentColor
        else -> unselectedContentColor
    }
    val strokeColor = when {
        !enabled && tokens.isEink -> EinkDisabledContent
        !enabled -> borderColor
        tokens.isEink -> EinkOutline
        selected -> selectedContentColor.copy(alpha = 0.28f)
        else -> borderColor
    }

    InkTouchTargetBox(
        modifier = modifier,
        interactiveModifier = Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.Tab,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .border(tokens.borderWidth, strokeColor, shape)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Readest header circular ghost button (tier 1 chrome button) with 48dp touch area around the
 * compact circular visual container.
 */
@Composable
fun InkGhostIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    containerColor: Color = Color.Transparent,
    activeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    disabledContainerColor: Color = Color.Transparent,
    disabledTint: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, tint),
    size: Dp = 38.dp
) {
    val tokens = LocalInkDesignTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val bg = when {
        !enabled -> disabledContainerColor
        active && tokens.isEink -> EinkPrimary
        active -> activeContainerColor
        else -> containerColor
    }
    val iconColor = when {
        !enabled -> disabledTint
        active && tokens.isEink -> EinkOnPrimary
        active -> activeTint
        else -> tint
    }
    val strokeColor = when {
        !enabled && tokens.isEink -> disabledTint
        else -> borderColor
    }

    InkTouchTargetBox(
        modifier = modifier,
        interactiveModifier = Modifier
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
    ) {
        val base = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
        val bordered = if (tokens.isEink) {
            base.border(1.dp, strokeColor, CircleShape)
        } else {
            base
        }

        Box(
            modifier = bordered.indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

enum class InkButtonTier {
    PRIMARY,
    SECONDARY,
    GHOST
}

/**
 * Three-tier Readest button hierarchy (Accent Primary CTA, Flat Secondary, Pill Ghost)
 * preserving compact pill proportions inside a minimum 48dp accessible hit target.
 */
@Composable
fun InkTieredButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tier: InkButtonTier = InkButtonTier.SECONDARY,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    onPrimaryColor: Color = MaterialTheme.colorScheme.onPrimary,
    secondaryContainerColor: Color = LocalInkDesignTokens.current.cardAltBg,
    secondaryContentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    disabledContainerColor: Color = inkDisabledContainerColor(LocalInkDesignTokens.current.isEink, secondaryContentColor),
    disabledContentColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, secondaryContentColor)
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(tokens.pillCornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val bg = when {
        !enabled && tier == InkButtonTier.GHOST -> Color.Transparent
        !enabled -> disabledContainerColor
        tier == InkButtonTier.PRIMARY -> primaryColor
        tier == InkButtonTier.SECONDARY -> secondaryContainerColor
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> disabledContentColor
        tier == InkButtonTier.PRIMARY -> onPrimaryColor
        else -> secondaryContentColor
    }
    val strokeColor = when {
        !enabled && tokens.isEink -> EinkDisabledContent
        else -> borderColor
    }

    InkTouchTargetBox(
        modifier = modifier,
        interactiveModifier = Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    ) {
        val base = Modifier
            .clip(shape)
            .background(bg)
        val withBorder = when {
            tokens.isEink && tier != InkButtonTier.GHOST -> base.border(1.dp, strokeColor, shape)
            tier == InkButtonTier.SECONDARY -> base.border(0.8.dp, strokeColor, shape)
            else -> base
        }

        Box(
            modifier = withBorder
                .indication(interactionSource, LocalIndication.current)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
