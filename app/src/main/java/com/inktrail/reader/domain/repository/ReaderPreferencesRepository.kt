package com.inktrail.reader.domain.repository

import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.engine.converter.ChineseConversionMode
import kotlinx.coroutines.flow.Flow

interface ReaderPreferencesRepository {
    val preferences: Flow<ReaderPreferences>

    suspend fun updateFontSize(fontSizeSp: Float)

    suspend fun updateLineHeight(multiplier: Float)

    suspend fun updateHorizontalMargin(marginDp: Int)

    suspend fun updateParagraphSpacing(spacingDp: Int)

    suspend fun updateTheme(theme: ReaderTheme)

    suspend fun updateFontFamily(fontFamily: ReaderFontFamily)

    suspend fun updatePageTurnMode(mode: PageTurnMode)

    suspend fun updateVolumeKeyPageTurn(enabled: Boolean)

    suspend fun updateJustifiedAlignment(enabled: Boolean)

    suspend fun updateShowPaperTexture(enabled: Boolean)

    suspend fun updateShowBottomProgressLine(enabled: Boolean)

    suspend fun updateReaderBrightness(brightness: Float)

    suspend fun updateCleanerEnabled(enabled: Boolean)

    suspend fun updateMergeBlankLines(enabled: Boolean)

    suspend fun updateFixHardLineBreaks(enabled: Boolean)

    suspend fun updateAddCjkSpacing(enabled: Boolean)

    suspend fun updateNormalizeParagraphIndent(enabled: Boolean)

    suspend fun updateFocusLineMode(enabled: Boolean)

    suspend fun updateSpoilerFreeMode(enabled: Boolean)

    suspend fun updateUseDynamicColor(enabled: Boolean)

    suspend fun updateEinkMode(enabled: Boolean)

    suspend fun updateLlmBaseUrl(baseUrl: String)

    suspend fun updateLlmApiKey(apiKey: String)

    suspend fun updateLlmModel(model: String)

    suspend fun addReadingTime(deltaSeconds: Long)

    suspend fun updateChineseConversionMode(mode: ChineseConversionMode)

    suspend fun updateFocusLineSensitivity(sensitivity: Float)

    suspend fun updateHasSeenReaderGuide(seen: Boolean)
}
