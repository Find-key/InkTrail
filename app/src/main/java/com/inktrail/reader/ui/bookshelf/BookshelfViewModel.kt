package com.inktrail.reader.ui.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.domain.repository.ReaderPreferencesRepository
import com.inktrail.reader.domain.usecase.AiAssistantUseCase
import com.inktrail.reader.domain.usecase.ImportBookUseCase
import com.inktrail.reader.engine.ai.LlmConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BookshelfViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val importBookUseCase: ImportBookUseCase,
    private val preferencesRepository: ReaderPreferencesRepository,
    private val aiAssistantUseCase: AiAssistantUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(BookshelfUiState())
    val uiState: StateFlow<BookshelfUiState> = _uiState.asStateFlow()

    private var importJob: Job? = null
    private var heroChapterJob: Job? = null

    init {
        viewModelScope.launch {
            bookRepository.observeBooks().collect { books ->
                _uiState.update { state ->
                    val refreshedInfoBook = state.infoBook?.let { current ->
                        books.find { it.id == current.id } ?: current
                    }
                    state.copy(
                        books = books,
                        infoBook = refreshedInfoBook,
                        isLoading = false
                    )
                }
                refreshHeroChapterTitle(books)
            }
        }
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        preferences = prefs,
                        useDynamicColor = prefs.useDynamicColor,
                        einkMode = prefs.einkMode
                    )
                }
            }
        }
    }

    private fun refreshHeroChapterTitle(books: List<Book>) {
        val hero = books.filter { it.lastReadAt > 0L }.maxByOrNull { it.lastReadAt }
            ?: books.firstOrNull()
        if (hero == null) {
            _uiState.update { it.copy(heroChapterTitle = null) }
            return
        }
        heroChapterJob?.cancel()
        heroChapterJob = viewModelScope.launch {
            val chapterTitle = runCatching {
                bookRepository.getChapter(hero.id, hero.currentChapterIndex)?.title
            }.getOrNull()
            _uiState.update { it.copy(heroChapterTitle = chapterTitle) }
        }
    }

    fun onImportBookUri(uriString: String) {
        if (_uiState.value.isImporting) return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            importBookUseCase(uriString).collect { progress ->
                when (progress) {
                    is ImportProgress.Completed -> {
                        _uiState.update {
                            it.copy(
                                importProgress = null,
                                errorMessage = null
                            )
                        }
                    }
                    is ImportProgress.Failed -> {
                        _uiState.update {
                            it.copy(
                                importProgress = null,
                                errorMessage = progress.message
                            )
                        }
                    }
                    else -> {
                        _uiState.update { it.copy(importProgress = progress) }
                    }
                }
            }
        }
    }

    fun toggleLayoutMode() {
        _uiState.update { it.copy(isGridMode = !it.isGridMode) }
    }

    fun toggleSearchBar() {
        _uiState.update { state ->
            val nextVisible = !state.isSearchBarVisible
            state.copy(
                isSearchBarVisible = nextVisible,
                searchQuery = if (nextVisible) state.searchQuery else ""
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateSortOrder(order: BookshelfSortOrder) {
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun updateFilter(filter: BookshelfFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun selectHomeTab(tab: HomeTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateUseDynamicColor(enabled) }
    }

    fun updateEinkMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateEinkMode(enabled) }
    }

    fun updateTheme(theme: ReaderTheme) {
        if (theme == ReaderTheme.E_INK) return
        viewModelScope.launch { preferencesRepository.updateTheme(theme) }
    }

    fun updatePageTurnMode(mode: PageTurnMode) {
        viewModelScope.launch { preferencesRepository.updatePageTurnMode(mode) }
    }

    fun updateVolumeKeyPageTurn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateVolumeKeyPageTurn(enabled) }
    }

    fun updateSpoilerFreeMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateSpoilerFreeMode(enabled) }
    }

    fun updateShowPaperTexture(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateShowPaperTexture(enabled) }
    }

    fun updateShowBottomProgressLine(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateShowBottomProgressLine(enabled) }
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

    fun openBookInfo(book: Book) {
        _uiState.update { it.copy(infoBook = book) }
    }

    fun dismissBookInfo() {
        _uiState.update { it.copy(infoBook = null) }
    }

    fun requestDeleteBook(book: Book) {
        _uiState.update { it.copy(infoBook = null, pendingDeleteBook = book) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteBook = null) }
    }

    fun confirmDeleteBook() {
        val target = _uiState.value.pendingDeleteBook ?: return
        _uiState.update { it.copy(pendingDeleteBook = null) }
        viewModelScope.launch {
            bookRepository.deleteBook(target.id)
        }
    }

    fun setBookCoverPalette(bookId: String, paletteIndex: Int?) {
        viewModelScope.launch {
            val coverSpec = paletteIndex?.let {
                "${com.inktrail.reader.data.local.storage.AndroidBookFileStorage.PALETTE_PREFIX}$it"
            }
            runCatching {
                bookRepository.updateBookCover(bookId, coverSpec)
            }.onFailure { t ->
                _uiState.update { it.copy(errorMessage = t.message ?: "更新封面失败") }
            }
        }
    }

    fun setBookCoverImageUri(bookId: String, uriString: String) {
        viewModelScope.launch {
            runCatching {
                bookRepository.setBookCoverFromImageUri(bookId, uriString)
            }.onFailure { t ->
                _uiState.update { it.copy(errorMessage = t.message ?: "设置封面图片失败") }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun saveLlmConfig(baseUrl: String, apiKey: String, model: String) {
        viewModelScope.launch {
            preferencesRepository.updateLlmBaseUrl(baseUrl)
            preferencesRepository.updateLlmApiKey(apiKey)
            preferencesRepository.updateLlmModel(model)
        }
    }

    fun testLlmConnection(baseUrl: String, apiKey: String, model: String) {
        viewModelScope.launch {
            preferencesRepository.updateLlmBaseUrl(baseUrl)
            preferencesRepository.updateLlmApiKey(apiKey)
            preferencesRepository.updateLlmModel(model)
            _uiState.update { it.copy(llmTestState = LlmConnectionTestState.Testing) }
            val config = LlmConfig(baseUrl = baseUrl.trim(), apiKey = apiKey.trim(), model = model.trim())
            runCatching {
                aiAssistantUseCase.testConnection(config)
            }.onSuccess { reply ->
                _uiState.update {
                    it.copy(llmTestState = LlmConnectionTestState.Success("连接成功（响应：${reply.take(24)}）"))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(llmTestState = LlmConnectionTestState.Error(err.message ?: "连接失败"))
                }
            }
        }
    }

    fun resetLlmTestState() {
        _uiState.update { it.copy(llmTestState = LlmConnectionTestState.Idle) }
    }

    fun replayReaderGuide() {
        viewModelScope.launch {
            preferencesRepository.updateHasSeenReaderGuide(false)
            _uiState.update { it.copy(errorMessage = "已重置操作引导，下次打开任意书籍时将再次展示") }
        }
    }
}
