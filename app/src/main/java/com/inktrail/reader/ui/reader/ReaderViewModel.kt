package com.inktrail.reader.ui.reader

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inktrail.reader.data.local.storage.BookFileMissingException
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.AnnotationRepository
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.domain.repository.ReaderPreferencesRepository
import com.inktrail.reader.domain.usecase.AiAssistantUseCase
import com.inktrail.reader.domain.usecase.LoadChapterPagesUseCase
import com.inktrail.reader.domain.usecase.ManageAnnotationUseCase
import com.inktrail.reader.domain.usecase.SearchInBookUseCase
import com.inktrail.reader.engine.ai.LlmConfig
import com.inktrail.reader.engine.ai.TermReference
import com.inktrail.reader.engine.cleaner.MappingBias
import com.inktrail.reader.engine.converter.ChineseConversionMode
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.PaginationCancelledException
import com.inktrail.reader.engine.paginator.Paginator
import com.inktrail.reader.engine.search.ReadingAnchor
import com.inktrail.reader.engine.search.SearchHit
import com.inktrail.reader.engine.search.SearchHitCoordSpace
import com.inktrail.reader.engine.search.SpoilerFreeFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val preferencesRepository: ReaderPreferencesRepository,
    private val annotationRepository: AnnotationRepository,
    private val loadChapterPagesUseCase: LoadChapterPagesUseCase,
    private val searchInBookUseCase: SearchInBookUseCase,
    private val manageAnnotationUseCase: ManageAnnotationUseCase,
    private val aiAssistantUseCase: AiAssistantUseCase,
    private val paginator: Paginator
) : ViewModel() {

    private val bookId: String = checkNotNull(savedStateHandle["bookId"]) {
        "bookId navigation argument is required"
    }

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val lruCache = ChapterLruCache(maxCapacity = 3)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val progressWriter = ReadingProgressWriter(scope = persistScope) { snapshot ->
        bookRepository.updateReadingProgress(
            bookId = snapshot.bookId,
            chapterIndex = snapshot.chapterIndex,
            charOffset = snapshot.charOffset,
            coordSpace = snapshot.coordSpace
        )
    }

    private var paginationSpec: PaginationSpec? = null
    private var measureCallback: MeasureCallback? = null

    private var anchorInitialized = false
    private var anchorChapterIndex = 0
    private var anchorCharOffset = 0
    private var anchorCoordSpace = TextCoordSpace.SOURCE_TEXT
    private var currentPageEndOffset = 0

    private var isUserScrolling = false
    private var pendingWindowRebuild = false
    private var activeLoadJob: Job? = null
    private var preloadJob: Job? = null
    private var activeRefreshGeneration = 0L
    private var searchJob: Job? = null
    private var plotSummaryJob: Job? = null
    private var characterGraphJob: Job? = null
    private var termExplainJob: Job? = null
    private var lastTermSelection: SourceSelection? = null
    private var readingTimerJob: Job? = null
    private var activeSessionStartMs: Long? = null
    private var unpersistedReadingSeconds: Long = 0L
    private var lastPersistedAnchor: Pair<Int, Int>? = null
    private var lastReadAtTouched = false
    private var lastReadAtJob: Job? = null
    private var allBookAnnotations: List<HighlightRange> = emptyList()
    private var oversizedWarningDismissed = false

    init {
        observeBookAndPreferences()
        observeAnnotations()
    }

    private fun observeBookAndPreferences() {
        viewModelScope.launch {
            combine(
                bookRepository.observeBook(bookId),
                bookRepository.observeChapters(bookId),
                preferencesRepository.preferences
            ) { book, chapters, prefs ->
                Triple(book, chapters, prefs)
            }.collect { (book, chapters, prefs) ->
                if (book == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "未找到该书籍记录"
                        )
                    }
                    return@collect
                }

                if (!lastReadAtTouched) {
                    lastReadAtTouched = true
                    lastReadAtJob = persistScope.launch {
                        withContext(NonCancellable) {
                            try {
                                bookRepository.touchLastReadAt(bookId)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                // Ignore transient lastReadAt update failure
                            }
                        }
                    }
                }

                if (!anchorInitialized && chapters.isNotEmpty()) {
                    anchorInitialized = true
                    anchorChapterIndex = book.currentChapterIndex.coerceIn(0, chapters.lastIndex)
                    anchorCharOffset = book.currentCharOffset.coerceAtLeast(0)
                    anchorCoordSpace = book.coordSpace
                    progressWriter.markPersisted(
                        ReadingProgressSnapshot(
                            bookId = bookId,
                            chapterIndex = book.currentChapterIndex,
                            charOffset = book.currentCharOffset,
                            coordSpace = book.coordSpace
                        )
                    )
                } else if (chapters.isNotEmpty()) {
                    anchorChapterIndex = anchorChapterIndex.coerceIn(0, chapters.lastIndex)
                }

                val prevPrefs = _uiState.value.preferences
                val cleanerChanged = prevPrefs.toTextCleanerOptions() != prefs.toTextCleanerOptions()
                val paginationInputsChanged =
                    prevPrefs.fontSizeSp != prefs.fontSizeSp ||
                        prevPrefs.lineHeightMultiplier != prefs.lineHeightMultiplier ||
                        prevPrefs.horizontalMarginDp != prefs.horizontalMarginDp ||
                        prevPrefs.paragraphSpacingDp != prefs.paragraphSpacingDp ||
                        prevPrefs.fontFamily != prefs.fontFamily ||
                        prevPrefs.justifiedAlignment != prefs.justifiedAlignment ||
                        prevPrefs.chineseConversionMode != prefs.chineseConversionMode
                val spoilerChanged = prevPrefs.spoilerFreeMode != prefs.spoilerFreeMode

                _uiState.update {
                    it.copy(
                        book = book,
                        chapters = chapters,
                        currentChapterIndex = anchorChapterIndex,
                        currentCharOffset = anchorCharOffset,
                        preferences = prefs,
                        pendingSelection = if (cleanerChanged) null else it.pendingSelection
                    )
                }

                if (spoilerChanged) {
                    refreshAnnotationProjection()
                    if (_uiState.value.activePanel == ReaderPanel.SEARCH_SHEET &&
                        _uiState.value.hasExecutedSearch &&
                        _uiState.value.searchQuery.isNotBlank()
                    ) {
                        executeSearch()
                    }
                }

                if (chapters.isNotEmpty() && paginationSpec?.isValid == true && measureCallback != null) {
                    if (!paginationInputsChanged && (cleanerChanged || _uiState.value.pages.isEmpty())) {
                        scheduleWindowRefresh()
                    }
                } else if (chapters.isEmpty()) {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "书籍不包含有效章节")
                    }
                }
            }
        }
    }

    private fun observeAnnotations() {
        viewModelScope.launch {
            annotationRepository.observeAllAnnotations(bookId).collect { list ->
                allBookAnnotations = list
                refreshAnnotationProjection()
            }
        }
    }

    private fun refreshAnnotationProjection() {
        val spoilerAnchor = currentSpoilerAnchor()
        val spoilerFree = _uiState.value.preferences.spoilerFreeMode
        val groupedHighlights = allBookAnnotations
            .asSequence()
            .filter { !it.isBookmark }
            .groupBy { it.chapterIndex }
            .mapValues { (chapterIndex, highlights) ->
                projectChapterHighlightsToDisplay(chapterIndex, highlights)
            }
            .filterValues { it.isNotEmpty() }
        val isBookmarked = allBookAnnotations.any {
            it.isBookmark && it.chapterIndex == anchorChapterIndex
        }
        val currentCleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val currentEntry = lruCache.peek(anchorChapterIndex)?.takeIf {
            it.cleanerOptions == currentCleanerOptions
        }
        val currentChapterFullyRead = currentEntry != null &&
            spoilerAnchor.charOffset >= currentEntry.offsetMapping.sourceLength
        val visibleList = if (!spoilerFree) {
            allBookAnnotations
        } else {
            allBookAnnotations.filter { item ->
                when (item.coordSpace) {
                    TextCoordSpace.SOURCE_TEXT -> SpoilerFreeFilter.isAllowed(
                        chapterIndex = item.chapterIndex,
                        matchEndOffset = item.endOffset,
                        anchor = spoilerAnchor,
                        spoilerFreeMode = true
                    )
                    TextCoordSpace.LEGACY_DISPLAY -> {
                        // Never compare a historical LEGACY_DISPLAY endOffset against SourceText anchor.
                        // Conservatively allow only strictly prior chapters, or the current chapter once
                        // the user has reached the end of the chapter.
                        item.chapterIndex < spoilerAnchor.chapterIndex ||
                            (item.chapterIndex == spoilerAnchor.chapterIndex && currentChapterFullyRead)
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                highlightsByChapter = groupedHighlights,
                isCurrentChapterBookmarked = isBookmarked,
                visibleAnnotations = visibleList
            )
        }
    }

    /**
     * Projects persisted chapter highlights into current `DisplayText` half-open intervals
     * `[displayStartOffset, displayEndOffset)` without silent clamping:
     * - [TextCoordSpace.SOURCE_TEXT]: validates bounds against `offsetMapping.sourceLength` and maps
     *   via `sourceRangeToDisplay`; out-of-bounds or fully-deleted (empty) intervals are skipped.
     * - [TextCoordSpace.LEGACY_DISPLAY]: never treated as `SourceText`; rendered as-is only if
     *   strictly within current `cleanedText` bounds, otherwise skipped on canvas (still visible in list).
     */
    private fun projectChapterHighlightsToDisplay(
        chapterIndex: Int,
        highlights: List<HighlightRange>
    ): List<DisplayHighlight> {
        val currentCleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val entry = lruCache.peek(chapterIndex)?.takeIf {
            it.cleanerOptions == currentCleanerOptions
        } ?: return emptyList()
        val mapping = entry.offsetMapping
        val displayLen = entry.cleanedText.length
        if (displayLen == 0) return emptyList()

        val projected = ArrayList<DisplayHighlight>(highlights.size)
        for (h in highlights) {
            when (h.coordSpace) {
                TextCoordSpace.SOURCE_TEXT -> {
                    if (h.startOffset < 0 || h.endOffset <= h.startOffset || h.endOffset > mapping.sourceLength) {
                        continue
                    }
                    val displayRange = mapping.sourceRangeToDisplay(h.startOffset, h.endOffset)
                    if (!displayRange.isEmpty) {
                        projected += DisplayHighlight(
                            annotation = h,
                            displayStartOffset = displayRange.start,
                            displayEndOffset = displayRange.endExclusive
                        )
                    }
                }
                TextCoordSpace.LEGACY_DISPLAY -> {
                    if (h.startOffset in 0 until displayLen && h.endOffset in (h.startOffset + 1)..displayLen) {
                        projected += DisplayHighlight(
                            annotation = h,
                            displayStartOffset = h.startOffset,
                            displayEndOffset = h.endOffset
                        )
                    }
                }
            }
        }
        return projected
    }

    private fun currentSpoilerAnchor(): ReadingAnchor {
        val boundaryOffset = if (anchorCoordSpace == TextCoordSpace.SOURCE_TEXT) {
            maxOf(anchorCharOffset, currentPageEndOffset)
        } else {
            currentPageEndOffset
        }
        return ReadingAnchor(
            chapterIndex = anchorChapterIndex,
            charOffset = boundaryOffset
        )
    }

    fun updatePaginationEnv(spec: PaginationSpec, callback: MeasureCallback) {
        if (!spec.isValid) return
        val specChanged = paginationSpec != spec
        paginationSpec = spec
        measureCallback = callback

        if ((specChanged || _uiState.value.pages.isEmpty()) &&
            _uiState.value.book != null &&
            _uiState.value.chapters.isNotEmpty()
        ) {
            scheduleWindowRefresh()
        }
    }

    fun onUserScrollStateChanged(scrolling: Boolean) {
        isUserScrolling = scrolling
        if (!scrolling && pendingWindowRebuild) {
            pendingWindowRebuild = false
            emitWindowFromCache()
        }
    }

    fun onPageSettled(item: ReaderPageItem) {
        val currentCleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val entry = lruCache.peek(item.chapterIndex)?.takeIf {
            it.cleanerOptions == currentCleanerOptions
        } ?: return

        val sliceMatchesEntry = entry.pages.getOrNull(item.pageInChapter) == item.slice ||
            (entry.pages.isEmpty() &&
                item.slice.startCharOffset == 0 &&
                item.slice.endCharOffset == 0 &&
                item.slice.text.isEmpty())
        if (!sliceMatchesEntry) {
            // Ignore stale page callbacks emitted from a superseded cleaner/pagination generation.
            return
        }

        val sourceStart = entry.offsetMapping.displayOffsetToSource(item.slice.startCharOffset, MappingBias.START)
        val sourceEnd = entry.offsetMapping.displayOffsetToSource(item.slice.endCharOffset, MappingBias.END)

        val chapterChanged = item.chapterIndex != anchorChapterIndex
        if (!chapterChanged &&
            anchorCoordSpace == TextCoordSpace.SOURCE_TEXT &&
            sourceStart == anchorCharOffset &&
            sourceEnd == currentPageEndOffset &&
            !pendingWindowRebuild
        ) {
            return
        }
        anchorChapterIndex = item.chapterIndex
        anchorCharOffset = sourceStart
        anchorCoordSpace = TextCoordSpace.SOURCE_TEXT
        currentPageEndOffset = sourceEnd

        _uiState.update {
            it.copy(
                currentChapterIndex = item.chapterIndex,
                currentCharOffset = sourceStart,
                currentPageEndOffset = sourceEnd,
                currentPageInChapter = item.pageInChapter,
                currentChapterTotalPages = item.totalPagesInChapter
            )
        }

        refreshAnnotationProjection()
        persistProgressAsync(anchorChapterIndex, anchorCharOffset, TextCoordSpace.SOURCE_TEXT)

        if (chapterChanged) {
            scheduleWindowRefresh()
        } else if (pendingWindowRebuild && !isUserScrolling) {
            pendingWindowRebuild = false
            emitWindowFromCache()
        }
    }

    fun toggleMenu() {
        _uiState.update {
            if (it.activePanel != ReaderPanel.NONE) {
                it.copy(activePanel = ReaderPanel.NONE, isMenuVisible = false)
            } else {
                it.copy(isMenuVisible = !it.isMenuVisible)
            }
        }
    }

    fun openChapterDrawer() {
        _uiState.update {
            it.copy(isMenuVisible = false, activePanel = ReaderPanel.CHAPTER_DRAWER)
        }
    }

    fun openTypographySettings() {
        _uiState.update {
            it.copy(isMenuVisible = false, activePanel = ReaderPanel.TYPOGRAPHY_SETTINGS)
        }
    }

    fun openSearchSheet() {
        _uiState.update {
            it.copy(isMenuVisible = false, activePanel = ReaderPanel.SEARCH_SHEET)
        }
    }

    fun openAnnotationsSheet() {
        refreshAnnotationProjection()
        _uiState.update {
            it.copy(isMenuVisible = false, activePanel = ReaderPanel.ANNOTATIONS_SHEET)
        }
    }

    fun openAiSheet() {
        _uiState.update {
            it.copy(isMenuVisible = false, activePanel = ReaderPanel.AI_SHEET)
        }
    }

    fun explainSelectedTerm() {
        val selection = _uiState.value.pendingSelection ?: return
        runTermExplanation(resolveSelection(selection) ?: return)
    }

    fun retryExplainTerm() {
        val selection = lastTermSelection ?: return
        runTermExplanation(selection)
    }

    private fun runTermExplanation(selection: SourceSelection) {
        val state = _uiState.value
        val book = state.book ?: return
        // Sentence expansion can extend a selection across the current page boundary.
        // Reject it rather than silently sending a different term or annotating unseen text.
        if (!SpoilerFreeFilter.isAllowed(selection.chapterIndex, selection.endOffset, currentSpoilerAnchor(), true)) {
            showStatusMessage("选段超出当前阅读进度，请缩短选段或翻页后再试")
            return
        }
        val term = selection.displayText.trim()
        if (term.isEmpty()) return
        lastTermSelection = selection

        val prefs = state.preferences
        val config = LlmConfig(
            baseUrl = prefs.llmBaseUrl,
            apiKey = prefs.llmApiKey,
            model = prefs.llmModel
        )
        termExplainJob?.cancel()
        _uiState.update {
            it.copy(
                pendingSelection = null,
                isMenuVisible = false,
                activePanel = ReaderPanel.TERM_EXPLANATION_SHEET,
                termQuery = term,
                isExplainingTerm = true,
                termExplanationResult = null,
                termExplanationError = null,
                isTermExplanationSaved = false
            )
        }
        termExplainJob = viewModelScope.launch {
            runCatching {
                aiAssistantUseCase.explainTerm(
                    config = config,
                    book = book,
                    term = term,
                    selectionChapterIndex = selection.chapterIndex,
                    selectionStartOffset = selection.startOffset,
                    selectionEndOffset = selection.endOffset,
                    cleanerOptions = prefs.toTextCleanerOptions()
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isExplainingTerm = false,
                        termExplanationResult = result,
                        termExplanationError = null
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isExplainingTerm = false,
                        termExplanationError = err.message ?: "AI 释义生成失败"
                    )
                }
            }
        }
    }

    fun jumpToTermReference(ref: TermReference) {
        jumpToChapter(
            chapterIndex = ref.chapterIndex,
            targetCharOffset = ref.charOffset,
            recordReturnAnchor = true
        )
    }

    fun saveTermExplanationToNotes() {
        val sel = lastTermSelection ?: return
        val result = _uiState.value.termExplanationResult ?: return
        val noteContent = buildString {
            append("【AI 释义 · ${result.sourceLabel}】\n")
            append(result.explanation)
            if (result.references.isNotEmpty()) {
                append("\n\n前文引用：\n")
                result.references.take(3).forEach { ref ->
                    append("· [${ref.chapterTitle}] ${ref.quote}\n")
                }
            }
        }.trim()

        viewModelScope.launch {
            saveSourceHighlight(sel, AI_EXPLANATION_HIGHLIGHT_COLOR, noteContent)
            _uiState.update {
                it.copy(
                    isTermExplanationSaved = true,
                    statusMessage = "已收藏 AI 解释到笔记"
                )
            }
        }
    }

    fun generatePlotSummary() {
        val state = _uiState.value
        val book = state.book ?: return
        val prefs = state.preferences
        val config = LlmConfig(
            baseUrl = prefs.llmBaseUrl,
            apiKey = prefs.llmApiKey,
            model = prefs.llmModel
        )
        val anchor = currentSpoilerAnchor()
        plotSummaryJob?.cancel()
        plotSummaryJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isGeneratingPlotSummary = true, plotSummaryError = null)
            }
            runCatching {
                aiAssistantUseCase.generatePlotSummary(
                    config = config,
                    book = book,
                    anchor = anchor,
                    cleanerOptions = prefs.toTextCleanerOptions()
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isGeneratingPlotSummary = false,
                        plotSummaryResult = result,
                        plotSummaryError = null
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isGeneratingPlotSummary = false,
                        plotSummaryError = err.message ?: "生成剧情总结失败"
                    )
                }
            }
        }
    }

    fun generateCharacterGraph() {
        val state = _uiState.value
        val book = state.book ?: return
        val prefs = state.preferences
        val config = LlmConfig(
            baseUrl = prefs.llmBaseUrl,
            apiKey = prefs.llmApiKey,
            model = prefs.llmModel
        )
        val anchor = currentSpoilerAnchor()
        characterGraphJob?.cancel()
        characterGraphJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isGeneratingCharacterGraph = true, characterGraphError = null)
            }
            runCatching {
                aiAssistantUseCase.generateCharacterGraph(
                    config = config,
                    book = book,
                    anchor = anchor,
                    cleanerOptions = prefs.toTextCleanerOptions()
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isGeneratingCharacterGraph = false,
                        characterGraphResult = result,
                        characterGraphError = null
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isGeneratingCharacterGraph = false,
                        characterGraphError = err.message ?: "生成人物关系图失败"
                    )
                }
            }
        }
    }

    fun closeActivePanel() {
        _uiState.update {
            it.copy(activePanel = ReaderPanel.NONE)
        }
    }

    fun jumpToChapter(
        chapterIndex: Int,
        targetCharOffset: Int = 0,
        recordReturnAnchor: Boolean = false,
        keepMenuOpen: Boolean = false,
        targetCoordSpace: TextCoordSpace = TextCoordSpace.SOURCE_TEXT
    ) {
        val chapters = _uiState.value.chapters
        if (chapters.isEmpty()) return
        val safeIndex = chapterIndex.coerceIn(0, chapters.lastIndex)
        val newReturnAnchor = if (recordReturnAnchor && safeIndex != anchorChapterIndex) {
            _uiState.value.jumpReturnAnchor ?: resolveCurrentSourceAnchorOffsetOrNull()?.let { returnOffset ->
                JumpReturnAnchor(
                    chapterIndex = anchorChapterIndex,
                    charOffset = returnOffset,
                    chapterTitle = _uiState.value.currentChapterTitle
                )
            }
        } else {
            _uiState.value.jumpReturnAnchor
        }
        anchorChapterIndex = safeIndex
        anchorCharOffset = targetCharOffset.coerceAtLeast(0)
        anchorCoordSpace = targetCoordSpace
        currentPageEndOffset = if (targetCoordSpace == TextCoordSpace.SOURCE_TEXT) anchorCharOffset else 0
        _uiState.update {
            it.copy(
                currentChapterIndex = safeIndex,
                currentCharOffset = anchorCharOffset,
                currentPageEndOffset = currentPageEndOffset,
                jumpReturnAnchor = newReturnAnchor,
                isMenuVisible = if (keepMenuOpen) it.isMenuVisible else false,
                activePanel = ReaderPanel.NONE,
                isLoading = true
            )
        }
        refreshAnnotationProjection()
        if (targetCoordSpace == TextCoordSpace.SOURCE_TEXT) {
            persistProgressAsync(anchorChapterIndex, anchorCharOffset, TextCoordSpace.SOURCE_TEXT)
        }
        scheduleWindowRefresh()
    }

    private fun resolveCurrentSourceAnchorOffsetOrNull(): Int? {
        if (anchorCoordSpace == TextCoordSpace.SOURCE_TEXT) {
            return anchorCharOffset.coerceAtLeast(0)
        }
        val state = _uiState.value
        val activePage = state.pages.getOrNull(state.targetPagerIndex) ?: return null
        val currentCleanerOptions = state.preferences.toTextCleanerOptions()
        val entry = lruCache.peek(anchorChapterIndex)?.takeIf {
            it.cleanerOptions == currentCleanerOptions
        } ?: return null
        if (activePage.chapterIndex != anchorChapterIndex) return null
        val sliceMatches = entry.pages.getOrNull(activePage.pageInChapter) == activePage.slice ||
            (entry.pages.isEmpty() && activePage.slice.startCharOffset == 0 && activePage.slice.endCharOffset == 0)
        if (!sliceMatches) return null
        return entry.offsetMapping.displayOffsetToSource(activePage.slice.startCharOffset, MappingBias.START)
    }

    fun returnToPreviousPosition() {
        val anchor = _uiState.value.jumpReturnAnchor ?: return
        _uiState.update { it.copy(jumpReturnAnchor = null) }
        jumpToChapter(
            chapterIndex = anchor.chapterIndex,
            targetCharOffset = anchor.charOffset,
            recordReturnAnchor = false,
            keepMenuOpen = false
        )
    }

    fun dismissJumpReturnAnchor() {
        _uiState.update { it.copy(jumpReturnAnchor = null) }
    }

    fun jumpToPreviousChapter() {
        if (anchorChapterIndex > 0) {
            jumpToChapter(anchorChapterIndex - 1, targetCharOffset = 0)
        }
    }

    fun jumpToNextChapter() {
        val last = _uiState.value.chapters.lastIndex
        if (anchorChapterIndex < last) {
            jumpToChapter(anchorChapterIndex + 1, targetCharOffset = 0)
        }
    }

    // --- Highlight, Note & Bookmark Operations ---

    fun onTextRangeSelected(chapterIndex: Int, startOffset: Int, endOffset: Int) {
        if (startOffset >= endOffset) return
        val chapterText = lruCache.peek(chapterIndex)?.cleanedText ?: return
        val safeStart = startOffset.coerceIn(0, chapterText.length)
        val safeEnd = endOffset.coerceIn(safeStart, chapterText.length)
        if (safeStart >= safeEnd) return

        val snippet = chapterText.substring(safeStart, safeEnd).trim()
        if (snippet.isEmpty()) return

        _uiState.update {
            it.copy(
                pendingSelection = TextSelectionState(
                    chapterIndex = chapterIndex,
                    startOffset = safeStart,
                    endOffset = safeEnd,
                    selectedText = chapterText.substring(safeStart, safeEnd)
                ),
                isMenuVisible = false
            )
        }
    }

    fun expandPendingSelectionToSentence() {
        val current = _uiState.value.pendingSelection ?: return
        val chapterText = lruCache.peek(current.chapterIndex)?.cleanedText ?: return
        val (expandedStart, expandedEnd) = findSentenceBounds(
            text = chapterText,
            startOffset = current.startOffset,
            endOffset = current.endOffset
        )
        if (expandedStart >= expandedEnd) return
        _uiState.update {
            it.copy(
                pendingSelection = current.copy(
                    startOffset = expandedStart,
                    endOffset = expandedEnd,
                    selectedText = chapterText.substring(expandedStart, expandedEnd)
                )
            )
        }
    }

    fun dismissPendingSelection() {
        _uiState.update { it.copy(pendingSelection = null) }
    }

    // Snapshot the source range before launching AI: reflow or LRU eviction during the
    // request must not change which text gets annotated.
    private data class SourceSelection(
        val chapterIndex: Int,
        val startOffset: Int,
        val endOffset: Int,
        val displayText: String,
        val chapterText: String
    ) {
        val sourceText get() = chapterText.substring(startOffset, endOffset)
    }

    private fun resolveSelection(sel: TextSelectionState): SourceSelection? {
        val options = _uiState.value.preferences.toTextCleanerOptions()
        val entry = lruCache.peek(sel.chapterIndex)?.takeIf { it.cleanerOptions == options } ?: return null
        if (sel.startOffset !in entry.cleanedText.indices ||
            sel.endOffset !in (sel.startOffset + 1)..entry.cleanedText.length ||
            entry.cleanedText.substring(sel.startOffset, sel.endOffset) != sel.selectedText
        ) return null
        val range = entry.offsetMapping.displayRangeToSource(sel.startOffset, sel.endOffset)
        if (range.isEmpty) return null
        return SourceSelection(sel.chapterIndex, range.start, range.endExclusive, sel.selectedText, entry.rawText)
    }

    fun savePendingSelectionHighlight(colorHex: Long, noteContent: String?) {
        val sel = resolveSelection(_uiState.value.pendingSelection ?: return) ?: return
        _uiState.update { it.copy(pendingSelection = null) }
        viewModelScope.launch { saveSourceHighlight(sel, colorHex, noteContent) }
    }

    private suspend fun saveSourceHighlight(sel: SourceSelection, colorHex: Long, noteContent: String?) {
        manageAnnotationUseCase.addOrMergeHighlight(
            bookId = bookId,
            chapterIndex = sel.chapterIndex,
            startOffset = sel.startOffset,
            endOffset = sel.endOffset,
            selectedText = sel.sourceText,
            colorHex = colorHex,
            noteContent = noteContent,
            coordSpace = TextCoordSpace.SOURCE_TEXT,
            chapterSourceText = sel.chapterText
        )
    }

    fun erasePendingSelectionHighlight() {
        val sel = _uiState.value.pendingSelection ?: return
        _uiState.update { it.copy(pendingSelection = null) }
        val currentCleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val entry = lruCache.peek(sel.chapterIndex)?.takeIf {
            it.cleanerOptions == currentCleanerOptions
        } ?: return
        val dispLen = entry.offsetMapping.displayLength
        if (sel.startOffset !in 0..dispLen || sel.endOffset !in (sel.startOffset + 1)..dispLen) {
            return
        }
        if (entry.cleanedText.substring(sel.startOffset, sel.endOffset) != sel.selectedText) {
            return
        }
        val sourceRange = entry.offsetMapping.displayRangeToSource(sel.startOffset, sel.endOffset)
        if (sourceRange.isEmpty) return

        viewModelScope.launch {
            manageAnnotationUseCase.eraseHighlightRange(
                bookId = bookId,
                chapterIndex = sel.chapterIndex,
                eraseStart = sourceRange.start,
                eraseEnd = sourceRange.endExclusive,
                coordSpace = TextCoordSpace.SOURCE_TEXT,
                chapterSourceText = entry.rawText
            )
        }
    }

    fun openAnnotationEditor(annotation: HighlightRange) {
        _uiState.update { it.copy(editingAnnotation = annotation) }
    }

    fun dismissAnnotationEditor() {
        _uiState.update { it.copy(editingAnnotation = null) }
    }

    fun saveEditedNote(annotationId: Long, noteContent: String?) {
        _uiState.update { it.copy(editingAnnotation = null) }
        viewModelScope.launch {
            manageAnnotationUseCase.updateNote(annotationId, noteContent)
        }
    }

    fun deleteAnnotation(annotationId: Long) {
        if (_uiState.value.editingAnnotation?.id == annotationId) {
            _uiState.update { it.copy(editingAnnotation = null) }
        }
        viewModelScope.launch {
            manageAnnotationUseCase.deleteAnnotation(annotationId)
        }
    }

    fun toggleCurrentChapterBookmark() {
        val state = _uiState.value
        val bookmarkSourceOffset = resolveCurrentSourceAnchorOffsetOrNull()
        if (bookmarkSourceOffset == null && !state.isCurrentChapterBookmarked) {
            return
        }
        val currentSlice = state.pages.getOrNull(state.targetPagerIndex)?.slice
        val preview = currentSlice?.text
            ?.replace('\n', ' ')
            ?.trim()
            ?.take(60)
            ?.ifEmpty { state.currentChapterTitle }
            ?: state.currentChapterTitle

        viewModelScope.launch {
            val added = manageAnnotationUseCase.toggleBookmark(
                bookId = bookId,
                chapterIndex = anchorChapterIndex,
                charOffset = bookmarkSourceOffset ?: 0,
                previewText = preview,
                coordSpace = TextCoordSpace.SOURCE_TEXT
            )
            _uiState.update {
                it.copy(statusMessage = if (added) "已添加书签" else "已取消书签")
            }
        }
    }

    fun jumpToAnnotation(annotation: HighlightRange) {
        jumpToChapter(
            chapterIndex = annotation.chapterIndex,
            targetCharOffset = annotation.startOffset,
            targetCoordSpace = annotation.coordSpace
        )
    }

    // --- Book Search & Anti-Spoiler ---

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                hasExecutedSearch = if (query.isBlank()) false else it.hasExecutedSearch,
                searchResults = if (query.isBlank()) emptyList() else it.searchResults
            )
        }
    }

    fun executeSearch() {
        val book = _uiState.value.book ?: return
        val query = _uiState.value.searchQuery.trim()
        if (query.isEmpty()) return

        val spoilerFree = _uiState.value.preferences.spoilerFreeMode
        val cleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val anchor = currentSpoilerAnchor()

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, hasExecutedSearch = true) }
            try {
                val hits = searchInBookUseCase(
                    book = book,
                    query = query,
                    anchor = anchor,
                    spoilerFreeMode = spoilerFree,
                    cleanerOptions = cleanerOptions
                )
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = hits
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        statusMessage = t.message ?: "检索过程发生异常"
                    )
                }
            }
        }
    }

    fun jumpToSearchResult(hit: SearchHit) {
        val targetSpace = when (hit.coordSpace) {
            SearchHitCoordSpace.SOURCE_TEXT -> TextCoordSpace.SOURCE_TEXT
            SearchHitCoordSpace.LEGACY_DISPLAY -> TextCoordSpace.LEGACY_DISPLAY
        }
        jumpToChapter(
            chapterIndex = hit.chapterIndex,
            targetCharOffset = hit.matchStartOffset,
            targetCoordSpace = targetSpace
        )
    }

    fun updateSpoilerFreeMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSpoilerFreeMode(enabled)
        }
    }

    // --- Typography & Cleaner Preferences ---

    fun updateFontSize(fontSizeSp: Float) {
        val clamped = fontSizeSp.coerceIn(ReaderPreferences.MIN_FONT_SIZE_SP, ReaderPreferences.MAX_FONT_SIZE_SP)
        if (_uiState.value.preferences.fontSizeSp == clamped) return
        viewModelScope.launch { preferencesRepository.updateFontSize(clamped) }
    }

    fun updateLineHeight(multiplier: Float) {
        val clamped = multiplier.coerceIn(
            ReaderPreferences.MIN_LINE_HEIGHT_MULTIPLIER,
            ReaderPreferences.MAX_LINE_HEIGHT_MULTIPLIER
        )
        if (_uiState.value.preferences.lineHeightMultiplier == clamped) return
        viewModelScope.launch { preferencesRepository.updateLineHeight(clamped) }
    }

    fun updateHorizontalMargin(marginDp: Int) {
        val clamped = marginDp.coerceIn(
            ReaderPreferences.MIN_HORIZONTAL_MARGIN_DP,
            ReaderPreferences.MAX_HORIZONTAL_MARGIN_DP
        )
        if (_uiState.value.preferences.horizontalMarginDp == clamped) return
        viewModelScope.launch { preferencesRepository.updateHorizontalMargin(clamped) }
    }

    fun updateParagraphSpacing(spacingDp: Int) {
        val clamped = spacingDp.coerceIn(
            ReaderPreferences.MIN_PARAGRAPH_SPACING_DP,
            ReaderPreferences.MAX_PARAGRAPH_SPACING_DP
        )
        if (_uiState.value.preferences.paragraphSpacingDp == clamped) return
        viewModelScope.launch { preferencesRepository.updateParagraphSpacing(clamped) }
    }

    fun updateTheme(theme: ReaderTheme) {
        if (theme == ReaderTheme.E_INK) return
        viewModelScope.launch { preferencesRepository.updateTheme(theme) }
    }

    fun updateFontFamily(fontFamily: ReaderFontFamily) {
        viewModelScope.launch { preferencesRepository.updateFontFamily(fontFamily) }
    }

    fun updatePageTurnMode(mode: PageTurnMode) {
        viewModelScope.launch { preferencesRepository.updatePageTurnMode(mode) }
    }

    fun updateVolumeKeyPageTurn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateVolumeKeyPageTurn(enabled) }
    }

    fun updateJustifiedAlignment(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateJustifiedAlignment(enabled) }
    }

    fun updateShowPaperTexture(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateShowPaperTexture(enabled) }
    }

    fun updateShowBottomProgressLine(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateShowBottomProgressLine(enabled) }
    }

    fun updateReaderBrightness(brightness: Float) {
        val clamped = if (brightness < 0f) {
            ReaderPreferences.FOLLOW_SYSTEM_BRIGHTNESS
        } else {
            brightness.coerceIn(ReaderPreferences.MIN_BRIGHTNESS, ReaderPreferences.MAX_BRIGHTNESS)
        }
        if (_uiState.value.preferences.readerBrightness == clamped) return
        viewModelScope.launch { preferencesRepository.updateReaderBrightness(clamped) }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun cycleQuickTheme() {
        val currentPrefs = _uiState.value.preferences
        if (currentPrefs.einkMode) {
            showStatusMessage("已开启全局墨水屏模式，关闭后可切换阅读纸色")
            return
        }
        val paperThemes = ReaderTheme.paperThemes
        val currentIndex = paperThemes.indexOf(currentPrefs.preferredPaperTheme).let {
            if (it >= 0) it else 0
        }
        val next = paperThemes[(currentIndex + 1) % paperThemes.size]
        updateTheme(next)
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateUseDynamicColor(enabled) }
    }

    fun updateEinkMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateEinkMode(enabled) }
    }

    fun updateCleanerEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateCleanerEnabled(enabled) }
    }

    fun updateMergeBlankLines(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateMergeBlankLines(enabled) }
    }

    fun updateFixHardLineBreaks(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateFixHardLineBreaks(enabled) }
    }

    fun updateAddCjkSpacing(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateAddCjkSpacing(enabled) }
    }

    fun updateNormalizeParagraphIndent(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateNormalizeParagraphIndent(enabled) }
    }

    fun updateChineseConversionMode(mode: ChineseConversionMode) {
        viewModelScope.launch { preferencesRepository.updateChineseConversionMode(mode) }
    }

    fun updateFocusLineMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateFocusLineMode(enabled) }
    }

    fun updateFocusLineSensitivity(sensitivity: Float) {
        viewModelScope.launch { preferencesRepository.updateFocusLineSensitivity(sensitivity) }
    }

    fun markReaderGuideSeen() {
        viewModelScope.launch { preferencesRepository.updateHasSeenReaderGuide(true) }
    }

    fun dismissOversizedLineWarning() {
        oversizedWarningDismissed = true
        _uiState.update { it.copy(oversizedLineWarningVisible = false) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    suspend fun removeMissingBookRecord() {
        bookRepository.deleteBook(bookId)
    }

    fun persistProgressImmediate() {
        if (!anchorInitialized || anchorCoordSpace != TextCoordSpace.SOURCE_TEXT) return
        progressWriter.flushAsync(
            ReadingProgressSnapshot(
                bookId = bookId,
                chapterIndex = anchorChapterIndex,
                charOffset = anchorCharOffset,
                coordSpace = TextCoordSpace.SOURCE_TEXT
            )
        )
    }

    private fun persistProgressAsync(
        chapterIndex: Int,
        charOffset: Int,
        coordSpace: TextCoordSpace
    ) {
        progressWriter.submit(
            ReadingProgressSnapshot(
                bookId = bookId,
                chapterIndex = chapterIndex,
                charOffset = charOffset,
                coordSpace = coordSpace
            )
        )
    }

    private data class ChapterReadyOutcome(
        val showOversizedWarning: Boolean = false
    )

    private fun scheduleWindowRefresh() {
        val book = _uiState.value.book ?: return
        val chapters = _uiState.value.chapters
        val spec = paginationSpec ?: return
        val callback = measureCallback ?: return
        if (!spec.isValid || chapters.isEmpty()) return

        val cleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        val targetChapterIdx = anchorChapterIndex.coerceIn(0, chapters.lastIndex)
        val activeAlreadyInWindow = _uiState.value.pages.any { it.chapterIndex == targetChapterIdx } &&
            lruCache.peek(targetChapterIdx)?.let {
                it.cleanerOptions == cleanerOptions && it.paginationSpec == spec
            } == true

        val refreshGeneration = ++activeRefreshGeneration
        // Cancel any in-flight neighbor preload AND superseded active load so the new active
        // chapter enters the dedicated single-thread pagination queue with top priority.
        preloadJob?.cancel()
        preloadJob = null
        activeLoadJob?.cancel()
        activeLoadJob = viewModelScope.launch {
            try {
                val activeOutcome = ensureChapterReady(
                    book = book,
                    chapter = chapters[targetChapterIdx],
                    cleanerOptions = cleanerOptions,
                    spec = spec,
                    callback = callback,
                    isActiveChapter = true,
                    refreshGeneration = refreshGeneration
                )
                coroutineContext.ensureActive()
                if (refreshGeneration != activeRefreshGeneration || targetChapterIdx != anchorChapterIndex) {
                    return@launch
                }

                if (activeOutcome.showOversizedWarning) {
                    _uiState.update { it.copy(oversizedLineWarningVisible = true) }
                }

                if (!activeAlreadyInWindow) {
                    emitWindowFromCache()
                }

                val neighborIndices = listOf(targetChapterIdx + 1, targetChapterIdx - 1)
                    .filter { it in chapters.indices }
                if (neighborIndices.isNotEmpty()) {
                    preloadJob = launchNeighborPreload(
                        book = book,
                        chapters = chapters,
                        targetChapterIdx = targetChapterIdx,
                        neighborIndices = neighborIndices,
                        cleanerOptions = cleanerOptions,
                        spec = spec,
                        callback = callback,
                        refreshGeneration = refreshGeneration
                    )
                } else if (activeAlreadyInWindow) {
                    if (isUserScrolling) {
                        pendingWindowRebuild = true
                    } else {
                        emitWindowFromCache()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (missing: BookFileMissingException) {
                if (refreshGeneration != activeRefreshGeneration) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isFileMissing = true,
                        errorMessage = missing.message ?: "本地书籍文件丢失"
                    )
                }
            } catch (t: Throwable) {
                if (refreshGeneration != activeRefreshGeneration) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.message ?: "加载章节失败"
                    )
                }
            }
        }
    }

    private fun launchNeighborPreload(
        book: Book,
        chapters: List<Chapter>,
        targetChapterIdx: Int,
        neighborIndices: List<Int>,
        cleanerOptions: TextCleanerOptions,
        spec: PaginationSpec,
        callback: MeasureCallback,
        refreshGeneration: Long
    ): Job = viewModelScope.launch {
        for (neighborIdx in neighborIndices) {
            coroutineContext.ensureActive()
            if (refreshGeneration != activeRefreshGeneration || targetChapterIdx != anchorChapterIndex) {
                return@launch
            }
            try {
                ensureChapterReady(
                    book = book,
                    chapter = chapters[neighborIdx],
                    cleanerOptions = cleanerOptions,
                    spec = spec,
                    callback = callback,
                    isActiveChapter = false,
                    refreshGeneration = refreshGeneration
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Neighbor preload failures must never overwrite or disrupt the active chapter UI.
            }
        }

        coroutineContext.ensureActive()
        if (refreshGeneration != activeRefreshGeneration || targetChapterIdx != anchorChapterIndex) {
            return@launch
        }

        // Refresh active chapter recency so it stays MRU after preloading neighbors.
        lruCache.get(targetChapterIdx)

        if (isUserScrolling) {
            pendingWindowRebuild = true
        } else {
            emitWindowFromCache()
        }
    }

    private suspend fun ensureChapterReady(
        book: Book,
        chapter: Chapter,
        cleanerOptions: TextCleanerOptions,
        spec: PaginationSpec,
        callback: MeasureCallback,
        isActiveChapter: Boolean,
        refreshGeneration: Long
    ): ChapterReadyOutcome {
        val cached = lruCache.get(chapter.chapterIndex)
        if (cached != null && cached.cleanerOptions == cleanerOptions && cached.paginationSpec == spec) {
            return ChapterReadyOutcome()
        }

        val (rawText, cleanedText, offsetMapping) = if (cached != null) {
            if (cached.cleanerOptions == cleanerOptions) {
                Triple(cached.rawText, cached.cleanedText, cached.offsetMapping)
            } else {
                val cleaned = loadChapterPagesUseCase.cleanTextWithMappingAsync(cached.rawText, cleanerOptions)
                Triple(cached.rawText, cleaned.text, cleaned.mapping)
            }
        } else {
            val loaded = loadChapterPagesUseCase.loadCleanChapterText(book, chapter, cleanerOptions)
            Triple(loaded.rawText, loaded.cleanedText, loaded.offsetMapping)
        }

        coroutineContext.ensureActive()
        if (refreshGeneration != activeRefreshGeneration) {
            throw CancellationException("Refresh superseded before pagination")
        }

        val currentContext = coroutineContext
        val (pages, _) = try {
            loadChapterPagesUseCase.paginateAsync(
                cleanedText = cleanedText,
                anchorCharOffset = 0,
                measureCallback = callback,
                isCancelled = {
                    !currentContext.isActive ||
                        refreshGeneration != activeRefreshGeneration ||
                        (isActiveChapter && chapter.chapterIndex != anchorChapterIndex)
                }
            )
        } catch (cancelled: PaginationCancelledException) {
            throw CancellationException("Pagination cancelled", cancelled)
        }

        coroutineContext.ensureActive()
        if (refreshGeneration != activeRefreshGeneration) {
            throw CancellationException("Refresh superseded after pagination")
        }
        if (isActiveChapter && chapter.chapterIndex != anchorChapterIndex) {
            throw CancellationException("Active chapter changed during pagination")
        }

        val showOversized = if (isActiveChapter && !oversizedWarningDismissed) {
            loadChapterPagesUseCase.hasOversizedSingleLineAsync(cleanedText, OVERSIZED_LINE_CHAR_THRESHOLD)
        } else {
            false
        }

        coroutineContext.ensureActive()
        if (refreshGeneration != activeRefreshGeneration) {
            throw CancellationException("Refresh superseded after oversized line scan")
        }
        if (isActiveChapter && chapter.chapterIndex != anchorChapterIndex) {
            throw CancellationException("Active chapter changed after oversized line scan")
        }

        lruCache.put(
            CachedChapter(
                chapterIndex = chapter.chapterIndex,
                title = chapter.title,
                rawText = rawText,
                cleanedText = cleanedText,
                offsetMapping = offsetMapping,
                cleanerOptions = cleanerOptions,
                paginationSpec = spec,
                pages = pages
            )
        )

        return ChapterReadyOutcome(
            showOversizedWarning = showOversized
        )
    }

    private fun emitWindowFromCache() {
        val chapters = _uiState.value.chapters
        val spec = paginationSpec ?: return
        val cleanerOptions = _uiState.value.preferences.toTextCleanerOptions()
        if (chapters.isEmpty()) return

        val currIdx = anchorChapterIndex.coerceIn(0, chapters.lastIndex)
        val currEntry = lruCache.peek(currIdx)?.takeIf {
            it.cleanerOptions == cleanerOptions && it.paginationSpec == spec
        } ?: return

        val prevEntry = if (currIdx > 0) {
            lruCache.peek(currIdx - 1)?.takeIf {
                it.cleanerOptions == cleanerOptions && it.paginationSpec == spec
            }
        } else null

        val nextEntry = if (currIdx + 1 < chapters.size) {
            lruCache.peek(currIdx + 1)?.takeIf {
                it.cleanerOptions == cleanerOptions && it.paginationSpec == spec
            }
        } else null

        val windowItems = ArrayList<ReaderPageItem>()
        prevEntry?.let { appendChapterPages(windowItems, it) }
        val currentStartOffsetInWindow = windowItems.size
        appendChapterPages(windowItems, currEntry)
        nextEntry?.let { appendChapterPages(windowItems, it) }

        val displayAnchorOffset = when (anchorCoordSpace) {
            TextCoordSpace.SOURCE_TEXT -> {
                val safeSource = anchorCharOffset.coerceIn(0, currEntry.offsetMapping.sourceLength)
                currEntry.offsetMapping.sourceOffsetToDisplay(safeSource, MappingBias.START)
            }
            TextCoordSpace.LEGACY_DISPLAY -> {
                // Safe degradation for unmigrated legacy offsets: clamp directly into current
                // DisplayText without pretending the legacy offset was converted to SourceText.
                anchorCharOffset.coerceIn(0, currEntry.cleanedText.length)
            }
        }

        val targetPageInChapter = paginator.findPageIndexForOffset(currEntry.pages, displayAnchorOffset)
        val targetPagerIdx = (currentStartOffsetInWindow + targetPageInChapter)
            .coerceIn(0, (windowItems.size - 1).coerceAtLeast(0))
        val targetSlice = currEntry.pages.getOrNull(targetPageInChapter)
        if (targetSlice != null) {
            val safeDispEnd = targetSlice.endCharOffset.coerceIn(0, currEntry.offsetMapping.displayLength)
            currentPageEndOffset = currEntry.offsetMapping.displayOffsetToSource(safeDispEnd, MappingBias.END)
        } else {
            currentPageEndOffset = 0
        }

        _uiState.update { state ->
            state.copy(
                currentChapterIndex = currIdx,
                currentCharOffset = anchorCharOffset,
                currentPageEndOffset = currentPageEndOffset,
                currentPageInChapter = targetPageInChapter,
                currentChapterTotalPages = currEntry.pages.size.coerceAtLeast(1),
                pages = windowItems,
                targetPagerIndex = targetPagerIdx,
                windowGeneration = state.windowGeneration + 1L,
                isLoading = false,
                isFileMissing = false,
                errorMessage = null
            )
        }
        refreshAnnotationProjection()
    }

    private fun appendChapterPages(out: MutableList<ReaderPageItem>, entry: CachedChapter) {
        val total = entry.pages.size.coerceAtLeast(1)
        if (entry.pages.isEmpty()) {
            out += ReaderPageItem(
                chapterIndex = entry.chapterIndex,
                chapterTitle = entry.title,
                pageInChapter = 0,
                totalPagesInChapter = 1,
                slice = com.inktrail.reader.domain.model.PageSlice(0, 0, 0, "")
            )
            return
        }
        for (slice in entry.pages) {
            out += ReaderPageItem(
                chapterIndex = entry.chapterIndex,
                chapterTitle = entry.title,
                pageInChapter = slice.pageIndex,
                totalPagesInChapter = total,
                slice = slice
            )
        }
    }

    fun onReadingForegroundChanged(isForeground: Boolean) {
        if (isForeground) {
            if (activeSessionStartMs == null) {
                activeSessionStartMs = System.currentTimeMillis()
            }
            if (readingTimerJob?.isActive != true) {
                readingTimerJob = viewModelScope.launch {
                    while (true) {
                        kotlinx.coroutines.delay(5_000L)
                        tickReadingTime(forceFlush = unpersistedReadingSeconds >= 10L)
                    }
                }
            }
        } else {
            readingTimerJob?.cancel()
            readingTimerJob = null
            tickReadingTime(forceFlush = true)
            activeSessionStartMs = null
        }
    }

    private fun tickReadingTime(forceFlush: Boolean) {
        val startedAt = activeSessionStartMs ?: return
        val now = System.currentTimeMillis()
        val deltaSec = ((now - startedAt) / 1000L).coerceAtLeast(0L)
        if (deltaSec > 0L) {
            activeSessionStartMs = startedAt + deltaSec * 1000L
            unpersistedReadingSeconds += deltaSec
            _uiState.update { it.copy(sessionReadingSeconds = it.sessionReadingSeconds + deltaSec) }
        }
        if (forceFlush && unpersistedReadingSeconds > 0L) {
            val toPersist = unpersistedReadingSeconds
            unpersistedReadingSeconds = 0L
            persistScope.launch {
                runCatching {
                    bookRepository.addReadingTime(bookId, toPersist)
                    preferencesRepository.addReadingTime(toPersist)
                }
            }
        }
    }

    override fun onCleared() {
        readingTimerJob?.cancel()
        tickReadingTime(forceFlush = true)
        activeSessionStartMs = null
        preloadJob?.cancel()
        preloadJob = null
        activeLoadJob?.cancel()
        activeLoadJob = null
        val finalSnapshot = if (anchorInitialized && anchorCoordSpace == TextCoordSpace.SOURCE_TEXT) {
            ReadingProgressSnapshot(
                bookId = bookId,
                chapterIndex = anchorChapterIndex,
                charOffset = anchorCharOffset,
                coordSpace = TextCoordSpace.SOURCE_TEXT
            )
        } else {
            null
        }
        val progressBarrier = progressWriter.enqueueAndGetBarrier(finalSnapshot)
        val touchJob = lastReadAtJob
        if (progressBarrier == null && (touchJob == null || !touchJob.isActive)) {
            persistScope.cancel()
        } else {
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            persistScope.launch(start = CoroutineStart.ATOMIC) {
                withContext(NonCancellable) {
                    touchJob?.join()
                    progressBarrier?.await()
                    persistScope.cancel()
                }
            }
        }
        super.onCleared()
    }

    companion object {
        private const val OVERSIZED_LINE_CHAR_THRESHOLD = 4000
        private const val AI_EXPLANATION_HIGHLIGHT_COLOR = 0xFF93C5FDL
        private val SENTENCE_BOUNDARY_CHARS = setOf('。', '！', '？', '；', '\n', '.', '!', '?', ';')
        private val CLAUSE_BOUNDARY_CHARS = setOf('，', ',', '、', '：', ':', '”', '」')

        internal fun hasOversizedSingleLine(text: String): Boolean {
            if (text.length <= OVERSIZED_LINE_CHAR_THRESHOLD) return false
            var lineStart = 0
            for (i in text.indices) {
                if (text[i] == '\n') {
                    if (i - lineStart > OVERSIZED_LINE_CHAR_THRESHOLD) return true
                    lineStart = i + 1
                }
            }
            return (text.length - lineStart) > OVERSIZED_LINE_CHAR_THRESHOLD
        }

        internal fun findSentenceBounds(
            text: String,
            startOffset: Int,
            endOffset: Int
        ): Pair<Int, Int> {
            if (text.isEmpty()) return 0 to 0
            var left = startOffset.coerceIn(0, text.lastIndex)
            while (left > 0 && text[left - 1] !in SENTENCE_BOUNDARY_CHARS) {
                left--
            }
            while (left < text.length && text[left].isWhitespace()) {
                left++
            }

            var right = endOffset.coerceIn(left, text.length)
            while (right < text.length && text[right] !in SENTENCE_BOUNDARY_CHARS) {
                right++
            }
            if (right < text.length && text[right] != '\n') {
                right++
            }
            return left to right.coerceAtLeast(left)
        }

        internal fun findClauseBounds(text: String, anchorOffset: Int): Pair<Int, Int> {
            if (text.isEmpty()) return 0 to 0
            val clamped = anchorOffset.coerceIn(0, text.lastIndex)
            var left = clamped
            while (left > 0 &&
                text[left - 1] !in SENTENCE_BOUNDARY_CHARS &&
                text[left - 1] !in CLAUSE_BOUNDARY_CHARS
            ) {
                left--
            }
            while (left < text.length && text[left].isWhitespace()) {
                left++
            }

            var right = clamped + 1
            while (right < text.length &&
                text[right] !in SENTENCE_BOUNDARY_CHARS &&
                text[right] !in CLAUSE_BOUNDARY_CHARS
            ) {
                right++
            }
            if (right <= left) {
                right = (left + 1).coerceAtMost(text.length)
            }
            return left to right
        }
    }
}
