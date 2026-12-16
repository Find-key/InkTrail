package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.engine.ai.CharacterGraphResult
import com.inktrail.reader.engine.ai.PlotSummaryResult
import com.inktrail.reader.engine.ai.TermExplanationResult
import com.inktrail.reader.engine.search.SearchHit

enum class ReaderPanel {
    NONE,
    CHAPTER_DRAWER,
    TYPOGRAPHY_SETTINGS,
    SEARCH_SHEET,
    ANNOTATIONS_SHEET,
    AI_SHEET,
    TERM_EXPLANATION_SHEET
}

data class TextSelectionState(
    val chapterIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val selectedText: String
)

data class JumpReturnAnchor(
    val chapterIndex: Int,
    val charOffset: Int,
    val chapterTitle: String
)

/**
 * Display-coordinate projection of a persisted [HighlightRange] for rendering and tap hit-testing
 * on the current chapter's `DisplayText`.
 * Uses half-open interval semantics `[displayStartOffset, displayEndOffset)`.
 */
data class DisplayHighlight(
    val annotation: HighlightRange,
    val displayStartOffset: Int,
    val displayEndOffset: Int
) {
    init {
        require(displayStartOffset >= 0) { "displayStartOffset must be non-negative, got $displayStartOffset" }
        require(displayEndOffset > displayStartOffset) {
            "displayEndOffset ($displayEndOffset) must be > displayStartOffset ($displayStartOffset)"
        }
    }
}

data class ReaderPageItem(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageInChapter: Int,
    val totalPagesInChapter: Int,
    val slice: PageSlice
) {
    val stableKey: String
        get() = "$chapterIndex:${slice.startCharOffset}-${slice.endCharOffset}"
}

data class ReaderUiState(
    val book: Book? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterIndex: Int = 0,
    val currentCharOffset: Int = 0,
    val currentPageEndOffset: Int = 0,
    val currentPageInChapter: Int = 0,
    val currentChapterTotalPages: Int = 1,
    val pages: List<ReaderPageItem> = emptyList(),
    val targetPagerIndex: Int = 0,
    val windowGeneration: Long = 0L,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val highlightsByChapter: Map<Int, List<DisplayHighlight>> = emptyMap(),
    val visibleAnnotations: List<HighlightRange> = emptyList(),
    val isCurrentChapterBookmarked: Boolean = false,
    val pendingSelection: TextSelectionState? = null,
    val editingAnnotation: HighlightRange? = null,
    val jumpReturnAnchor: JumpReturnAnchor? = null,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val hasExecutedSearch: Boolean = false,
    val searchResults: List<SearchHit> = emptyList(),
    val isGeneratingPlotSummary: Boolean = false,
    val plotSummaryResult: PlotSummaryResult? = null,
    val plotSummaryError: String? = null,
    val isGeneratingCharacterGraph: Boolean = false,
    val characterGraphResult: CharacterGraphResult? = null,
    val characterGraphError: String? = null,
    val termQuery: String = "",
    val isExplainingTerm: Boolean = false,
    val termExplanationResult: TermExplanationResult? = null,
    val termExplanationError: String? = null,
    val isTermExplanationSaved: Boolean = false,
    val sessionReadingSeconds: Long = 0L,
    val isLoading: Boolean = true,
    val isMenuVisible: Boolean = false,
    val activePanel: ReaderPanel = ReaderPanel.NONE,
    val isFileMissing: Boolean = false,
    val oversizedLineWarningVisible: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val currentChapterTitle: String
        get() = chapters.getOrNull(currentChapterIndex)?.title
            ?: pages.getOrNull(targetPagerIndex)?.chapterTitle
            ?: ""

    val overallProgressFraction: Float
        get() {
            val total = chapters.size
            if (total <= 0) return 0f
            val chapterRatio = (currentPageInChapter + 1).toFloat() /
                currentChapterTotalPages.coerceAtLeast(1).toFloat()
            return ((currentChapterIndex + chapterRatio) / total.toFloat()).coerceIn(0f, 1f)
        }

    val overallProgressPercent: Int
        get() = (overallProgressFraction * 100f).toInt()
}
