package com.inktrail.reader.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.inktrail.reader.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ReaderPaletteTest {

    @Test
    fun `every reader theme provides accessible semantic contrast for accent error and disabled states`() {
        ReaderTheme.entries.forEach { theme ->
            val palette = theme.toPalette()

            val bodyContrast = contrastRatio(palette.primaryText, palette.background)
            assertTrue(
                "${theme.name} primaryText/background contrast=$bodyContrast should be >= 7.0",
                bodyContrast >= 7.0
            )

            val onAccentContrast = contrastRatio(palette.onAccent, palette.accent)
            assertTrue(
                "${theme.name} onAccent/accent contrast=$onAccentContrast should be >= 4.5",
                onAccentContrast >= 4.5
            )

            val errorContrast = contrastRatio(palette.error, palette.surface)
            assertTrue(
                "${theme.name} error/surface contrast=$errorContrast should be >= 4.5",
                errorContrast >= 4.5
            )

            val errorBgContrast = contrastRatio(palette.error, palette.background)
            assertTrue(
                "${theme.name} error/background contrast=$errorBgContrast should be >= 4.5",
                errorBgContrast >= 4.5
            )

            val accentSurfaceContrast = contrastRatio(palette.accent, palette.surface)
            assertTrue(
                "${theme.name} accent/surface contrast=$accentSurfaceContrast should be >= 4.5",
                accentSurfaceContrast >= 4.5
            )

            val accentBgContrast = contrastRatio(palette.accent, palette.background)
            assertTrue(
                "${theme.name} accent/background contrast=$accentBgContrast should be >= 4.5",
                accentBgContrast >= 4.5
            )

            val secondarySurfaceContrast = contrastRatio(palette.secondaryText, palette.surface)
            assertTrue(
                "${theme.name} secondaryText/surface contrast=$secondarySurfaceContrast should be >= 4.5",
                secondarySurfaceContrast >= 4.5
            )

            val secondaryBgContrast = contrastRatio(palette.secondaryText, palette.background)
            assertTrue(
                "${theme.name} secondaryText/background contrast=$secondaryBgContrast should be >= 4.5",
                secondaryBgContrast >= 4.5
            )

            val effectiveDisabledBg = palette.disabledContainer.compositeOver(palette.surface)
            val effectiveDisabledFg = palette.disabledContent.compositeOver(effectiveDisabledBg)
            val disabledContrast = contrastRatio(effectiveDisabledFg, effectiveDisabledBg)
            assertTrue(
                "${theme.name} disabledContent/disabledContainer contrast=$disabledContrast should be >= 3.0",
                disabledContrast >= 3.0
            )
        }
    }

    @Test
    fun `forceEink overrides dark and light paper palettes with high contrast monochrome tokens`() {
        val palette = ReaderTheme.OLED_BLACK.toPalette(forceEink = true)

        assertTrue(palette.isEink)
        assertEquals(ReaderTheme.E_INK, palette.theme)
        assertEquals(EinkBg, palette.background)
        assertEquals(EinkSurface, palette.surface)
        assertEquals(EinkPrimary, palette.accent)
        assertEquals(EinkOnPrimary, palette.onAccent)
        assertEquals(EinkPrimary, palette.error)
        assertEquals(Color.Transparent, palette.scrim)
        assertFalse(palette.theme.isDark)
    }

    @Test
    fun `toMaterialColorScheme aligns M3 colors with active ReaderPalette without cross-polarity leaks`() {
        listOf(ReaderTheme.PAPER_WHITE, ReaderTheme.DEEP_NIGHT, ReaderTheme.OLED_BLACK, ReaderTheme.E_INK)
            .forEach { theme ->
                val palette = theme.toPalette()
                val scheme = palette.toMaterialColorScheme()

                assertEquals(palette.background, scheme.background)
                assertEquals(palette.surface, scheme.surface)
                assertEquals(palette.primaryText, scheme.onBackground)
                assertEquals(palette.primaryText, scheme.onSurface)
                assertEquals(palette.accent, scheme.primary)
                assertEquals(palette.onAccent, scheme.onPrimary)
                assertEquals(palette.error, scheme.error)
                assertEquals(palette.scrim, scheme.scrim)
            }
    }

    @Test
    fun `toInkDesignTokens maps every token field across all six reader themes without host leaks`() {
        ReaderTheme.entries.forEach { theme ->
            val palette = theme.toPalette()
            val tokens = palette.toInkDesignTokens()

            assertEquals("${theme.name} windowBg", palette.background, tokens.windowBg)
            assertEquals("${theme.name} viewBg", palette.background, tokens.viewBg)
            assertEquals("${theme.name} cardBg", palette.surface, tokens.cardBg)
            assertEquals("${theme.name} cardAltBg", palette.cardAlt, tokens.cardAltBg)
            assertEquals("${theme.name} borderColor", palette.divider, tokens.borderColor)
            assertEquals("${theme.name} isEink", palette.isEink, tokens.isEink)

            if (palette.isEink) {
                assertEquals(1.dp, tokens.borderWidth)
                assertEquals(12.dp, tokens.cardCornerRadius)
                assertEquals(18.dp, tokens.pillCornerRadius)
                assertEquals(0.dp, tokens.shadowElevation)
            } else {
                assertEquals(0.8.dp, tokens.borderWidth)
                assertEquals(18.dp, tokens.cardCornerRadius)
                assertEquals(24.dp, tokens.pillCornerRadius)
                assertEquals(2.dp, tokens.shadowElevation)
            }
        }

        // Verify dark paper themes never inherit light host surfaces or borders
        listOf(ReaderTheme.DEEP_NIGHT, ReaderTheme.OLED_BLACK).forEach { darkPaper ->
            val darkTokens = darkPaper.toPalette().toInkDesignTokens()
            assertFalse(darkTokens.isEink)
            assertNotEquals(InkPaperBg, darkTokens.windowBg)
            assertNotEquals(InkPaperBg, darkTokens.viewBg)
            assertNotEquals(InkPaperSurface, darkTokens.cardBg)
            assertNotEquals(InkOutline, darkTokens.borderColor)
        }

        // Verify light paper themes never inherit night host surfaces or borders
        listOf(ReaderTheme.PAPER_WHITE, ReaderTheme.PARCHMENT, ReaderTheme.EYE_CARE_GREEN).forEach { lightPaper ->
            val lightTokens = lightPaper.toPalette().toInkDesignTokens()
            assertFalse(lightTokens.isEink)
            assertNotEquals(InkNightBg, lightTokens.windowBg)
            assertNotEquals(InkNightBg, lightTokens.viewBg)
            assertNotEquals(InkNightSurface, lightTokens.cardBg)
            assertNotEquals(InkNightOutline, lightTokens.borderColor)
        }

        // Verify forced E-Ink over dark paper emits crisp E-Ink tokens
        val forcedEinkTokens = ReaderTheme.OLED_BLACK.toPalette(forceEink = true).toInkDesignTokens()
        assertTrue(forcedEinkTokens.isEink)
        assertEquals(EinkBg, forcedEinkTokens.windowBg)
        assertEquals(EinkBg, forcedEinkTokens.viewBg)
        assertEquals(EinkSurface, forcedEinkTokens.cardBg)
        assertEquals(EinkSurfaceVariant, forcedEinkTokens.cardAltBg)
        assertEquals(EinkOutline, forcedEinkTokens.borderColor)
        assertEquals(0.dp, forcedEinkTokens.shadowElevation)

        // Sanity-check singleton no-op indication equality
        assertEquals(InkNoOpIndication, InkNoOpIndication)
    }

    private fun Color.compositeOver(backdrop: Color): Color {
        val a = alpha
        val invA = 1f - a
        return Color(
            red = red * a + backdrop.red * invA,
            green = green * a + backdrop.green * invA,
            blue = blue * a + backdrop.blue * invA,
            alpha = 1f
        )
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val fg = if (foreground.alpha < 1f) foreground.compositeOver(background) else foreground
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(background)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }
}
