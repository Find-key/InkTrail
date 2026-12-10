package com.inktrail.reader.ui.theme

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    outlineVariant = InkOutline,
    error = InkError,
    onError = Color.White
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
    outlineVariant = InkNightOutline,
    error = InkNightError,
    onError = Color(0xFF370B08)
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
    outlineVariant = EinkOutline,
    error = EinkPrimary,
    onError = EinkOnPrimary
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
    val onAccent: Color,
    val sealAccent: Color,
    val error: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
    val scrim: Color,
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
            onAccent = EinkOnPrimary,
            sealAccent = EinkPrimary,
            error = EinkPrimary,
            disabledContainer = EinkSurfaceVariant,
            disabledContent = EinkDisabledContent,
            scrim = Color.Transparent,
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
        cardAlt = if (this == ReaderTheme.OLED_BLACK) Color(0xFF1C2028) else if (isDark) Color(0xFF282E3A) else Color(0xFFE9E4D8),
        primaryText = text,
        secondaryText = subText,
        accent = acc,
        onAccent = if (isDark) Color(0xFF0A1D33) else Color.White,
        sealAccent = if (isDark) InkNightSealRed else InkSealRed,
        error = if (isDark) InkNightError else InkError,
        disabledContainer = if (isDark) text.copy(alpha = 0.14f) else text.copy(alpha = 0.10f),
        disabledContent = text.copy(alpha = 0.62f),
        scrim = Color.Black.copy(alpha = if (isDark) 0.48f else 0.38f),
        focusLineBackground = if (isDark) Color(0x24FFFFFF) else Color(0x11000000),
        divider = if (isDark) InkNightDivider else InkDivider,
        inactiveTrack = if (isDark) Color(0x33FFFFFF) else Color(0x1E000000),
        isEink = false
    )
}

/**
 * Projects this [ReaderPalette] into scoped [InkDesignTokens] so reusable UI primitives inside the
 * reader never inherit conflicting host window/surface/border tokens.
 */
fun ReaderPalette.toInkDesignTokens(): InkDesignTokens {
    return InkDesignTokens(
        windowBg = background,
        viewBg = background,
        cardBg = surface,
        cardAltBg = cardAlt,
        borderColor = divider,
        borderWidth = if (isEink) 1.dp else 0.8.dp,
        cardCornerRadius = if (isEink) 12.dp else 18.dp,
        pillCornerRadius = if (isEink) 18.dp else 24.dp,
        shadowElevation = if (isEink) 0.dp else 2.dp,
        isEink = isEink
    )
}

/**
 * Zero-allocation no-op indication used in E-Ink mode to suppress ripple transitions.
 */
object InkNoOpIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun hashCode(): Int = -1

    override fun equals(other: Any?): Boolean = other === this
}

@Composable
fun rememberInkIndication(isEink: Boolean): Indication {
    val current = LocalIndication.current
    return if (isEink) InkNoOpIndication else current
}

/**
 * Derives a Material 3 [ColorScheme] scoped to the active [ReaderPalette] so M3 components
 * rendered inside the reader never inherit conflicting host polarity.
 */
fun ReaderPalette.toMaterialColorScheme(): ColorScheme {
    return if (theme.isDark && !isEink) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = primaryText,
            secondary = secondaryText,
            onSecondary = background,
            secondaryContainer = cardAlt,
            onSecondaryContainer = primaryText,
            tertiary = sealAccent,
            onTertiary = Color(0xFF2B0E0A),
            background = background,
            onBackground = primaryText,
            surface = surface,
            onSurface = primaryText,
            surfaceVariant = cardAlt,
            onSurfaceVariant = secondaryText,
            outline = divider,
            outlineVariant = divider,
            error = error,
            onError = Color(0xFF370B08),
            errorContainer = error.copy(alpha = 0.20f),
            onErrorContainer = error,
            scrim = scrim
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = primaryText,
            secondary = secondaryText,
            onSecondary = surface,
            secondaryContainer = cardAlt,
            onSecondaryContainer = primaryText,
            tertiary = sealAccent,
            onTertiary = Color.White,
            background = background,
            onBackground = primaryText,
            surface = surface,
            onSurface = primaryText,
            surfaceVariant = cardAlt,
            onSurfaceVariant = secondaryText,
            outline = divider,
            outlineVariant = divider,
            error = error,
            onError = Color.White,
            errorContainer = error.copy(alpha = 0.14f),
            onErrorContainer = error,
            scrim = scrim
        )
    }
}

@Immutable
data class SystemBarSpec(
    val lightStatusBars: Boolean,
    val lightNavigationBars: Boolean,
    val statusBarVisible: Boolean = true,
    val navBarContrastEnforced: Boolean = true,
    val legacyStatusBarColor: Int = android.graphics.Color.TRANSPARENT,
    val legacyNavBarColor: Int = android.graphics.Color.TRANSPARENT,
    val immersiveBehavior: Boolean = false,
    val screenBrightness: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
)

