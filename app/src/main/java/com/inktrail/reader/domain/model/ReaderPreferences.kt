package com.inktrail.reader.domain.model

import com.inktrail.reader.engine.cleaner.TextCleanerOptions

enum class ReaderFontFamily(val displayName: String) {
    WENKAI("霞鹜文楷"),
    SERIF("经典宋体"),
    SANS("现代黑体"),
    SYSTEM("系统默认");

    companion object {
        fun fromName(name: String?): ReaderFontFamily =
            entries.firstOrNull { it.name == name } ?: WENKAI
    }
}

enum class PageTurnMode(val displayName: String) {
    SLIDE("平滑平移"),
    COVER("覆盖翻页"),
    NONE("极速无动画");

    companion object {
        fun fromName(name: String?): PageTurnMode =
            entries.firstOrNull { it.name == name } ?: SLIDE
    }
}

/**
 * Persistent reading, typography, cleaner, and anti-spoiler preferences.
 */
data class ReaderPreferences(
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val lineHeightMultiplier: Float = DEFAULT_LINE_HEIGHT_MULTIPLIER,
    val horizontalMarginDp: Int = DEFAULT_HORIZONTAL_MARGIN_DP,
    val paragraphSpacingDp: Int = DEFAULT_PARAGRAPH_SPACING_DP,
    val theme: ReaderTheme = ReaderTheme.PAPER_WHITE,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.WENKAI,
    val pageTurnMode: PageTurnMode = PageTurnMode.SLIDE,
    val volumeKeyPageTurn: Boolean = true,
    val justifiedAlignment: Boolean = true,
    val showPaperTexture: Boolean = true,
    val showBottomProgressLine: Boolean = false,
    val readerBrightness: Float = FOLLOW_SYSTEM_BRIGHTNESS,
    val cleanerEnabled: Boolean = true,
    val mergeBlankLines: Boolean = true,
    val fixHardLineBreaks: Boolean = true,
    val addCjkSpacing: Boolean = true,
    val normalizeParagraphIndent: Boolean = false,
    val focusLineMode: Boolean = false,
    val spoilerFreeMode: Boolean = false,
    val useDynamicColor: Boolean = DEFAULT_USE_DYNAMIC_COLOR,
    val einkMode: Boolean = false
) {
    /**
     * User's preferred non-E-Ink reading paper palette, preserved even when global [einkMode] is active.
     */
    val preferredPaperTheme: ReaderTheme
        get() = if (theme == ReaderTheme.E_INK) ReaderTheme.PAPER_WHITE else theme

    /**
     * Effective reading canvas theme: global [einkMode] takes unidirectional precedence while
     * keeping [preferredPaperTheme] intact for when global E-Ink mode is turned off.
     */
    val resolvedReaderTheme: ReaderTheme
        get() = if (einkMode) ReaderTheme.E_INK else preferredPaperTheme

    fun toTextCleanerOptions(): TextCleanerOptions = TextCleanerOptions(
        enabled = cleanerEnabled,
        mergeBlankLines = mergeBlankLines,
        fixHardLineBreaks = fixHardLineBreaks,
        addCjkSpacing = addCjkSpacing,
        normalizeParagraphIndent = normalizeParagraphIndent
    )

    companion object {
        const val DEFAULT_FONT_SIZE_SP = 18f
        const val MIN_FONT_SIZE_SP = 14f
        const val MAX_FONT_SIZE_SP = 30f

        const val DEFAULT_LINE_HEIGHT_MULTIPLIER = 1.6f
        const val MIN_LINE_HEIGHT_MULTIPLIER = 1.2f
        const val MAX_LINE_HEIGHT_MULTIPLIER = 2.4f

        const val DEFAULT_HORIZONTAL_MARGIN_DP = 22
        const val MIN_HORIZONTAL_MARGIN_DP = 8
        const val MAX_HORIZONTAL_MARGIN_DP = 40

        const val DEFAULT_PARAGRAPH_SPACING_DP = 10
        const val MIN_PARAGRAPH_SPACING_DP = 0
        const val MAX_PARAGRAPH_SPACING_DP = 24

        const val FOLLOW_SYSTEM_BRIGHTNESS = -1f
        const val MIN_BRIGHTNESS = 0.05f
        const val MAX_BRIGHTNESS = 1.0f

        const val DEFAULT_USE_DYNAMIC_COLOR = false
    }
}
