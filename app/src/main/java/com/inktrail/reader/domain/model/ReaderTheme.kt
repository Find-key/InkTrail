package com.inktrail.reader.domain.model

/**
 * Eye-care and high-contrast reading palettes supported by InkTrail.
 */
enum class ReaderTheme(
    val displayName: String,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val primaryTextHex: Long,
    val secondaryTextHex: Long,
    val accentHex: Long,
    val isDark: Boolean
) {
    PAPER_WHITE(
        displayName = "素笺纸白",
        backgroundHex = 0xFFFAF8F3L,
        surfaceHex = 0xFFF2EFE7L,
        primaryTextHex = 0xFF1F2124L,
        secondaryTextHex = 0xFF6A6C70L,
        accentHex = 0xFF2F506EL,
        isDark = false
    ),
    PARCHMENT(
        displayName = "古籍羊皮",
        backgroundHex = 0xFFF2E8D2L,
        surfaceHex = 0xFFE8DCC0L,
        primaryTextHex = 0xFF3A2D1EL,
        secondaryTextHex = 0xFF6B5A45L,
        accentHex = 0xFF8C4A27L,
        isDark = false
    ),
    EYE_CARE_GREEN(
        displayName = "竹青护眼",
        backgroundHex = 0xFFD6E6D4L,
        surfaceHex = 0xFFC8DBC6L,
        primaryTextHex = 0xFF1C3021L,
        secondaryTextHex = 0xFF465F4AL,
        accentHex = 0xFF266340L,
        isDark = false
    ),
    DEEP_NIGHT(
        displayName = "暗夜墨灰",
        backgroundHex = 0xFF171A21L,
        surfaceHex = 0xFF20252FL,
        primaryTextHex = 0xFFDADDE3L,
        secondaryTextHex = 0xFF8C94A2L,
        accentHex = 0xFF7DA7CFL,
        isDark = true
    ),
    OLED_BLACK(
        displayName = "纯黑省电",
        backgroundHex = 0xFF000000L,
        surfaceHex = 0xFF121418L,
        primaryTextHex = 0xFFC8CCD4L,
        secondaryTextHex = 0xFF777E8BL,
        accentHex = 0xFF7DA7CFL,
        isDark = true
    ),
    E_INK(
        displayName = "水墨屏",
        backgroundHex = 0xFFFFFFFFL,
        surfaceHex = 0xFFFFFFFFL,
        primaryTextHex = 0xFF000000L,
        secondaryTextHex = 0xFF3D3D3DL,
        accentHex = 0xFF000000L,
        isDark = false
    );

    companion object {
        val paperThemes: List<ReaderTheme>
            get() = entries.filter { it != E_INK }

        fun fromName(name: String?): ReaderTheme =
            entries.firstOrNull { it.name == name } ?: PAPER_WHITE
    }
}