/**
 * Single host-owned coordinator for system bars and reader window brightness within a Compose tree.
 * Only the currently active foreground owner may push specs, preventing exiting destinations from
 * clobbering a newer foreground reader or updated host theme.
 */
class SystemBarCoordinator(
    private val view: View
) {
    private val initialBrightness: Float =
        (view.context as? Activity)?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    private var hasNavHost: Boolean = false
    private var foregroundNavOwnerId: String? = null
    private var isNavOwnerReader: Boolean = false
    private val readerSpecs = LinkedHashMap<String, SystemBarSpec>()
    private var hostSpec: SystemBarSpec? = null
    private var lastAppliedSpec: SystemBarSpec? = null

    fun defaultHostBrightness(): Float = initialBrightness

    fun syncNavOwner(ownerId: String?, isReader: Boolean) {
        hasNavHost = true
        foregroundNavOwnerId = ownerId
        isNavOwnerReader = isReader
        reconcileAndApply()
    }

    fun updateReaderSpec(ownerId: String, spec: SystemBarSpec) {
        if (readerSpecs[ownerId] == spec) {
            reconcileAndApply()
            return
        }
        readerSpecs[ownerId] = spec
        reconcileAndApply()
    }

    fun clearReaderSpec(ownerId: String) {
        if (readerSpecs.remove(ownerId) != null) {
            reconcileAndApply()
        }
    }

    fun updateHostSpec(spec: SystemBarSpec?) {
        hostSpec = spec
        reconcileAndApply()
    }

    private fun reconcileAndApply() {
        val target = resolveSpec() ?: return
        if (target == lastAppliedSpec) return
        val window = (view.context as? Activity)?.window ?: return
        applySystemBarSpec(window = window, view = view, spec = target, previous = lastAppliedSpec)
        lastAppliedSpec = target
    }

    private fun resolveSpec(): SystemBarSpec? {
        if (hasNavHost) {
            if (!isNavOwnerReader) {
                return hostSpec
            }
            return foregroundNavOwnerId?.let { readerSpecs[it] }
        }
        return readerSpecs.values.lastOrNull() ?: hostSpec
    }
}

val LocalSystemBarCoordinator = staticCompositionLocalOf<SystemBarCoordinator?> { null }

internal fun applySystemBarSpec(
    window: Window,
    view: View,
    spec: SystemBarSpec,
    previous: SystemBarSpec?
) {
    val controller = WindowCompat.getInsetsController(window, view)
    controller.systemBarsBehavior = if (spec.immersiveBehavior) {
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
        WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
    }
    controller.isAppearanceLightStatusBars = spec.lightStatusBars
    controller.isAppearanceLightNavigationBars = spec.lightNavigationBars
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = spec.navBarContrastEnforced
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = spec.legacyStatusBarColor
            window.navigationBarColor = spec.legacyNavBarColor
        }
    }
    if (previous == null || previous.statusBarVisible != spec.statusBarVisible) {
        if (spec.statusBarVisible) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
    }
    val lp = window.attributes
    if (lp.screenBrightness != spec.screenBrightness) {
        lp.screenBrightness = spec.screenBrightness
        window.attributes = lp
    }
}

@Composable
fun InkTrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDynamicColor: Boolean = false,
    einkMode: Boolean = false,
    manageSystemBars: Boolean = true,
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

    val coordinator = remember(view) {
        if (view.isInEditMode) null else SystemBarCoordinator(view)
    }
    val hostSystemBarSpec = if (manageSystemBars && coordinator != null) {
        val useLightIcons = einkMode || !darkTheme
        val legacyNavColor = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (einkMode) {
                EinkBg.toArgb()
            } else if (darkTheme) {
                InkNightBg.toArgb()
            } else {
                android.graphics.Color.TRANSPARENT
            }
        } else {
            android.graphics.Color.TRANSPARENT
        }
        SystemBarSpec(
            lightStatusBars = useLightIcons,
            lightNavigationBars = useLightIcons,
            statusBarVisible = true,
            navBarContrastEnforced = !einkMode && !darkTheme,
            legacyStatusBarColor = android.graphics.Color.TRANSPARENT,
            legacyNavBarColor = legacyNavColor,
            immersiveBehavior = false,
            screenBrightness = coordinator.defaultHostBrightness()
        )
    } else {
        null
    }

    CompositionLocalProvider(LocalSystemBarCoordinator provides coordinator) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography
        ) {
            @OptIn(ExperimentalMaterial3Api::class)
            val resolvedRippleConfig = if (einkMode) null else LocalRippleConfiguration.current
            @OptIn(ExperimentalMaterial3Api::class)
            CompositionLocalProvider(
                LocalInkDesignTokens provides tokens,
                LocalIndication provides rememberInkIndication(isEink = einkMode),
                LocalRippleConfiguration provides resolvedRippleConfig,
                content = content
            )
        }
        if (coordinator != null) {
            SideEffect {
                coordinator.updateHostSpec(hostSystemBarSpec)
            }
        }
    }
}
