package com.inktrail.reader.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.domain.repository.ReaderPreferencesRepository
import com.inktrail.reader.engine.converter.ChineseConversionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReaderPreferencesDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : ReaderPreferencesRepository {

    override val preferences: Flow<ReaderPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val rawBrightness = prefs[Keys.READER_BRIGHTNESS] ?: ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS
            val safeBrightness = if (rawBrightness < 0f) {
                ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS
            } else {
                rawBrightness.coerceIn(ReaderPreferences.MIN_BRIGHTNESS, ReaderPreferences.MAX_BRIGHTNESS)
            }
            ReaderPreferences(
                fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: ReaderPreferences.DEFAULT_FONT_SIZE_SP)
                    .coerceIn(ReaderPreferences.MIN_FONT_SIZE_SP, ReaderPreferences.MAX_FONT_SIZE_SP),
                lineHeightMultiplier = (prefs[Keys.LINE_HEIGHT_MULTIPLIER]
                    ?: ReaderPreferences.DEFAULT_LINE_HEIGHT_MULTIPLIER)
                    .coerceIn(
                        ReaderPreferences.MIN_LINE_HEIGHT_MULTIPLIER,
                        ReaderPreferences.MAX_LINE_HEIGHT_MULTIPLIER
                    ),
                horizontalMarginDp = (prefs[Keys.HORIZONTAL_MARGIN_DP]
                    ?: ReaderPreferences.DEFAULT_HORIZONTAL_MARGIN_DP)
                    .coerceIn(
                        ReaderPreferences.MIN_HORIZONTAL_MARGIN_DP,
                        ReaderPreferences.MAX_HORIZONTAL_MARGIN_DP
                    ),
                paragraphSpacingDp = (prefs[Keys.PARAGRAPH_SPACING_DP]
                    ?: ReaderPreferences.DEFAULT_PARAGRAPH_SPACING_DP)
                    .coerceIn(
                        ReaderPreferences.MIN_PARAGRAPH_SPACING_DP,
                        ReaderPreferences.MAX_PARAGRAPH_SPACING_DP
                    ),
                theme = ReaderTheme.fromName(prefs[Keys.THEME_NAME]),
                fontFamily = ReaderFontFamily.fromName(prefs[Keys.FONT_FAMILY_NAME]),
                pageTurnMode = PageTurnMode.fromName(prefs[Keys.PAGE_TURN_MODE]),
                volumeKeyPageTurn = prefs[Keys.VOLUME_KEY_PAGE_TURN] ?: true,
                justifiedAlignment = prefs[Keys.JUSTIFIED_ALIGNMENT] ?: true,
                showPaperTexture = prefs[Keys.SHOW_PAPER_TEXTURE] ?: true,
                showBottomProgressLine = prefs[Keys.SHOW_BOTTOM_PROGRESS_LINE] ?: false,
                readerBrightness = safeBrightness,
                cleanerEnabled = prefs[Keys.CLEANER_ENABLED] ?: true,
                mergeBlankLines = prefs[Keys.MERGE_BLANK_LINES] ?: true,
                fixHardLineBreaks = prefs[Keys.FIX_HARD_LINE_BREAKS] ?: true,
                addCjkSpacing = prefs[Keys.ADD_CJK_SPACING] ?: true,
                normalizeParagraphIndent = prefs[Keys.NORMALIZE_PARAGRAPH_INDENT] ?: false,
                focusLineMode = prefs[Keys.FOCUS_LINE_MODE] ?: false,
                spoilerFreeMode = prefs[Keys.SPOILER_FREE_MODE] ?: false,
                useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR]
                    ?: ReaderPreferences.DEFAULT_USE_DYNAMIC_COLOR,
                einkMode = prefs[Keys.EINK_MODE] ?: false,
                llmBaseUrl = prefs[Keys.LLM_BASE_URL] ?: ReaderPreferences.DEFAULT_LLM_BASE_URL,
                llmApiKey = prefs[Keys.LLM_API_KEY] ?: "",
                llmModel = prefs[Keys.LLM_MODEL] ?: ReaderPreferences.DEFAULT_LLM_MODEL,
                totalReadingSeconds = prefs[Keys.TOTAL_READING_SECONDS] ?: 0L,
                todayReadingSeconds = run {
                    val today = java.time.LocalDate.now().toString()
                    if (prefs[Keys.TODAY_READING_DATE] == today) {
                        prefs[Keys.TODAY_READING_SECONDS] ?: 0L
                    } else {
                        0L
                    }
                },
                chineseConversionMode = ChineseConversionMode.fromName(prefs[Keys.CHINESE_CONVERSION_MODE]),
                focusLineSensitivity = (prefs[Keys.FOCUS_LINE_SENSITIVITY]
                    ?: ReaderPreferences.DEFAULT_FOCUS_LINE_SENSITIVITY)
                    .coerceIn(
                        ReaderPreferences.MIN_FOCUS_LINE_SENSITIVITY,
                        ReaderPreferences.MAX_FOCUS_LINE_SENSITIVITY
                    ),
                hasSeenReaderGuide = prefs[Keys.HAS_SEEN_READER_GUIDE] ?: false
            )
        }

    override suspend fun updateFontSize(fontSizeSp: Float) {
        val clamped = fontSizeSp.coerceIn(
            ReaderPreferences.MIN_FONT_SIZE_SP,
            ReaderPreferences.MAX_FONT_SIZE_SP
        )
        dataStore.edit { it[Keys.FONT_SIZE_SP] = clamped }
    }

    override suspend fun updateLineHeight(multiplier: Float) {
        val clamped = multiplier.coerceIn(
            ReaderPreferences.MIN_LINE_HEIGHT_MULTIPLIER,
            ReaderPreferences.MAX_LINE_HEIGHT_MULTIPLIER
        )
        dataStore.edit { it[Keys.LINE_HEIGHT_MULTIPLIER] = clamped }
    }

    override suspend fun updateHorizontalMargin(marginDp: Int) {
        val clamped = marginDp.coerceIn(
            ReaderPreferences.MIN_HORIZONTAL_MARGIN_DP,
            ReaderPreferences.MAX_HORIZONTAL_MARGIN_DP
        )
        dataStore.edit { it[Keys.HORIZONTAL_MARGIN_DP] = clamped }
    }

    override suspend fun updateParagraphSpacing(spacingDp: Int) {
        val clamped = spacingDp.coerceIn(
            ReaderPreferences.MIN_PARAGRAPH_SPACING_DP,
            ReaderPreferences.MAX_PARAGRAPH_SPACING_DP
        )
        dataStore.edit { it[Keys.PARAGRAPH_SPACING_DP] = clamped }
    }

    override suspend fun updateTheme(theme: ReaderTheme) {
        if (theme == ReaderTheme.E_INK) return
        dataStore.edit { it[Keys.THEME_NAME] = theme.name }
    }

    override suspend fun updateFontFamily(fontFamily: ReaderFontFamily) {
        dataStore.edit { it[Keys.FONT_FAMILY_NAME] = fontFamily.name }
    }

    override suspend fun updatePageTurnMode(mode: PageTurnMode) {
        dataStore.edit { it[Keys.PAGE_TURN_MODE] = mode.name }
    }

    override suspend fun updateVolumeKeyPageTurn(enabled: Boolean) {
        dataStore.edit { it[Keys.VOLUME_KEY_PAGE_TURN] = enabled }
    }

    override suspend fun updateJustifiedAlignment(enabled: Boolean) {
        dataStore.edit { it[Keys.JUSTIFIED_ALIGNMENT] = enabled }
    }

    override suspend fun updateShowPaperTexture(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_PAPER_TEXTURE] = enabled }
    }

    override suspend fun updateShowBottomProgressLine(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_BOTTOM_PROGRESS_LINE] = enabled }
    }

    override suspend fun updateReaderBrightness(brightness: Float) {
        val clamped = if (brightness < 0f) {
            ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS
        } else {
            brightness.coerceIn(ReaderPreferences.MIN_BRIGHTNESS, ReaderPreferences.MAX_BRIGHTNESS)
        }
        dataStore.edit { it[Keys.READER_BRIGHTNESS] = clamped }
    }

    override suspend fun updateCleanerEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.CLEANER_ENABLED] = enabled }
    }

    override suspend fun updateMergeBlankLines(enabled: Boolean) {
        dataStore.edit { it[Keys.MERGE_BLANK_LINES] = enabled }
    }

    override suspend fun updateFixHardLineBreaks(enabled: Boolean) {
        dataStore.edit { it[Keys.FIX_HARD_LINE_BREAKS] = enabled }
    }

    override suspend fun updateAddCjkSpacing(enabled: Boolean) {
        dataStore.edit { it[Keys.ADD_CJK_SPACING] = enabled }
    }

    override suspend fun updateNormalizeParagraphIndent(enabled: Boolean) {
        dataStore.edit { it[Keys.NORMALIZE_PARAGRAPH_INDENT] = enabled }
    }

    override suspend fun updateFocusLineMode(enabled: Boolean) {
        dataStore.edit { it[Keys.FOCUS_LINE_MODE] = enabled }
    }

    override suspend fun updateSpoilerFreeMode(enabled: Boolean) {
        dataStore.edit { it[Keys.SPOILER_FREE_MODE] = enabled }
    }

    override suspend fun updateUseDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    override suspend fun updateEinkMode(enabled: Boolean) {
        dataStore.edit { it[Keys.EINK_MODE] = enabled }
    }

    override suspend fun updateLlmBaseUrl(baseUrl: String) {
        dataStore.edit { it[Keys.LLM_BASE_URL] = baseUrl.trim() }
    }

    override suspend fun updateLlmApiKey(apiKey: String) {
        dataStore.edit { it[Keys.LLM_API_KEY] = apiKey.trim() }
    }

    override suspend fun updateLlmModel(model: String) {
        dataStore.edit { it[Keys.LLM_MODEL] = model.trim() }
    }

    override suspend fun addReadingTime(deltaSeconds: Long) {
        if (deltaSeconds <= 0L) return
        val today = java.time.LocalDate.now().toString()
        dataStore.edit { prefs ->
            val currentTotal = prefs[Keys.TOTAL_READING_SECONDS] ?: 0L
            val currentToday = if (prefs[Keys.TODAY_READING_DATE] == today) {
                prefs[Keys.TODAY_READING_SECONDS] ?: 0L
            } else {
                0L
            }
            prefs[Keys.TOTAL_READING_SECONDS] = currentTotal + deltaSeconds
            prefs[Keys.TODAY_READING_DATE] = today
            prefs[Keys.TODAY_READING_SECONDS] = currentToday + deltaSeconds
        }
    }

    override suspend fun updateChineseConversionMode(mode: ChineseConversionMode) {
        dataStore.edit { it[Keys.CHINESE_CONVERSION_MODE] = mode.name }
    }

    override suspend fun updateFocusLineSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(
            ReaderPreferences.MIN_FOCUS_LINE_SENSITIVITY,
            ReaderPreferences.MAX_FOCUS_LINE_SENSITIVITY
        )
        dataStore.edit { it[Keys.FOCUS_LINE_SENSITIVITY] = clamped }
    }

    override suspend fun updateHasSeenReaderGuide(seen: Boolean) {
        dataStore.edit { it[Keys.HAS_SEEN_READER_GUIDE] = seen }
    }

    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT_MULTIPLIER = floatPreferencesKey("line_height_multiplier")
        val HORIZONTAL_MARGIN_DP = intPreferencesKey("horizontal_margin_dp")
        val PARAGRAPH_SPACING_DP = intPreferencesKey("paragraph_spacing_dp")
        val THEME_NAME = stringPreferencesKey("theme_name")
        val FONT_FAMILY_NAME = stringPreferencesKey("font_family_name")
        val PAGE_TURN_MODE = stringPreferencesKey("page_turn_mode")
        val VOLUME_KEY_PAGE_TURN = booleanPreferencesKey("volume_key_page_turn")
        val JUSTIFIED_ALIGNMENT = booleanPreferencesKey("justified_alignment")
        val SHOW_PAPER_TEXTURE = booleanPreferencesKey("show_paper_texture")
        val SHOW_BOTTOM_PROGRESS_LINE = booleanPreferencesKey("show_bottom_progress_line")
        val READER_BRIGHTNESS = floatPreferencesKey("reader_brightness")
        val CLEANER_ENABLED = booleanPreferencesKey("cleaner_enabled")
        val MERGE_BLANK_LINES = booleanPreferencesKey("merge_blank_lines")
        val FIX_HARD_LINE_BREAKS = booleanPreferencesKey("fix_hard_line_breaks")
        val ADD_CJK_SPACING = booleanPreferencesKey("add_cjk_spacing")
        val NORMALIZE_PARAGRAPH_INDENT = booleanPreferencesKey("normalize_paragraph_indent")
        val FOCUS_LINE_MODE = booleanPreferencesKey("focus_line_mode")
        val SPOILER_FREE_MODE = booleanPreferencesKey("spoiler_free_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val EINK_MODE = booleanPreferencesKey("eink_mode")
        val LLM_BASE_URL = stringPreferencesKey("llm_base_url")
        val LLM_API_KEY = stringPreferencesKey("llm_api_key")
        val LLM_MODEL = stringPreferencesKey("llm_model")
        val TOTAL_READING_SECONDS = longPreferencesKey("total_reading_seconds")
        val TODAY_READING_SECONDS = longPreferencesKey("today_reading_seconds")
        val TODAY_READING_DATE = stringPreferencesKey("today_reading_date")
        val CHINESE_CONVERSION_MODE = stringPreferencesKey("chinese_conversion_mode")
        val FOCUS_LINE_SENSITIVITY = floatPreferencesKey("focus_line_sensitivity")
        val HAS_SEEN_READER_GUIDE = booleanPreferencesKey("has_seen_reader_guide")
    }
}
