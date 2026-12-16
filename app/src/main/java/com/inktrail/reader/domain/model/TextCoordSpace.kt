package com.inktrail.reader.domain.model

/**
 * Coordinate space for persisted chapter character offsets (reading progress, highlights, bookmarks).
 *
 * - [LEGACY_DISPLAY]: Offsets persisted before Stage 2.2 against historical cleaned DisplayText.
 * - [SOURCE_TEXT]: Offsets persisted against the canonical chapter SourceText (`rawText`).
 */
enum class TextCoordSpace(val code: Int) {
    LEGACY_DISPLAY(0),
    SOURCE_TEXT(1);

    companion object {
        fun fromCode(code: Int): TextCoordSpace = when (code) {
            LEGACY_DISPLAY.code -> LEGACY_DISPLAY
            SOURCE_TEXT.code -> SOURCE_TEXT
            else -> throw IllegalArgumentException("Unknown TextCoordSpace code: $code")
        }
    }
}
