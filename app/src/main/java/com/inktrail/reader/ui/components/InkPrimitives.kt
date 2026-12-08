package com.inktrail.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inktrail.reader.ui.theme.LocalInkDesignTokens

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
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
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
    insetStart: Dp = 16.dp
) {
    HorizontalDivider(
        color = color.copy(alpha = if (LocalInkDesignTokens.current.isEink) 0.35f else 0.7f),
        thickness = 0.7.dp,
        modifier = Modifier.padding(start = insetStart)
    )
}

/**
 * Adwaita / Readest-inspired `ActionRow` anatomy:
 * optional prefix icon -> title & optional subtitle -> trailing accessory slot.
 */
@Composable
fun InkActionRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val clickableMod = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    Row(
        modifier = clickableMod
            .fillMaxWidth()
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
 * Compact switch row adhering to [InkActionRow] geometry and E-Ink high contrast.
 */
@Composable
fun InkSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    surfaceColor: Color = MaterialTheme.colorScheme.surface
) {
    val isEink = LocalInkDesignTokens.current.isEink
    InkActionRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        iconTint = if (checked) accentColor else subtitleColor,
        modifier = modifier,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = if (isEink) {
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color.Black,
                        checkedBorderColor = Color.Black,
                        uncheckedThumbColor = Color.Black,
                        uncheckedTrackColor = Color.White,
                        uncheckedBorderColor = Color.Black
                    )
                } else {
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentColor,
                        uncheckedBorderColor = subtitleColor.copy(alpha = 0.4f),
                        uncheckedTrackColor = surfaceColor
                    )
                }
            )
        }
    )
}

/**
 * ReadYou-inspired capsule filter chip avoiding M3 `Surface(onClick)` + `border` double-box quirk.
 */
@Composable
fun InkFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    unselectedContainerColor: Color = LocalInkDesignTokens.current.cardBg,
    unselectedContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    leadingIcon: ImageVector? = null
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(tokens.pillCornerRadius)
    val bg = when {
        selected && tokens.isEink -> Color.Black
        selected -> selectedContainerColor
        else -> unselectedContainerColor
    }
    val fg = when {
        selected && tokens.isEink -> Color.White
        selected -> selectedContentColor
        else -> unselectedContentColor
    }
    val strokeColor = when {
        tokens.isEink -> Color.Black
        selected -> selectedContentColor.copy(alpha = 0.28f)
        else -> borderColor
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(tokens.borderWidth, strokeColor, shape)
            .clickable(role = Role.Tab, onClick = onClick)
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

/**
 * Readest header circular ghost button (tier 1 chrome button).
 */
@Composable
fun InkGhostIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    containerColor: Color = Color.Transparent,
    activeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = LocalInkDesignTokens.current.borderColor,
    size: Dp = 38.dp
) {
    val tokens = LocalInkDesignTokens.current
    val bg = when {
        active && tokens.isEink -> Color.Black
        active -> activeContainerColor
        else -> containerColor
    }
    val iconColor = when {
        active && tokens.isEink -> Color.White
        active -> activeTint
        else -> tint
    }
    val base = modifier
        .size(size)
        .clip(CircleShape)
        .background(bg)

    val bordered = if (tokens.isEink) {
        base.border(1.dp, borderColor, CircleShape)
    } else {
        base
    }

    Box(
        modifier = bordered.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

enum class InkButtonTier {
    PRIMARY,
    SECONDARY,
    GHOST
}

/**
 * Three-tier Readest button hierarchy (Accent Primary CTA, Flat Secondary, Pill Ghost).
 */
@Composable
fun InkTieredButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tier: InkButtonTier = InkButtonTier.SECONDARY,
    leadingIcon: ImageVector? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    onPrimaryColor: Color = MaterialTheme.colorScheme.onPrimary,
    secondaryContainerColor: Color = LocalInkDesignTokens.current.cardAltBg,
    secondaryContentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = LocalInkDesignTokens.current.borderColor
) {
    val tokens = LocalInkDesignTokens.current
    val shape = RoundedCornerShape(tokens.pillCornerRadius)
    val bg = when (tier) {
        InkButtonTier.PRIMARY -> primaryColor
        InkButtonTier.SECONDARY -> secondaryContainerColor
        InkButtonTier.GHOST -> Color.Transparent
    }
    val fg = when (tier) {
        InkButtonTier.PRIMARY -> onPrimaryColor
        InkButtonTier.SECONDARY -> secondaryContentColor
        InkButtonTier.GHOST -> secondaryContentColor
    }

    val base = modifier
        .clip(shape)
        .background(bg)
    val withBorder = when {
        tokens.isEink && tier != InkButtonTier.GHOST -> base.border(1.dp, borderColor, shape)
        tier == InkButtonTier.SECONDARY -> base.border(0.8.dp, borderColor, shape)
        else -> base
    }

    Box(
        modifier = withBorder
            .clickable(role = Role.Button, onClick = onClick)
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
