package com.inktrail.reader.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.inktrail.reader.domain.model.ReaderTheme

private val LightColorScheme = lightColorScheme(
    primary = InkPrimary,
    onPrimary = InkOnPrimary,
    primaryContainer = InkPrimaryContainer,
    onPrimaryContainer = InkOnPrimaryContainer,
    secondary = InkSecondary,
    secondaryContainer = InkSecondaryContainer,
    onSecondaryContainer = InkOnSecondaryContainer,
    tertiary = InkSealRed,
    onTertiary = Color.White,
    background = InkPaperBg,
    onBackground = InkTextPrimary,
    surface = InkPaperSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = InkPaperSurfaceVariant,
    onSurfaceVariant = InkTextSecondary,
    outlineVariant = InkOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = InkNightPrimary,
    onPrimary = Color(0xFF0A1D33),
    primaryContainer = InkNightPrimaryContainer,
    onPrimaryContainer = Color(0xFFD5E6FA),
    secondary = Color(0xFFC5B6A2),
    secondaryContainer = Color(0xFF383128),
    onSecondaryContainer = Color(0xFFEDE2D3),
    tertiary = InkNightSealRed,
    onTertiary = Color(0xFF2B0E0A),
    background = InkNightBg,
    onBackground = InkNightTextPrimary,
    surface = InkNightSurface,
    onSurface = InkNightTextPrimary,
    surfaceVariant = InkNightSurfaceVariant,
    onSurfaceVariant = InkNightTextSecondary,
    outlineVariant = InkNightOutline
)

private val EinkColorScheme = lightColorScheme(
    primary = EinkPrimary,
    onPrimary = EinkOnPrimary,
    primaryContainer = EinkPrimaryContainer,
    onPrimaryContainer = EinkPrimary,
    secondary = EinkPrimary,
    onSecondary = EinkOnPrimary,
    secondaryContainer = EinkSurfaceVariant,
    onSecondaryContainer = EinkPrimary,
    tertiary = EinkPrimary,
    onTertiary = EinkOnPrimary,
    background = EinkBg,
    onBackground = EinkPrimary,
    surface = EinkSurface,
    onSurface = EinkPrimary,
    surfaceVariant = EinkSurfaceVariant,
    onSurfaceVariant = EinkTextSecondary,
    outline = EinkOutline,
    outlineVariant = EinkOutline
)

/**
 * Unified Readest-aligned surface hierarchy (`window -> view -> card`) and E-Ink adaptation tokens.
 */
@Immutable
data class InkDesignTokens(
    val windowBg: Color,
    val viewBg: Color,
    val cardBg: Color,
    val cardAltBg: Color,
    val borderColor: Color,
    val borderWidth: Dp,
    val cardCornerRadius: Dp,
    val pillCornerRadius: Dp,
    val shadowElevation: Dp,
    val isEink: Boolean
)

val LocalInkDesignTokens = staticCompositionLocalOf {
    InkDesignTokens(
        windowBg = InkPaperBg,
        viewBg = InkPaperBg,
        cardBg = InkPaperSurface,
        cardAltBg = InkPaperSurfaceVariant,
        borderColor = InkOutline,
        borderWidth = 0.8.dp,
        cardCornerRadius = 18.dp,
        pillCornerRadius = 24.dp,
        shadowElevation = 2.dp,
        isEink = false
    )
}

@Immutable
data class ReaderPalette(
    val theme: ReaderTheme,
    val background: Color,
    val surface: Color,
    val cardAlt: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val sealAccent: Color,
    val focusLineBackground: Color,
    val divider: Color,
    val inactiveTrack: Color,
    val isEink: Boolean
)

fun ReaderTheme.toPalette(forceEink: Boolean = false): ReaderPalette {
    val isEink = forceEink || this == ReaderTheme.E_INK
    if (isEink) {
        return ReaderPalette(
            theme = ReaderTheme.E_INK,
            background = EinkBg,
            surface = EinkSurface,
            cardAlt = EinkSurfaceVariant,
            primaryText = EinkPrimary,
            secondaryText = EinkTextSecondary,
            accent = EinkPrimary,
            sealAccent = EinkPrimary,
            focusLineBackground = Color(0x16000000),
            divider = EinkOutline,
            inactiveTrack = Color(0x3D000000),
            isEink = true
        )
    }
    val bg = Color(backgroundHex)
    val surf = Color(surfaceHex)
    val text = Color(primaryTextHex)
    val subText = Color(secondaryTextHex)
    val acc = Color(accentHex)
    return ReaderPalette(
        theme = this,
        background = bg,
        surface = surf,
        cardAlt = if (isDark) Color(0xFF282E3A) else Color(0xFFE9E4D8),
        primaryText = text,
        secondaryText = subText,
        accent = acc,
        sealAccent = if (isDark) InkNightSealRed else InkSealRed,
        focusLineBackground = if (isDark) Color(0x24FFFFFF) else Color(0x11000000),
        divider = if (isDark) Color(0x26FFFFFF) else Color(0x16000000),
        inactiveTrack = if (isDark) Color(0x33FFFFFF) else Color(0x1E000000),
        isEink = false
    )
}

@Composable
fun InkTrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDynamicColor: Boolean = false,
    einkMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    val colorScheme: ColorScheme = when {
        einkMode -> EinkColorScheme
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val tokens = when {
        einkMode -> InkDesignTokens(
            windowBg = EinkBg,
            viewBg = EinkBg,
            cardBg = EinkSurface,
            cardAltBg = EinkSurfaceVariant,
            borderColor = EinkOutline,
            borderWidth = 1.dp,
            cardCornerRadius = 12.dp,
            pillCornerRadius = 18.dp,
            shadowElevation = 0.dp,
            isEink = true
        )
        else -> InkDesignTokens(
            windowBg = colorScheme.background,
            viewBg = colorScheme.background,
            cardBg = colorScheme.surface,
            cardAltBg = colorScheme.surfaceVariant,
            borderColor = colorScheme.outlineVariant,
            borderWidth = 0.8.dp,
            cardCornerRadius = 18.dp,
            pillCornerRadius = 24.dp,
            shadowElevation = 2.dp,
            isEink = false
        )
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = einkMode || !darkTheme
            controller.isAppearanceLightNavigationBars = einkMode || !darkTheme
        }
    }

    CompositionLocalProvider(LocalInkDesignTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
