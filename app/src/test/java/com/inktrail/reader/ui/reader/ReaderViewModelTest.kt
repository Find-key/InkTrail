package com.inktrail.reader.ui.reader

import androidx.lifecycle.SavedStateHandle
import com.inktrail.reader.data.local.storage.BookFileMissingException
import com.inktrail.reader.di.createPaginationDispatcher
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
import com.inktrail.reader.engine.ai.TermExplanationResult
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.Paginator
import com.inktrail.reader.engine.search.BookSearchEngine
import com.inktrail.reader.engine.search.SearchHit
import com.inktrail.reader.engine.search.SearchHitCoordSpace
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        bookId: String,
        bookRepo: BookRepository,
        prefsRepo: ReaderPreferencesRepository,
        annotationRepo: AnnotationRepository = defaultAnnotationRepo(),
        paginationDispatcher: kotlinx.coroutines.CoroutineDispatcher = testDispatcher,
        assistant: AiAssistantUseCase = mockk(relaxed = true)
    ): ReaderViewModel {
        return ReaderViewModel(
            savedStateHandle = SavedStateHandle(mapOf("bookId" to bookId)),
            bookRepository = bookRepo,
            preferencesRepository = prefsRepo,
            annotationRepository = annotationRepo,
            loadChapterPagesUseCase = LoadChapterPagesUseCase(
                bookRepository = bookRepo,
                textCleaner = TextCleaner(),
                paginator = Paginator(),
                defaultDispatcher = testDispatcher,
                paginationDispatcher = paginationDispatcher
            ),
            searchInBookUseCase = SearchInBookUseCase(
                bookRepository = bookRepo,
                textCleaner = TextCleaner(),
                searchEngine = BookSearchEngine(),
                ioDispatcher = testDispatcher
            ),
            manageAnnotationUseCase = ManageAnnotationUseCase(annotationRepo),
            aiAssistantUseCase = assistant,
            paginator = Paginator()
        )
    }

    private fun defaultAnnotationRepo(): AnnotationRepository {
        val repo = mockk<AnnotationRepository>(relaxed = true)
        every { repo.observeAllAnnotations(any()) } returns flowOf(emptyList())
        return repo
    }

    @Test
    fun `loads saved chapter anchor, preloads neighbors, and preserves anchor on reflow`() = runTest {
        val book = Book(
            id = "book-1",
            title = "墨辙测试",
            filePath = "/tmp/book-1.txt",
            fileSizeBytes = 2048L,
            charsetName = "UTF-8",
            totalChapters = 4,
            currentChapterIndex = 1,
            currentCharOffset = 45,
            lastReadAt = 100L,
            createdAt = 50L
        )
        val chapters = (0..3).map { idx ->
            Chapter(
                id = idx.toLong() + 1L,
                bookId = "book-1",
                chapterIndex = idx,
                title = "第${idx + 1}章",
                startByteOffset = idx * 500L,
                endByteOffset = (idx + 1) * 500L
            )
        }

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("book-1") } returns flowOf(book)
        every { repo.observeChapters("book-1") } returns flowOf(chapters)
        coEvery { repo.readChapterRawText(book, any()) } answers {
            val ch = secondArg<Chapter>()
            "第${ch.chapterIndex + 1}章内容：".plus("墨辙流式分页验证。".repeat(12))
        }

        val prefsFlow = MutableStateFlow(ReaderPreferences())
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("book-1", repo, prefsRepo)

        val wideCallback = MeasureCallback { text, start -> minOf(text.length, start + 40) }
        val wideSpec = PaginationSpec(900, 1400, 18f, 1.6f, 20, 10)
        viewModel.updatePaginationEnv(wideSpec, wideCallback)

        val state1 = viewModel.uiState.value
        assertFalse(state1.isLoading)
        assertEquals(1, state1.currentChapterIndex)
        assertEquals(setOf(0, 1, 2), state1.pages.map { it.chapterIndex }.toSet())
        val targetSlice1 = state1.pages[state1.targetPagerIndex].slice
        assertTrue(45 in targetSlice1.startCharOffset until targetSlice1.endCharOffset)

        val narrowCallback = MeasureCallback { text, start -> minOf(text.length, start + 18) }
        val narrowSpec = PaginationSpec(600, 1000, 24f, 1.6f, 20, 10)
        viewModel.updatePaginationEnv(narrowSpec, narrowCallback)

        val state2 = viewModel.uiState.value
        val targetSlice2 = state2.pages[state2.targetPagerIndex].slice
        assertTrue(45 in targetSlice2.startCharOffset until targetSlice2.endCharOffset)

        val ch2FirstPage = state2.pages.first { it.chapterIndex == 2 }
        viewModel.onPageSettled(ch2FirstPage)

        val state3 = viewModel.uiState.value
        assertEquals(2, state3.currentChapterIndex)
        assertEquals(setOf(1, 2, 3), state3.pages.map { it.chapterIndex }.toSet())
        coVerify(atLeast = 1) {
            repo.updateReadingProgress("book-1", 2, ch2FirstPage.slice.startCharOffset)
        }
    }

    @Test
    fun `surfaces missing file error cleanly and deletes record on recovery action`() = runTest {
        val book = Book("b2", "丢失", "/tmp/missing.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b2", 0, "第一章", 0L, 100L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b2") } returns flowOf(book)
        every { repo.observeChapters("b2") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } throws BookFileMissingException("/tmp/missing.txt")

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val viewModel = createViewModel("b2", repo, prefsRepo)
        viewModel.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 100) }
        )

        val state = viewModel.uiState.value
        assertTrue(state.isFileMissing)
        assertFalse(state.isLoading)
        assertTrue(state.errorMessage?.contains("missing.txt") == true)

        viewModel.removeMissingBookRecord()
        coVerify(exactly = 1) { repo.deleteBook("b2") }
    }

    @Test
    fun `toggling cleaner options remaps anchor to keep reading sentence on target page`() = runTest {
        val rawBody = buildString {
            append("第一章 序幕\n\n\n")
            append("这是一段很长的前言文字，用于拉开偏移。\n".repeat(4))
            append("关键锚点句子在这里，不能飘走。\n")
            append("后续段落文字内容。".repeat(6))
        }
        val book = Book("b3", "清洗测试", "/tmp/b3.txt", 1000L, "UTF-8", 2, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b3", 0, "第一章 序幕", 0L, 500L)
        val ch1 = Chapter(2L, "b3", 1, "第二章", 500L, 1000L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b3") } returns flowOf(book)
        every { repo.observeChapters("b3") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawBody
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章内容。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(cleanerEnabled = true, normalizeParagraphIndent = false))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b3", repo, prefsRepo)
        val callback = MeasureCallback { text, start -> minOf(text.length, start + 35) }
        viewModel.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        val anchorPage = viewModel.uiState.value.pages.first { it.slice.text.contains("关键锚点句子") }
        viewModel.onPageSettled(anchorPage)

        prefsFlow.value = ReaderPreferences(cleanerEnabled = false, normalizeParagraphIndent = true)

        val reflowedState = viewModel.uiState.value
        val activeSlice = reflowedState.pages[reflowedState.targetPagerIndex].slice
        assertTrue(
            "Expected active page after cleaner toggle to preserve anchor, got: ${activeSlice.text}",
            activeSlice.text.contains("关键锚点句子") || activeSlice.text.contains("不能飘走")
        )
    }

    @Test
    fun `panel state transitions and quick theme cycling update state and preferences`() = runTest {
        val book = Book("b4", "面板测试", "/tmp/b4.txt", 200L, "UTF-8", 2, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b4", 0, "第一章", 0L, 100L)
        val ch1 = Chapter(2L, "b4", 1, "第二章", 100L, 200L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b4") } returns flowOf(book)
        every { repo.observeChapters("b4") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, any()) } returns "正文测试内容。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(theme = ReaderTheme.PAPER_WHITE))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b4", repo, prefsRepo)

        viewModel.toggleMenu()
        assertTrue(viewModel.uiState.value.isMenuVisible)

        viewModel.openChapterDrawer()
        assertFalse(viewModel.uiState.value.isMenuVisible)
        assertEquals(ReaderPanel.CHAPTER_DRAWER, viewModel.uiState.value.activePanel)

        viewModel.openTypographySettings()
        assertEquals(ReaderPanel.TYPOGRAPHY_SETTINGS, viewModel.uiState.value.activePanel)

        viewModel.openSearchSheet()
        assertEquals(ReaderPanel.SEARCH_SHEET, viewModel.uiState.value.activePanel)

        viewModel.openAnnotationsSheet()
        assertEquals(ReaderPanel.ANNOTATIONS_SHEET, viewModel.uiState.value.activePanel)

        viewModel.closeActivePanel()
        assertEquals(ReaderPanel.NONE, viewModel.uiState.value.activePanel)

        viewModel.cycleQuickTheme()
        coVerify(exactly = 1) { prefsRepo.updateTheme(ReaderTheme.PARCHMENT) }

        viewModel.updateFocusLineMode(true)
        coVerify(exactly = 1) { prefsRepo.updateFocusLineMode(true) }
    }

    @Test
    fun `search and visible annotations respond in real time to spoiler free mode toggle`() = runTest {
        val book = Book("b5", "防剧透测试", "/tmp/b5.txt", 300L, "UTF-8", 2, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b5", 0, "第一章", 0L, 150L)
        val ch1 = Chapter(2L, "b5", 1, "第二章", 150L, 300L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b5") } returns flowOf(book)
        every { repo.observeChapters("b5") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.getChapters("b5") } returns listOf(ch0, ch1)
        coEvery { repo.readChapterRawText(book, ch0) } returns "第一章出现密钥线索。"
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章揭晓最终密钥真相。"

        val annotationsFlow = MutableStateFlow(
            listOf(
                HighlightRange(1L, "b5", 0, 0, 5, "第一章出现", null, 0xFFFFE082L),
                HighlightRange(2L, "b5", 1, 0, 5, "第二章揭晓", "剧透笔记", 0xFFFFE082L)
            )
        )
        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b5") } returns annotationsFlow

        val prefsFlow = MutableStateFlow(ReaderPreferences(spoilerFreeMode = true))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b5", repo, prefsRepo, annotationRepo)
        viewModel.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 100) }
        )

        // Under spoilerFreeMode = true at chapter 0, chapter 1 annotation is hidden
        assertEquals(1, viewModel.uiState.value.visibleAnnotations.size)

        viewModel.openSearchSheet()
        viewModel.updateSearchQuery("密钥")
        viewModel.executeSearch()
        assertEquals(1, viewModel.uiState.value.searchResults.size)
        assertEquals(0, viewModel.uiState.value.searchResults.single().chapterIndex)

        // Toggle spoilerFreeMode OFF -> both search results AND future annotations appear live
        prefsFlow.value = ReaderPreferences(spoilerFreeMode = false)
        assertEquals(2, viewModel.uiState.value.visibleAnnotations.size)
        assertEquals(2, viewModel.uiState.value.searchResults.size)
    }

    @Test
    fun `selection sentence expansion, highlight save, erase, bookmark and oversized line detection work`() = runTest {
        val oversizedLine = "墨".repeat(4200)
        val chapterText = "前面句子。这里是目标短语，点击后应该扩展。\n$oversizedLine"
        val book = Book("b6", "批注测试", "/tmp/b6.txt", 9000L, "UTF-8", 1, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b6", 0, "第一章", 0L, 9000L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b6") } returns flowOf(book)
        every { repo.observeChapters("b6") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns chapterText

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b6") } returns flowOf(emptyList())
        coEvery { annotationRepo.toggleBookmark(any(), any(), any(), any(), any()) } returns true

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val viewModel = createViewModel("b6", repo, prefsRepo, annotationRepo)
        viewModel.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 150) }
        )

        assertTrue(viewModel.uiState.value.oversizedLineWarningVisible)
        viewModel.dismissOversizedLineWarning()
        assertFalse(viewModel.uiState.value.oversizedLineWarningVisible)

        val start = chapterText.indexOf("目标短语")
        viewModel.onTextRangeSelected(0, start, start + 4)
        assertNotNull(viewModel.uiState.value.pendingSelection)

        viewModel.expandPendingSelectionToSentence()
        assertEquals("这里是目标短语，点击后应该扩展。", viewModel.uiState.value.pendingSelection?.selectedText)

        viewModel.savePendingSelectionHighlight(0xFFFFE082L, "重点句")
        assertNull(viewModel.uiState.value.pendingSelection)
        coVerify(exactly = 1) {
            annotationRepo.addOrMergeHighlight(
                bookId = "b6",
                chapterIndex = 0,
                startOffset = chapterText.indexOf("这里是目标短语"),
                endOffset = chapterText.indexOf("扩展。") + 3,
                selectedText = "这里是目标短语，点击后应该扩展。",
                colorHex = 0xFFFFE082L,
                noteContent = "重点句",
                coordSpace = TextCoordSpace.SOURCE_TEXT,
                chapterSourceText = chapterText
            )
        }

        viewModel.toggleCurrentChapterBookmark()
        coVerify(exactly = 1) {
            annotationRepo.toggleBookmark("b6", 0, any(), any(), TextCoordSpace.SOURCE_TEXT)
        }
        assertEquals("已添加书签", viewModel.uiState.value.statusMessage)
    }

    @Test
    fun `jump with return anchor restores previous position and updates new reader preferences`() = runTest {
        val book = Book("b7", "跳转测试", "/tmp/b7.txt", 400L, "UTF-8", 3, 0, 0, 0L, 0L)
        val chapters = (0..2).map { idx ->
            Chapter(idx.toLong() + 1L, "b7", idx, "第${idx + 1}章", idx * 100L, (idx + 1) * 100L)
        }

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b7") } returns flowOf(book)
        every { repo.observeChapters("b7") } returns flowOf(chapters)
        coEvery { repo.readChapterRawText(book, any()) } returns "正文内容测试。"

        val prefsFlow = MutableStateFlow(ReaderPreferences())
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b7", repo, prefsRepo)
        viewModel.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 100) }
        )

        viewModel.jumpToChapter(2, targetCharOffset = 0, recordReturnAnchor = true, keepMenuOpen = true)
        assertEquals(2, viewModel.uiState.value.currentChapterIndex)
        assertEquals(0, viewModel.uiState.value.jumpReturnAnchor?.chapterIndex)

        viewModel.returnToPreviousPosition()
        assertEquals(0, viewModel.uiState.value.currentChapterIndex)
        assertNull(viewModel.uiState.value.jumpReturnAnchor)

        viewModel.updateFontFamily(ReaderFontFamily.SERIF)
        coVerify(exactly = 1) { prefsRepo.updateFontFamily(ReaderFontFamily.SERIF) }

        viewModel.updatePageTurnMode(PageTurnMode.COVER)
        coVerify(exactly = 1) { prefsRepo.updatePageTurnMode(PageTurnMode.COVER) }

        viewModel.updateReaderBrightness(0.75f)
        coVerify(exactly = 1) { prefsRepo.updateReaderBrightness(0.75f) }

        viewModel.updateEinkMode(true)
        coVerify(exactly = 1) { prefsRepo.updateEinkMode(true) }

        viewModel.updateUseDynamicColor(true)
        coVerify(exactly = 1) { prefsRepo.updateUseDynamicColor(true) }

        clearMocks(prefsRepo, answers = false, recordedCalls = true, childMocks = false)
        prefsFlow.value = prefsFlow.value.copy(einkMode = true, theme = ReaderTheme.PARCHMENT)
        viewModel.cycleQuickTheme()
        coVerify(exactly = 0) { prefsRepo.updateEinkMode(any()) }
        coVerify(exactly = 0) { prefsRepo.updateTheme(any()) }
        assertEquals(ReaderTheme.E_INK, viewModel.uiState.value.preferences.resolvedReaderTheme)
        assertEquals(ReaderTheme.PARCHMENT, viewModel.uiState.value.preferences.preferredPaperTheme)
        assertNotNull(viewModel.uiState.value.statusMessage)
    }

    @Test
    fun `cycleQuickTheme cycles non-eink paper themes only and never modifies einkMode`() = runTest {
        val ch0 = Chapter(1L, "b-cycle", 0, "第一章", 0L, 100L)
        val book = Book("b-cycle", "换肤测试", "/tmp/b-cycle.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L)
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b-cycle") } returns flowOf(book)
        every { repo.observeChapters("b-cycle") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns "第一章正文。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(theme = ReaderTheme.PAPER_WHITE, einkMode = false))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow
        coEvery { prefsRepo.updateTheme(any()) } coAnswers {
            val next = firstArg<ReaderTheme>()
            if (next != ReaderTheme.E_INK) {
                prefsFlow.value = prefsFlow.value.copy(theme = next)
            }
        }

        val viewModel = createViewModel("b-cycle", repo, prefsRepo)
        val visited = mutableListOf<ReaderTheme>()
        repeat(ReaderTheme.paperThemes.size) {
            viewModel.cycleQuickTheme()
            visited.add(viewModel.uiState.value.preferences.theme)
        }

        assertEquals(
            listOf(
                ReaderTheme.PARCHMENT,
                ReaderTheme.EYE_CARE_GREEN,
                ReaderTheme.DEEP_NIGHT,
                ReaderTheme.OLED_BLACK,
                ReaderTheme.PAPER_WHITE
            ),
            visited
        )
        assertFalse(visited.contains(ReaderTheme.E_INK))
        coVerify(exactly = 0) { prefsRepo.updateEinkMode(any()) }
    }

    @Test
    fun `updateTheme ignores E_INK and does not disable global einkMode`() = runTest {
        val ch0 = Chapter(1L, "b-theme", 0, "第一章", 0L, 100L)
        val book = Book("b-theme", "边界测试", "/tmp/b-theme.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L)
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b-theme") } returns flowOf(book)
        every { repo.observeChapters("b-theme") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns "第一章正文。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(theme = ReaderTheme.DEEP_NIGHT, einkMode = true))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b-theme", repo, prefsRepo)

        viewModel.updateTheme(ReaderTheme.E_INK)
        coVerify(exactly = 0) { prefsRepo.updateTheme(ReaderTheme.E_INK) }

        viewModel.updateTheme(ReaderTheme.EYE_CARE_GREEN)
        coVerify(exactly = 1) { prefsRepo.updateTheme(ReaderTheme.EYE_CARE_GREEN) }
        coVerify(exactly = 0) { prefsRepo.updateEinkMode(any()) }
    }

    @Test
    fun `cancelled cleaner refresh does not prematurely mutate or persist reading anchor`() = runTest {
        val rawBody = buildString {
            append("第一章 序幕\n\n\n")
            append("前置填充段落文字。\n".repeat(4))
            append("目标锚点句子在这里。\n")
            append("后续填充段落文字。".repeat(5))
        }
        val book = Book("b8", "竞态测试", "/tmp/b8.txt", 1000L, "UTF-8", 2, 0, 0, 0L, 0L)
        val ch0 = Chapter(1L, "b8", 0, "第一章", 0L, 500L)
        val ch1 = Chapter(2L, "b8", 1, "第二章", 500L, 1000L)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b8") } returns flowOf(book)
        every { repo.observeChapters("b8") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawBody
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章内容。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(cleanerEnabled = true, normalizeParagraphIndent = false))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val viewModel = createViewModel("b8", repo, prefsRepo)
        var initialCallbackCalls = 0
        val initCallback = MeasureCallback { text, start ->
            initialCallbackCalls++
            minOf(text.length, start + 35)
        }
        viewModel.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), initCallback)

        val anchorPage = viewModel.uiState.value.pages.first { it.slice.text.contains("目标锚点句子") }
        viewModel.onPageSettled(anchorPage)
        val settledOffset = viewModel.uiState.value.currentCharOffset
        coVerify(exactly = 1) { repo.updateReadingProgress("b8", 0, settledOffset) }

        // Mid-pagination callback that cancels the first refresh by rapidly toggling cleaner back ON
        var observedDuringSupersededPagination = false
        val racingCallback = MeasureCallback { text, start ->
            if (!observedDuringSupersededPagination && start == 0) {
                observedDuringSupersededPagination = true
                // Before pagination finishes, anchor must NOT have mutated or persisted yet
                assertEquals(settledOffset, viewModel.uiState.value.currentCharOffset)
                coVerify(exactly = 1) { repo.updateReadingProgress("b8", 0, any()) }
                prefsFlow.value = ReaderPreferences(cleanerEnabled = true, normalizeParagraphIndent = false)
            }
            minOf(text.length, start + 35)
        }
        viewModel.updatePaginationEnv(PaginationSpec(820, 1200, 18f, 1.6f, 20, 10), racingCallback)

        // Toggle cleaner OFF (starts refresh that triggers racingCallback), which toggles back ON mid-flight
        prefsFlow.value = ReaderPreferences(cleanerEnabled = false, normalizeParagraphIndent = true)

        assertTrue(observedDuringSupersededPagination)
        assertEquals(settledOffset, viewModel.uiState.value.currentCharOffset)
        val activeSlice = viewModel.uiState.value.pages[viewModel.uiState.value.targetPagerIndex].slice
        assertTrue(activeSlice.text.contains("目标锚点句子") || activeSlice.text.contains("在这里"))
        // Old superseded cleaner refresh must never have persisted a bogus intermediate offset
        coVerify(exactly = 1) { repo.updateReadingProgress("b8", 0, any()) }
    }

    @Test
    fun `superseded chapter load does not overwrite newer chapter window or anchor`() = runTest {
        val book = Book("b9", "快速切章", "/tmp/b9.txt", 300L, "UTF-8", 3, 0, 0, 0L, 0L)
        val chapters = (0..2).map { idx ->
            Chapter(idx.toLong() + 1L, "b9", idx, "第${idx + 1}章", idx * 100L, (idx + 1) * 100L)
        }

        val ch1Gate = CompletableDeferred<String>()
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b9") } returns flowOf(book)
        every { repo.observeChapters("b9") } returns flowOf(chapters)
        coEvery { repo.readChapterRawText(book, chapters[0]) } returns "第一章正文内容。"
        coEvery { repo.readChapterRawText(book, chapters[1]) } coAnswers { ch1Gate.await() }
        coEvery { repo.readChapterRawText(book, chapters[2]) } returns "第三章最终内容。"

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val viewModel = createViewModel("b9", repo, prefsRepo)
        viewModel.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 100) }
        )

        // Jump to chapter 1 (suspends on ch1Gate), then immediately jump to chapter 2
        viewModel.jumpToChapter(1, targetCharOffset = 0)
        viewModel.jumpToChapter(2, targetCharOffset = 0)

        // Now complete the superseded chapter 1 deferred
        ch1Gate.complete("第一章后续延迟返回的内容。")

        val finalState = viewModel.uiState.value
        assertEquals(2, finalState.currentChapterIndex)
        assertEquals("第三章最终内容。", finalState.pages[finalState.targetPagerIndex].slice.text)
    }

    @Test
    fun `non-identity mapping persists SourceText offset and restores exact page under different cleaner options`() = runTest {
        val rawBody = "\uFEFF  前言第一行   \r\n\r\n\r\n  第二行我用Kotlin写程序   \r\n\r\n\r\n  关键目标句子在此出现。\r\n  尾声段落文字。"
        val ch0 = Chapter(1L, "b10", 0, "第一章", 0L, 500L)
        val initialBook = Book("b10", "坐标持久化", "/tmp/b10.txt", 500L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val persistedAnchor = CompletableDeferred<Pair<Int, TextCoordSpace>>()
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b10") } returns flowOf(initialBook)
        every { repo.observeChapters("b10") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(any(), ch0) } returns rawBody
        coEvery { repo.updateReadingProgress("b10", 0, any(), any()) } answers {
            persistedAnchor.complete(thirdArg<Int>() to arg<TextCoordSpace>(3))
        }

        val prefsRepo1 = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo1.preferences } returns flowOf(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )

        val vm1 = createViewModel("b10", repo, prefsRepo1)
        val callback = MeasureCallback { text, start -> minOf(text.length, start + 24) }
        vm1.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        val targetPage = vm1.uiState.value.pages.first { it.slice.text.contains("关键") }
        vm1.onPageSettled(targetPage)

        val (savedSourceOffset, savedSpace) = persistedAnchor.await()
        assertEquals(TextCoordSpace.SOURCE_TEXT, savedSpace)
        // Persisted offset must be in SourceText (different from DisplayText due to BOM/CRLF/blank-lines/indent)
        assertTrue(savedSourceOffset != targetPage.slice.startCharOffset)
        assertTrue(savedSourceOffset in 0 until rawBody.length)

        // Re-open in a brand-new ViewModel with cleaner DISABLED (identity mapping) using the persisted SourceText anchor
        val restoredBook = initialBook.copy(currentCharOffset = savedSourceOffset, coordSpace = TextCoordSpace.SOURCE_TEXT)
        val repo2 = mockk<BookRepository>(relaxed = true)
        every { repo2.observeBook("b10") } returns flowOf(restoredBook)
        every { repo2.observeChapters("b10") } returns flowOf(listOf(ch0))
        coEvery { repo2.readChapterRawText(any(), ch0) } returns rawBody

        val prefsRepo2 = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo2.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = false))

        val vm2 = createViewModel("b10", repo2, prefsRepo2)
        vm2.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        val restoredSlice = vm2.uiState.value.pages[vm2.uiState.value.targetPagerIndex].slice
        assertTrue(
            "Expected restored page under disabled cleaner to contain savedSourceOffset=$savedSourceOffset, got [${restoredSlice.startCharOffset}, ${restoredSlice.endCharOffset})",
            savedSourceOffset in restoredSlice.startCharOffset until restoredSlice.endCharOffset
        )
    }

    @Test
    fun `anchor settling on synthetic and deleted boundaries maps with START and END bias accurately`() = runTest {
        // raw: "我用Kotlin   \r\n  第二段" -> cleaned (cjkSpacing=true, indent=true): "\u3000\u3000我用 Kotlin\n\u3000\u3000第二段"
        val raw = "我用Kotlin   \r\n  第二段"
        val ch0 = Chapter(1L, "b11", 0, "第一章", 0L, 100L)
        val book = Book("b11", "合成边界", "/tmp/b11.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b11") } returns flowOf(book)
        every { repo.observeChapters("b11") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns raw

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = false,
                fixHardLineBreaks = false,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )

        val vm = createViewModel("b11", repo, prefsRepo)
        // Page 0: "\u3000\u3000我用 " (ends right after synthetic CJK-Latin space at d=5)
        // Page 1: "Kotlin\n\u3000\u3000第二段"
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start ->
                if (start == 0) 5.coerceAtMost(text.length) else text.length
            }
        )

        val page0 = vm.uiState.value.pages[0]
        assertEquals("\u3000\u3000我用 ", page0.slice.text)
        // Page 0 ends after synthetic space: END bias resolves to end of "我用" = raw index 2
        assertEquals(2, vm.uiState.value.currentPageEndOffset)

        val page1 = vm.uiState.value.pages[1]
        vm.onPageSettled(page1)
        // Page 1 starts at 'K' -> raw index 2, ends at raw.length
        assertEquals(2, vm.uiState.value.currentCharOffset)
        assertEquals(raw.length, vm.uiState.value.currentPageEndOffset)
        coVerify(exactly = 1) { repo.updateReadingProgress("b11", 0, 2, TextCoordSpace.SOURCE_TEXT) }
    }

    @Test
    fun `legacy out-of-bounds progress degrades safely without premature SOURCE_TEXT write and upgrades on settle`() = runTest {
        val raw = "第一页内容文本。\r\n\r\n第二页末尾文本。"
        val ch0 = Chapter(1L, "b12", 0, "第一章", 0L, 100L)
        // Legacy book with out-of-bounds offset 99999 and LEGACY_DISPLAY coordSpace
        val legacyBook = Book(
            id = "b12",
            title = "旧书降级",
            filePath = "/tmp/b12.txt",
            fileSizeBytes = 100L,
            charsetName = "UTF-8",
            totalChapters = 1,
            currentChapterIndex = 0,
            currentCharOffset = 99999,
            lastReadAt = 100L,
            createdAt = 50L,
            coordSpace = TextCoordSpace.LEGACY_DISPLAY
        )

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b12") } returns flowOf(legacyBook)
        every { repo.observeChapters("b12") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(legacyBook, ch0) } returns raw

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = true))

        val vm = createViewModel("b12", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 10) }
        )

        // Safely clamped to last page without crashing
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(state.pages.lastIndex, state.targetPagerIndex)
        // Must NOT falsely persist SOURCE_TEXT before a reliable user settle
        vm.persistProgressImmediate()
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }

        // User turns back to page 0 -> now reliably upgrades coordSpace to SOURCE_TEXT
        vm.onPageSettled(state.pages.first())
        coVerify(exactly = 1) { repo.updateReadingProgress("b12", 0, 0, TextCoordSpace.SOURCE_TEXT) }
    }

    @Test
    fun `anti-spoiler boundary and jumpReturnAnchor operate consistently in SourceText across cleaner toggles`() = runTest {
        val rawCh0 = "\uFEFF  第一段   \r\n\r\n\r\n  第二段目标锚点。\r\n\r\n\r\n  第三段剧透内容。"
        val ch0 = Chapter(1L, "b13", 0, "第一章", 0L, 200L)
        val ch1 = Chapter(2L, "b13", 1, "第二章", 200L, 400L)
        val book = Book("b13", "防剧透与返回", "/tmp/b13.txt", 400L, "UTF-8", 2, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val beforeSpoilerStart = rawCh0.indexOf("第一段")
        val beforeSpoilerEnd = beforeSpoilerStart + 3
        val futureSpoilerStart = rawCh0.indexOf("第三段剧透内容")
        val futureSpoilerEnd = futureSpoilerStart + 7

        val annotations = listOf(
            HighlightRange(1L, "b13", 0, beforeSpoilerStart, beforeSpoilerEnd, "第一段", null, 0xFFFFE082L, coordSpace = TextCoordSpace.SOURCE_TEXT),
            HighlightRange(2L, "b13", 0, futureSpoilerStart, futureSpoilerEnd, "第三段剧透内容", "剧透", 0xFFFFE082L, coordSpace = TextCoordSpace.SOURCE_TEXT)
        )
        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b13") } returns flowOf(annotations)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b13") } returns flowOf(book)
        every { repo.observeChapters("b13") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章内容。"

        val prefsFlow = MutableStateFlow(ReaderPreferences(cleanerEnabled = true, spoilerFreeMode = true))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val vm = createViewModel("b13", repo, prefsRepo, annotationRepo)
        val callback = MeasureCallback { text, start -> minOf(text.length, start + 10) }
        vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        // At page 0 ("第一段..."), SourceText spoiler boundary hides future same-chapter annotation
        assertEquals(listOf(1L), vm.uiState.value.visibleAnnotations.map { it.id })

        // Settle on page containing "第二段目标锚点", jump to ch1 with return anchor, toggle cleaner OFF, then return
        val midPage = vm.uiState.value.pages.first { it.chapterIndex == 0 && it.slice.text.contains("目标锚点") }
        vm.onPageSettled(midPage)
        val midSourceAnchor = vm.uiState.value.currentCharOffset

        vm.jumpToChapter(1, targetCharOffset = 0, recordReturnAnchor = true)
        assertEquals(midSourceAnchor, vm.uiState.value.jumpReturnAnchor?.charOffset)

        prefsFlow.value = ReaderPreferences(cleanerEnabled = false, spoilerFreeMode = true)
        vm.returnToPreviousPosition()

        val returned = vm.uiState.value
        assertEquals(0, returned.currentChapterIndex)
        assertEquals(midSourceAnchor, returned.currentCharOffset)
        val returnedSlice = returned.pages[returned.targetPagerIndex].slice
        assertTrue(
            "Expected returned slice to contain target anchor after cleaner toggle, got: ${returnedSlice.text}",
            returnedSlice.text.contains("目标锚点") || returnedSlice.text.contains("第二段")
        )
    }

    @Test
    fun `creating bookmark persists SourceText offset and SOURCE_TEXT bookmark jumps accurately across cleaner changes`() = runTest {
        val rawCh0 = "\uFEFF  前言填充段落文字。   \r\n\r\n\r\n  我用Kotlin编写书签目标句。\r\n\r\n\r\n  末尾收尾文字。"
        val ch0 = Chapter(1L, "b14", 0, "第一章", 0L, 200L)
        val ch1 = Chapter(2L, "b14", 1, "第二章", 200L, 400L)
        val book = Book("b14", "书签测试", "/tmp/b14.txt", 400L, "UTF-8", 2, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val savedBookmarks = mutableListOf<Triple<Int, String, TextCoordSpace>>()
        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b14") } returns flowOf(emptyList())
        coEvery { annotationRepo.toggleBookmark("b14", any(), any(), any(), any()) } answers {
            savedBookmarks += Triple(thirdArg<Int>(), arg<String>(3), arg<TextCoordSpace>(4))
            true
        }

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b14") } returns flowOf(book)
        every { repo.observeChapters("b14") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章内容。"

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val vm = createViewModel("b14", repo, prefsRepo, annotationRepo)
        val callback = MeasureCallback { text, start -> minOf(text.length, start + 18) }
        vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        val targetPage = vm.uiState.value.pages.first { it.chapterIndex == 0 && it.slice.text.contains("书签目标") }
        vm.onPageSettled(targetPage)
        vm.toggleCurrentChapterBookmark()

        assertEquals(1, savedBookmarks.size)
        val (bookmarkOffset, _, bookmarkSpace) = savedBookmarks.single()
        assertEquals(TextCoordSpace.SOURCE_TEXT, bookmarkSpace)
        assertTrue(bookmarkOffset != targetPage.slice.startCharOffset)
        assertTrue(bookmarkOffset in 0 until rawCh0.length)

        // Jump away to ch1, disable cleaner, then jump back via SOURCE_TEXT bookmark with unrelated previewText
        vm.jumpToChapter(1, targetCharOffset = 0)
        prefsFlow.value = ReaderPreferences(cleanerEnabled = false)

        val sourceBookmark = HighlightRange(
            id = 101L,
            bookId = "b14",
            chapterIndex = 0,
            startOffset = bookmarkOffset,
            endOffset = bookmarkOffset,
            selectedText = "完全无关的旧预览文本",
            noteContent = null,
            colorHex = 0xFF3E6899L,
            isBookmark = true,
            createdAt = 1000L,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )
        vm.jumpToAnnotation(sourceBookmark)

        val jumpedState = vm.uiState.value
        assertEquals(0, jumpedState.currentChapterIndex)
        assertEquals(bookmarkOffset, jumpedState.currentCharOffset)
        val landedSlice = jumpedState.pages[jumpedState.targetPagerIndex].slice
        assertTrue(
            "Expected SOURCE_TEXT bookmark jump to land on bookmarkOffset=$bookmarkOffset regardless of previewText, got [${landedSlice.startCharOffset}, ${landedSlice.endCharOffset})",
            bookmarkOffset in landedSlice.startCharOffset until landedSlice.endCharOffset
        )
    }

    @Test
    fun `legacy bookmark jump degrades safely without pretending SourceText and deletion works as before`() = runTest {
        val rawCh0 = "\uFEFF  第一页正文。\r\n\r\n  第二页正文。\r\n\r\n  第三页末尾正文。"
        val ch0 = Chapter(1L, "b15", 0, "第一章", 0L, 200L)
        val book = Book("b15", "旧书签兼容", "/tmp/b15.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val legacyBookmark = HighlightRange(
            id = 202L,
            bookId = "b15",
            chapterIndex = 0,
            startOffset = 9999,
            endOffset = 9999,
            selectedText = "旧书签预览",
            noteContent = null,
            colorHex = 0xFF3E6899L,
            isBookmark = true,
            createdAt = 500L,
            coordSpace = TextCoordSpace.LEGACY_DISPLAY
        )

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b15") } returns flowOf(listOf(legacyBookmark))
        coEvery { annotationRepo.toggleBookmark("b15", 0, any(), any(), TextCoordSpace.SOURCE_TEXT) } returns false

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b15") } returns flowOf(book)
        every { repo.observeChapters("b15") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = true))

        val vm = createViewModel("b15", repo, prefsRepo, annotationRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 10) }
        )

        // Legacy bookmark recognized as chapter bookmark
        assertTrue(vm.uiState.value.isCurrentChapterBookmarked)

        // Jumping to out-of-bounds LEGACY_DISPLAY bookmark clamps safely to last page and does NOT persist SOURCE_TEXT
        vm.jumpToAnnotation(legacyBookmark)
        val state = vm.uiState.value
        assertEquals(state.pages.lastIndex, state.targetPagerIndex)
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }

        // Toggling bookmark removes existing legacy bookmark as before
        vm.toggleCurrentChapterBookmark()
        assertEquals("已取消书签", vm.uiState.value.statusMessage)
        coVerify(exactly = 1) { annotationRepo.toggleBookmark("b15", 0, any(), any(), TextCoordSpace.SOURCE_TEXT) }

        // Direct deleteAnnotation still deletes by id
        vm.deleteAnnotation(legacyBookmark.id)
        coVerify(exactly = 1) { annotationRepo.deleteAnnotation(202L) }
    }

    @Test
    fun `expanding a sentence beyond the page cannot send unread text for AI explanation`() = runTest {
        val book = Book("ai", "AI", "unused", 100, "UTF-8", 1, 0, 0, 0, 0)
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("ai") } returns flowOf(book)
        every { repo.observeChapters("ai") } returns flowOf(listOf(Chapter(1, "ai", 0, "第一章", 0, 100)))
        coEvery { repo.readChapterRawText(book, any()) } returns "已读部分未读秘密。"
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = false))
        val assistant = mockk<AiAssistantUseCase>(relaxed = true)
        val vm = createViewModel("ai", repo, prefsRepo, assistant = assistant)
        vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 4) })
        assertEquals(4, vm.uiState.value.currentPageEndOffset)
        vm.onTextRangeSelected(0, 0, 2)
        vm.expandPendingSelectionToSentence()
        assertTrue(vm.uiState.value.pendingSelection!!.selectedText.contains("未读"))
        vm.explainSelectedTerm()
        coVerify(exactly = 0) { assistant.explainTerm(any(), any(), any(), any(), any(), any(), any(), any()) }
        assertTrue(vm.uiState.value.statusMessage!!.contains("超出"))
    }

    @Test
    fun `term explanation sends and saves source selection even after reflow`() = runTest {
        val raw = "\uFEFF\r\n\r\n我用Kotlin写程序。"
        val book = Book("ai", "AI", "unused", 100, "UTF-8", 1, 0, 0, 0, 0)
        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("ai") } returns flowOf(book)
        every { repo.observeChapters("ai") } returns flowOf(listOf(Chapter(1, "ai", 0, "第一章", 0, 100)))
        coEvery { repo.readChapterRawText(book, any()) } returns raw
        val prefs = MutableStateFlow(ReaderPreferences(cleanerEnabled = true, addCjkSpacing = true))
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefs
        val annotations = defaultAnnotationRepo()
        val assistant = mockk<AiAssistantUseCase>()
        val start = raw.indexOf("我用")
        val end = raw.indexOf('写')
        coEvery { assistant.explainTerm(any(), book, "我用 Kotlin", 0, start, end, any(), any()) } returns
            TermExplanationResult("我用 Kotlin", "前文", "释义", emptyList())
        val vm = createViewModel("ai", repo, prefsRepo, annotations, assistant = assistant)
        vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), MeasureCallback { text, _ -> text.length })
        val display = vm.uiState.value.pages.single().slice.text
        val offset = display.indexOf("我用 Kotlin")
        vm.onTextRangeSelected(0, offset, offset + "我用 Kotlin".length)
        vm.explainSelectedTerm()
        prefs.value = prefs.value.copy(cleanerEnabled = false)
        vm.saveTermExplanationToNotes()
        coVerify(exactly = 1) {
            annotations.addOrMergeHighlight("ai", 0, start, end, "我用Kotlin", any(), any(), TextCoordSpace.SOURCE_TEXT, raw)
        }
    }

    @Test
    fun `saving and erasing selection maps DisplayText to SourceText and extracts excerpt from rawText`() = runTest {
        val raw = "\uFEFF  只见\r\n远处我用Kotlin写程序。"
        val ch0 = Chapter(1L, "b16", 0, "第一章", 0L, 100L)
        val book = Book("b16", "高亮坐标映射", "/tmp/b16.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b16") } returns flowOf(emptyList())

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b16") } returns flowOf(book)
        every { repo.observeChapters("b16") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns raw

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )

        val vm = createViewModel("b16", repo, prefsRepo, annotationRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> text.length }
        )

        val displayText = vm.uiState.value.pages.single().slice.text
        // Cleaned DisplayText: "\u3000\u3000只见远处我用 Kotlin 写程序。"
        val selDispStart = displayText.indexOf("远处我用 Kotlin")
        val selDispEnd = selDispStart + "远处我用 Kotlin".length
        vm.onTextRangeSelected(0, selDispStart, selDispEnd)
        vm.savePendingSelectionHighlight(0xFFFFE082L, "原文摘录验证")

        val expectedSrcStart = raw.indexOf("远处我用Kotlin")
        val expectedSrcEnd = expectedSrcStart + "远处我用Kotlin".length
        coVerify(exactly = 1) {
            annotationRepo.addOrMergeHighlight(
                bookId = "b16",
                chapterIndex = 0,
                startOffset = expectedSrcStart,
                endOffset = expectedSrcEnd,
                selectedText = "远处我用Kotlin",
                colorHex = 0xFFFFE082L,
                noteContent = "原文摘录验证",
                coordSpace = TextCoordSpace.SOURCE_TEXT,
                chapterSourceText = raw
            )
        }

        // Erasing the same display selection maps to the exact same SourceText range
        vm.onTextRangeSelected(0, selDispStart, selDispEnd)
        vm.erasePendingSelectionHighlight()
        coVerify(exactly = 1) {
            annotationRepo.eraseHighlightRange(
                bookId = "b16",
                chapterIndex = 0,
                eraseStart = expectedSrcStart,
                eraseEnd = expectedSrcEnd,
                coordSpace = TextCoordSpace.SOURCE_TEXT,
                chapterSourceText = raw
            )
        }

        // Selecting ONLY synthetic indent [0, 2) must NOT persist any highlight
        vm.onTextRangeSelected(0, 0, 2)
        vm.savePendingSelectionHighlight(0xFFFFE082L, null)
        coVerify(exactly = 1) {
            annotationRepo.addOrMergeHighlight(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `highlight projection maps SOURCE_TEXT across cleaner toggles and keeps LEGACY_DISPLAY compatible without silent clamping`() = runTest {
        val raw = "\uFEFF  只见\r\n远处我用Kotlin写程序。"
        val ch0 = Chapter(1L, "b17", 0, "第一章", 0L, 100L)
        val book = Book("b17", "高亮投影测试", "/tmp/b17.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val srcStart = raw.indexOf("远处我用Kotlin")
        val srcEnd = srcStart + "远处我用Kotlin".length
        val deletedCrLfStart = raw.indexOf("\r\n")
        val deletedCrLfEnd = deletedCrLfStart + 2

        val allHighlights = listOf(
            // 1. Valid SOURCE_TEXT highlight
            HighlightRange(1L, "b17", 0, srcStart, srcEnd, "远处我用Kotlin", "笔记", 0xFFFFE082L, coordSpace = TextCoordSpace.SOURCE_TEXT),
            // 2. SOURCE_TEXT highlight on deleted CRLF (empty when cleaner ON, visible when cleaner OFF)
            HighlightRange(2L, "b17", 0, deletedCrLfStart, deletedCrLfEnd, "\r\n", null, 0xFFA5D6A7L, coordSpace = TextCoordSpace.SOURCE_TEXT),
            // 3. Out-of-bounds SOURCE_TEXT highlight (must be skipped, never silently clamped)
            HighlightRange(3L, "b17", 0, 0, 9999, "越界原文", null, 0xFF90CAF9L, coordSpace = TextCoordSpace.SOURCE_TEXT),
            // 4. Valid-bounds LEGACY_DISPLAY highlight (rendered directly in DisplayText, never treated as SourceText)
            HighlightRange(4L, "b17", 0, 2, 4, "只见", null, 0xFFCE93D8L, coordSpace = TextCoordSpace.LEGACY_DISPLAY),
            // 5. Out-of-bounds LEGACY_DISPLAY highlight (skipped on canvas without silent clamp, kept in list)
            HighlightRange(5L, "b17", 0, 0, 9999, "越界旧批注", null, 0xFFFFAB91L, coordSpace = TextCoordSpace.LEGACY_DISPLAY)
        )

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b17") } returns flowOf(allHighlights)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b17") } returns flowOf(book)
        every { repo.observeChapters("b17") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns raw

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true,
                spoilerFreeMode = false
            )
        )
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val vm = createViewModel("b17", repo, prefsRepo, annotationRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> text.length }
        )

        // With cleaner ON: #1 projected to "远处我用 Kotlin", #4 kept as legacy [2, 4), #2/#3/#5 skipped on canvas
        val displayOn = vm.uiState.value.pages.single().slice.text
        val projectedOn = vm.uiState.value.highlightsByChapter[0].orEmpty()
        assertEquals(listOf(1L, 4L), projectedOn.map { it.annotation.id })
        val p1On = projectedOn.first { it.annotation.id == 1L }
        assertEquals("远处我用 Kotlin", displayOn.substring(p1On.displayStartOffset, p1On.displayEndOffset))
        val p4On = projectedOn.first { it.annotation.id == 4L }
        assertEquals(2 to 4, p4On.displayStartOffset to p4On.displayEndOffset)
        // All 5 annotations remain visible in list (none deleted or hidden)
        assertEquals(5, vm.uiState.value.visibleAnnotations.size)

        // Toggle cleaner OFF: #1 maps directly to raw [srcStart, srcEnd), #2 becomes visible on "\r\n", #3/#5 still skipped
        prefsFlow.value = prefsFlow.value.copy(cleanerEnabled = false)
        val displayOff = vm.uiState.value.pages.single().slice.text
        assertEquals(raw, displayOff)
        val projectedOff = vm.uiState.value.highlightsByChapter[0].orEmpty()
        assertEquals(listOf(1L, 2L, 4L), projectedOff.map { it.annotation.id })
        val p1Off = projectedOff.first { it.annotation.id == 1L }
        assertEquals("远处我用Kotlin", displayOff.substring(p1Off.displayStartOffset, p1Off.displayEndOffset))
        assertEquals(srcStart to srcEnd, p1Off.displayStartOffset to p1Off.displayEndOffset)
    }

    @Test
    fun `search hit with SOURCE_TEXT coordSpace jumps accurately after cleaner change and ignores snippet`() = runTest {
        val rawCh0 = "\uFEFF  前置段落填充。   \r\n\r\n\r\n  第二段我用Kotlin找到目标线索。\r\n\r\n\r\n  尾声段落。"
        val ch0 = Chapter(1L, "b18", 0, "第一章", 0L, 200L)
        val ch1 = Chapter(2L, "b18", 1, "第二章", 200L, 400L)
        val book = Book("b18", "搜索跳转测试", "/tmp/b18.txt", 400L, "UTF-8", 2, 1, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b18") } returns flowOf(book)
        every { repo.observeChapters("b18") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.getChapters("b18") } returns listOf(ch0, ch1)
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章当前阅读位置。"

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true,
                spoilerFreeMode = false
            )
        )
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val vm = createViewModel("b18", repo, prefsRepo)
        val callback = MeasureCallback { text, start -> minOf(text.length, start + 18) }
        vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

        vm.updateSearchQuery("目标线索")
        vm.executeSearch()

        val hit = vm.uiState.value.searchResults.single()
        assertEquals(SearchHitCoordSpace.SOURCE_TEXT, hit.coordSpace)
        assertEquals(rawCh0.indexOf("目标线索"), hit.matchStartOffset)

        // Change cleaner options AFTER search and replace snippet with completely unrelated text
        prefsFlow.value = prefsFlow.value.copy(cleanerEnabled = false)
        val decoupledHit = hit.copy(snippet = "完全无关的预览摘要")
        vm.jumpToSearchResult(decoupledHit)

        val state = vm.uiState.value
        assertEquals(0, state.currentChapterIndex)
        assertEquals(hit.matchStartOffset, state.currentCharOffset)
        val landed = state.pages[state.targetPagerIndex].slice
        assertTrue(
            "Expected search jump to land on SourceText offset=${hit.matchStartOffset}, got [${landed.startCharOffset}, ${landed.endCharOffset})",
            hit.matchStartOffset in landed.startCharOffset until landed.endCharOffset
        )
    }

    @Test
    fun `legacy search hit degrades safely without treating offset as SourceText`() = runTest {
        val rawCh0 = "第一页正文。\r\n\r\n第二页正文。\r\n\r\n第三页末尾。"
        val ch0 = Chapter(1L, "b19", 0, "第一章", 0L, 100L)
        val book = Book("b19", "旧搜索结果兼容", "/tmp/b19.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b19") } returns flowOf(book)
        every { repo.observeChapters("b19") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = true))

        val vm = createViewModel("b19", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 10) }
        )

        val legacyHit = SearchHit(
            chapterIndex = 0,
            chapterTitle = "第一章",
            matchStartOffset = 9999,
            matchEndOffset = 10005,
            snippet = "旧摘要",
            highlightStartInSnippet = 0,
            highlightEndInSnippet = 3,
            coordSpace = SearchHitCoordSpace.LEGACY_DISPLAY
        )
        vm.jumpToSearchResult(legacyHit)

        val state = vm.uiState.value
        assertEquals(state.pages.lastIndex, state.targetPagerIndex)
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }
    }

    @Test
    fun `stale page settle and pending selection after cleaner toggle are ignored without corrupting SourceText`() = runTest {
        val raw = "\uFEFF  第一段正文   \r\n\r\n\r\n  第二段我用Kotlin测试。\r\n\r\n\r\n  第三段收尾。"
        val ch0 = Chapter(1L, "b20", 0, "第一章", 0L, 200L)
        val book = Book("b20", "过期回调防护", "/tmp/b20.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b20") } returns flowOf(emptyList())

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b20") } returns flowOf(book)
        every { repo.observeChapters("b20") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns raw

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                cleanerEnabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val vm = createViewModel("b20", repo, prefsRepo, annotationRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 14) }
        )

        // Capture a page item and open a pendingSelection under cleanerEnabled = true
        val stalePage = vm.uiState.value.pages.last()
        val firstSlice = vm.uiState.value.pages.first().slice
        vm.onTextRangeSelected(0, 2, minOf(6, firstSlice.endCharOffset))
        assertNotNull(vm.uiState.value.pendingSelection)

        // Toggle cleaner OFF -> cache and mapping rebuild, pendingSelection must be cleared
        prefsFlow.value = prefsFlow.value.copy(cleanerEnabled = false)
        assertNull(vm.uiState.value.pendingSelection)

        // Attempting to save after cleaner toggle must NOT persist anything
        vm.savePendingSelectionHighlight(0xFFFFE082L, null)
        coVerify(exactly = 0) {
            annotationRepo.addOrMergeHighlight(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        // Delivering the stale page item from the old cleaner generation must be ignored
        val anchorBeforeStaleSettle = vm.uiState.value.currentCharOffset
        vm.onPageSettled(stalePage)
        assertEquals(anchorBeforeStaleSettle, vm.uiState.value.currentCharOffset)
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }
    }

    @Test
    fun `legacy book bookmark creation before pages load does not fabricate offset 0 SOURCE_TEXT bookmark`() = runTest {
        val ch0 = Chapter(1L, "b21", 0, "第一章", 0L, 100L)
        val legacyBook = Book(
            id = "b21",
            title = "未加载旧书",
            filePath = "/tmp/b21.txt",
            fileSizeBytes = 100L,
            charsetName = "UTF-8",
            totalChapters = 1,
            currentChapterIndex = 0,
            currentCharOffset = 50,
            lastReadAt = 100L,
            createdAt = 50L,
            coordSpace = TextCoordSpace.LEGACY_DISPLAY
        )

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b21") } returns flowOf(emptyList())

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b21") } returns flowOf(legacyBook)
        every { repo.observeChapters("b21") } returns flowOf(listOf(ch0))

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        // Notice: updatePaginationEnv NOT called yet -> pages are empty, no verified offsetMapping in cache
        val vm = createViewModel("b21", repo, prefsRepo, annotationRepo)
        vm.toggleCurrentChapterBookmark()

        coVerify(exactly = 0) { annotationRepo.toggleBookmark(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `legacy annotations in current chapter are conservatively hidden under spoilerFreeMode until chapter ends`() = runTest {
        // Heavy leading CRLF/spaces make SourceText offset much larger than historical DisplayText offset
        val rawCh0 = "\uFEFF" + "   \r\n".repeat(10) + "第一页内容。" + "   \r\n".repeat(5) + "后续剧透段落。"
        val ch0 = Chapter(1L, "b22", 0, "第一章", 0L, 200L)
        val ch1 = Chapter(2L, "b22", 1, "第二章", 200L, 400L)
        val book = Book("b22", "旧批注防剧透", "/tmp/b22.txt", 400L, "UTF-8", 2, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        // Legacy annotation has small historical DisplayText endOffset = 10, smaller than page 0's SourceText endOffset!
        // If naively compared against SourceText anchor, it would falsely leak a same-chapter spoiler.
        val legacySameChapter = HighlightRange(
            id = 1L,
            bookId = "b22",
            chapterIndex = 0,
            startOffset = 5,
            endOffset = 10,
            selectedText = "后续剧透",
            noteContent = "剧透笔记",
            colorHex = 0xFFFFE082L,
            coordSpace = TextCoordSpace.LEGACY_DISPLAY
        )
        val sourceSameChapterRead = HighlightRange(
            id = 2L,
            bookId = "b22",
            chapterIndex = 0,
            startOffset = rawCh0.indexOf("第一页"),
            endOffset = rawCh0.indexOf("第一页") + 3,
            selectedText = "第一页",
            noteContent = null,
            colorHex = 0xFFA5D6A7L,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )

        val annotationRepo = mockk<AnnotationRepository>(relaxed = true)
        every { annotationRepo.observeAllAnnotations("b22") } returns flowOf(listOf(legacySameChapter, sourceSameChapterRead))

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b22") } returns flowOf(book)
        every { repo.observeChapters("b22") } returns flowOf(listOf(ch0, ch1))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章正文。"

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences(cleanerEnabled = true, spoilerFreeMode = true))

        val vm = createViewModel("b22", repo, prefsRepo, annotationRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 6) }
        )

        // Mid-chapter (page 0): SourceText boundary > 10, yet LEGACY_DISPLAY #1 MUST be conservatively hidden!
        assertTrue(vm.uiState.value.currentPageEndOffset > legacySameChapter.endOffset)
        assertEquals(listOf(2L), vm.uiState.value.visibleAnnotations.map { it.id })

        // Once user reaches the last page of chapter 0 (chapter fully read), legacy #1 becomes visible
        val lastPageCh0 = vm.uiState.value.pages.last { it.chapterIndex == 0 }
        vm.onPageSettled(lastPageCh0)
        assertEquals(listOf(1L, 2L), vm.uiState.value.visibleAnnotations.map { it.id })

        // Advancing to chapter 1 also keeps prior chapter 0 legacy #1 visible
        vm.jumpToChapter(1, targetCharOffset = 0)
        assertEquals(listOf(1L, 2L), vm.uiState.value.visibleAnnotations.map { it.id })
    }

    @Test
    fun `unchanged brightness and typography updates skip redundant DataStore writes`() = runTest {
        val ch0 = Chapter(1L, "b23", 0, "第一章", 0L, 100L)
        val book = Book("b23", "设置去重", "/tmp/b23.txt", 100L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                fontSizeSp = 18f,
                lineHeightMultiplier = 1.6f,
                horizontalMarginDp = 20,
                paragraphSpacingDp = 10,
                readerBrightness = 0.5f
            )
        )
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b23") } returns flowOf(book)
        every { repo.observeChapters("b23") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns "第一章内容测试。"

        val vm = createViewModel("b23", repo, prefsRepo)

        // Submitting identical values (including out-of-range values that clamp to current value) must not write
        vm.updateFontSize(18f)
        vm.updateLineHeight(1.6f)
        vm.updateHorizontalMargin(20)
        vm.updateParagraphSpacing(10)
        vm.updateReaderBrightness(0.5f)

        coVerify(exactly = 0) { prefsRepo.updateFontSize(any()) }
        coVerify(exactly = 0) { prefsRepo.updateLineHeight(any()) }
        coVerify(exactly = 0) { prefsRepo.updateHorizontalMargin(any()) }
        coVerify(exactly = 0) { prefsRepo.updateParagraphSpacing(any()) }
        coVerify(exactly = 0) { prefsRepo.updateReaderBrightness(any()) }

        // Submitting changed values writes once
        vm.updateFontSize(22f)
        vm.updateReaderBrightness(0.8f)

        coVerify(exactly = 1) { prefsRepo.updateFontSize(22f) }
        coVerify(exactly = 1) { prefsRepo.updateReaderBrightness(0.8f) }
    }

    @Test
    fun `typography slider preview avoids intermediate DataStore writes and repagination until drag ends, then restores on re-entry`() = runTest {
        val rawCh0 = "第一段测试文字，用来验证排版滑块拖动预览期间不会反复触发分页，松手后才统一重排并持久化。"
        val ch0 = Chapter(1L, "b24", 0, "第一章", 0L, 200L)
        val book = Book("b24", "排版节流", "/tmp/b24.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val prefsFlow = MutableStateFlow(
            ReaderPreferences(
                fontSizeSp = 18f,
                readerBrightness = -1f
            )
        )
        var fontSizeWriteCount = 0
        var brightnessWriteCount = 0
        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns prefsFlow
        coEvery { prefsRepo.updateFontSize(any()) } answers {
            fontSizeWriteCount++
            prefsFlow.value = prefsFlow.value.copy(fontSizeSp = firstArg())
        }
        coEvery { prefsRepo.updateReaderBrightness(any()) } answers {
            brightnessWriteCount++
            prefsFlow.value = prefsFlow.value.copy(readerBrightness = firstArg())
        }

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b24") } returns flowOf(book)
        every { repo.observeChapters("b24") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0

        val vm = createViewModel("b24", repo, prefsRepo)

        // Track pagination calls via MeasureCallback invocations; larger fontSizeSp fits fewer chars per page
        var measureInvocations = 0
        fun makeMeasure(fontSizeSp: Float) = MeasureCallback { text, start ->
            measureInvocations++
            val charsPerPage = if (fontSizeSp >= 24f) 10 else 25
            minOf(text.length, start + charsPerPage)
        }

        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            makeMeasure(18f)
        )
        val initialPagesCount = vm.uiState.value.pages.size
        val initialMeasureCount = measureInvocations
        assertTrue(initialPagesCount > 0)

        // Simulate continuous slider drag on fontSizeSp and brightness via SliderDraftCommitter
        val fontCommitter = SliderDraftCommitter(prefsFlow.value.fontSizeSp)
        val brightnessCommitter = SliderDraftCommitter(prefsFlow.value.readerBrightness)

        listOf(19f, 20f, 21f, 22f, 23f, 26f).forEach { fontCommitter.onDragChange(it) }
        listOf(0.2f, 0.35f, 0.5f, 0.72f).forEach { brightnessCommitter.onDragChange(it) }

        // During drag: 0 DataStore writes and 0 repagination
        assertEquals(26f, fontCommitter.displayValue)
        assertEquals(0.72f, brightnessCommitter.displayValue)
        assertEquals(0, fontSizeWriteCount)
        assertEquals(0, brightnessWriteCount)
        assertEquals(initialMeasureCount, measureInvocations)

        // On drag end: commit final values once
        fontCommitter.onDragEnd { vm.updateFontSize(it) }
        brightnessCommitter.onDragEnd { vm.updateReaderBrightness(it) }

        assertEquals(1, fontSizeWriteCount)
        assertEquals(1, brightnessWriteCount)
        assertEquals(26f, prefsFlow.value.fontSizeSp)
        assertEquals(0.72f, prefsFlow.value.readerBrightness)

        // Simulate ReaderScreen LaunchedEffect updating PaginationSpec for the new persisted fontSizeSp
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, prefsFlow.value.fontSizeSp, 1.6f, 20, 10),
            makeMeasure(prefsFlow.value.fontSizeSp)
        )
        assertTrue(measureInvocations > initialMeasureCount)
        assertTrue(
            "Larger font size should produce more pages after final commit",
            vm.uiState.value.pages.size > initialPagesCount
        )

        // Re-entering reader page (new ViewModel instance observing persisted prefsFlow) restores config & pagination
        val reenteredVm = createViewModel("b24", repo, prefsRepo)
        assertEquals(26f, reenteredVm.uiState.value.preferences.fontSizeSp)
        assertEquals(0.72f, reenteredVm.uiState.value.preferences.readerBrightness)
        reenteredVm.updatePaginationEnv(
            PaginationSpec(800, 1200, reenteredVm.uiState.value.preferences.fontSizeSp, 1.6f, 20, 10),
            makeMeasure(reenteredVm.uiState.value.preferences.fontSizeSp)
        )
        assertEquals(vm.uiState.value.pages.size, reenteredVm.uiState.value.pages.size)
    }

    @Test
    fun `multiple exit persistProgressImmediate calls after page settle do not duplicate repository writes`() = runTest {
        val rawCh0 = "第一页测试文本内容，足够分页成两页以验证阅读进度去重与退出保存合并逻辑。"
        val ch0 = Chapter(1L, "b25", 0, "第一章", 0L, 200L)
        val book = Book("b25", "退出保存去重", "/tmp/b25.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b25") } returns flowOf(book)
        every { repo.observeChapters("b25") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b25", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 12) }
        )

        // Exiting immediately without moving from initial persisted (0, 0, SOURCE_TEXT) writes 0 times
        vm.persistProgressImmediate()
        vm.persistProgressImmediate()
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }

        // Turn to page 1 and settle -> writes once
        val secondPage = vm.uiState.value.pages[1]
        vm.onPageSettled(secondPage)
        coVerify(timeout = 2000L, exactly = 1) {
            repo.updateReadingProgress("b25", 0, secondPage.slice.startCharOffset, TextCoordSpace.SOURCE_TEXT)
        }

        // Simulating onBack + ON_PAUSE + ON_STOP + onDispose + onCleared firing back-to-back -> 0 extra writes
        repeat(5) {
            vm.persistProgressImmediate()
        }
        coVerify(exactly = 1) {
            repo.updateReadingProgress("b25", 0, secondPage.slice.startCharOffset, TextCoordSpace.SOURCE_TEXT)
        }
    }

    @Test
    fun `opening book updates lastReadAt once without redundant progress writes even when exiting untouched`() = runTest {
        val rawCh0 = "打开书籍但不翻页，验证最近阅读时间更新且进度坐标不冗余写入。"
        val ch0 = Chapter(1L, "b26", 0, "第一章", 0L, 120L)
        val bookFlow = MutableStateFlow<Book?>(
            Book("b26", "最近阅读测试", "/tmp/b26.txt", 120L, "UTF-8", 1, 0, 10, 100L, 50L, coordSpace = TextCoordSpace.SOURCE_TEXT)
        )

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b26") } returns bookFlow
        every { repo.observeChapters("b26") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(any(), ch0) } returns rawCh0

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b26", repo, prefsRepo)

        // Opening the book triggers touchLastReadAt exactly once
        coVerify(timeout = 2000L, exactly = 1) { repo.touchLastReadAt("b26", any()) }

        // Subsequent book re-emissions (e.g. from Room after lastReadAt updated) and exit flushes must NOT re-trigger
        bookFlow.value = bookFlow.value?.copy(lastReadAt = 200L)
        vm.persistProgressImmediate()
        vm.persistProgressImmediate()

        // Invoke onCleared via reflection to simulate ViewModel teardown
        val onClearedMethod = vm.javaClass.getDeclaredMethod("onCleared")
        onClearedMethod.isAccessible = true
        onClearedMethod.invoke(vm)

        coVerify(exactly = 1) { repo.touchLastReadAt("b26", any()) }
        coVerify(exactly = 0) { repo.updateReadingProgress(any(), any(), any(), any()) }
    }

    @Test
    fun `onCleared flushes pending progress before cancelling persistScope`() = runTest {
        val rawCh0 = "第一页内容足够长以便分页验证退出清理时待写入进度不丢失。"
        val ch0 = Chapter(1L, "b27", 0, "第一章", 0L, 200L)
        val book = Book("b27", "退出落盘测试", "/tmp/b27.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val write1Started = CompletableDeferred<Unit>()
        val releaseWrite1 = CompletableDeferred<Unit>()
        val savedOffsets = java.util.Collections.synchronizedList(mutableListOf<Int>())

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b27") } returns flowOf(book)
        every { repo.observeChapters("b27") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns rawCh0
        coEvery { repo.updateReadingProgress("b27", 0, any(), TextCoordSpace.SOURCE_TEXT) } coAnswers {
            val offset = arg<Int>(2)
            if (savedOffsets.isEmpty()) {
                write1Started.complete(Unit)
                releaseWrite1.await()
            }
            savedOffsets.add(offset)
        }

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b27", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 6) }
        )

        val page1 = vm.uiState.value.pages[1]
        val page2 = vm.uiState.value.pages[2]

        // Page 1 starts writing and blocks on releaseWrite1
        vm.onPageSettled(page1)
        write1Started.await()

        // Page 2 becomes pending, and ViewModel immediately enters onCleared()
        vm.onPageSettled(page2)
        val onClearedMethod = vm.javaClass.getDeclaredMethod("onCleared")
        onClearedMethod.isAccessible = true
        onClearedMethod.invoke(vm)

        // Release page 1 write -> pending page 2 write MUST still complete before scope cancels
        releaseWrite1.complete(Unit)

        coVerify(timeout = 2000L, exactly = 1) {
            repo.updateReadingProgress("b27", 0, page2.slice.startCharOffset, TextCoordSpace.SOURCE_TEXT)
        }
        assertEquals(
            listOf(page1.slice.startCharOffset, page2.slice.startCharOffset),
            savedOffsets.toList()
        )
    }

    @Test
    fun `neighbor preload failure does not disrupt active chapter or set error state`() = runTest {
        val ch0 = Chapter(1L, "b28", 0, "第一章", 0L, 100L)
        val ch1 = Chapter(2L, "b28", 1, "第二章", 100L, 200L)
        val ch2 = Chapter(3L, "b28", 2, "第三章", 200L, 300L)
        val book = Book("b28", "预加载隔离", "/tmp/b28.txt", 300L, "UTF-8", 3, 1, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b28") } returns flowOf(book)
        every { repo.observeChapters("b28") } returns flowOf(listOf(ch0, ch1, ch2))
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章当前正文内容正常展示。"
        coEvery { repo.readChapterRawText(book, ch2) } throws BookFileMissingException("模拟下一章文件异常")
        coEvery { repo.readChapterRawText(book, ch0) } throws IllegalStateException("模拟上一章读取异常")

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b28", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 20) }
        )

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isFileMissing)
        assertNull(state.errorMessage)
        assertTrue(state.pages.isNotEmpty())
        assertTrue(state.pages.all { it.chapterIndex == 1 })
    }

    @Test
    fun `active chapter stays MRU in LRU cache after neighbor preloading`() = runTest {
        val ch0 = Chapter(1L, "b29", 0, "第一章", 0L, 100L)
        val ch1 = Chapter(2L, "b29", 1, "第二章", 100L, 200L)
        val ch2 = Chapter(3L, "b29", 2, "第三章", 200L, 300L)
        val ch3 = Chapter(4L, "b29", 3, "第四章", 300L, 400L)
        val book = Book("b29", "LRU保护", "/tmp/b29.txt", 400L, "UTF-8", 4, 1, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b29") } returns flowOf(book)
        every { repo.observeChapters("b29") } returns flowOf(listOf(ch0, ch1, ch2, ch3))
        coEvery { repo.readChapterRawText(book, ch0) } returns "第一章正文"
        coEvery { repo.readChapterRawText(book, ch1) } returns "第二章正文"
        coEvery { repo.readChapterRawText(book, ch2) } returns "第三章正文"
        coEvery { repo.readChapterRawText(book, ch3) } returns "第四章正文"

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b29", repo, prefsRepo)
        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            MeasureCallback { text, start -> minOf(text.length, start + 20) }
        )

        // Inspect LRU cache via reflection: active chapter 1 must be the newest (last) entry after preloading 2 & 0
        val lruField = vm.javaClass.getDeclaredField("lruCache")
        lruField.isAccessible = true
        val lruCache = lruField.get(vm) as ChapterLruCache
        assertEquals(listOf(2, 0, 1), lruCache.cachedIndices().toList())

        // Inserting a 4th chapter evicts oldest neighbor (chapter 2), keeping active chapter 1 cached!
        lruCache.put(
            CachedChapter(
                chapterIndex = 3,
                title = "第四章",
                rawText = "第四章正文",
                cleanedText = "第四章正文",
                offsetMapping = com.inktrail.reader.engine.cleaner.TextOffsetMapping.identity("第四章正文"),
                cleanerOptions = ReaderPreferences().toTextCleanerOptions(),
                paginationSpec = PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
                pages = emptyList()
            )
        )
        assertNotNull(lruCache.peek(1))
        assertNull(lruCache.peek(2))
    }

    @Test
    fun `superseded pagination is cooperatively cancelled mid-chapter and cannot overwrite newer generation`() = runTest {
        val ch0 = Chapter(1L, "b30", 0, "第一章", 0L, 500L)
        val book = Book("b30", "分页协作取消", "/tmp/b30.txt", 500L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

        val repo = mockk<BookRepository>(relaxed = true)
        every { repo.observeBook("b30") } returns flowOf(book)
        every { repo.observeChapters("b30") } returns flowOf(listOf(ch0))
        coEvery { repo.readChapterRawText(book, ch0) } returns "正".repeat(200)

        val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
        every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

        val vm = createViewModel("b30", repo, prefsRepo)

        var oldMeasureCalls = 0
        lateinit var newCallback: MeasureCallback
        newCallback = MeasureCallback { text, start -> minOf(text.length, start + 100) }

        val oldCallback = MeasureCallback { text, start ->
            oldMeasureCalls++
            if (oldMeasureCalls == 2) {
                // Mid-pagination of old spec, a newer typography spec arrives and supersedes the old generation!
                vm.updatePaginationEnv(
                    PaginationSpec(800, 1200, 22f, 1.6f, 20, 10),
                    newCallback
                )
            }
            minOf(text.length, start + 10)
        }

        vm.updatePaginationEnv(
            PaginationSpec(800, 1200, 18f, 1.6f, 20, 10),
            oldCallback
        )

        // Old 20-page pagination must abort cooperatively right after call #2 instead of measuring all 20 pages
        assertEquals(2, oldMeasureCalls)
        // Final UI state must reflect the newer 2-page pagination (100 chars/page), never overwritten by old spec
        assertEquals(2, vm.uiState.value.pages.size)
        assertEquals(100, vm.uiState.value.pages.first().slice.endCharOffset)
    }

    @Test
    fun `active chapter jump cancels in-flight neighbor preload on dedicated single-thread dispatcher and runs first`() = runTest {
        val paginationDispatcher = createPaginationDispatcher("inktrail-paginator-priority-test")
        try {
            val chapters = (0..3).map { idx ->
                Chapter(idx.toLong() + 1L, "b31", idx, "第${idx + 1}章", idx * 300L, (idx + 1) * 300L)
            }
            val book = Book("b31", "优先级调度", "/tmp/b31.txt", 1200L, "UTF-8", 4, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

            val repo = mockk<BookRepository>(relaxed = true)
            every { repo.observeBook("b31") } returns flowOf(book)
            every { repo.observeChapters("b31") } returns flowOf(chapters)
            coEvery { repo.readChapterRawText(book, chapters[0]) } returns "零".repeat(30)
            coEvery { repo.readChapterRawText(book, chapters[1]) } returns "壹".repeat(200)
            coEvery { repo.readChapterRawText(book, chapters[2]) } returns "贰".repeat(30)
            coEvery { repo.readChapterRawText(book, chapters[3]) } returns "叁".repeat(40)

            val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
            every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

            val neighborEntered = java.util.concurrent.CountDownLatch(1)
            val releaseNeighbor = java.util.concurrent.CountDownLatch(1)
            val ch3Done = java.util.concurrent.CountDownLatch(1)
            val activeCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val maxConcurrentCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val neighborMeasureCount = java.util.concurrent.atomic.AtomicInteger(0)
            val observedThreadIds = java.util.Collections.synchronizedSet(linkedSetOf<Long>())
            val observedThreadNames = java.util.Collections.synchronizedSet(linkedSetOf<String>())

            val callback = MeasureCallback { text, start ->
                val cur = activeCalls.incrementAndGet()
                maxConcurrentCalls.accumulateAndGet(cur, ::maxOf)
                try {
                    val t = Thread.currentThread()
                    @Suppress("DEPRECATION")
                    observedThreadIds += t.id
                    observedThreadNames += t.name
                    if (text.startsWith("壹")) {
                        neighborMeasureCount.incrementAndGet()
                        neighborEntered.countDown()
                        releaseNeighbor.await(5, java.util.concurrent.TimeUnit.SECONDS)
                    }
                    val end = minOf(text.length, start + 20)
                    if (text.startsWith("叁") && end >= text.length) {
                        ch3Done.countDown()
                    }
                    end
                } finally {
                    activeCalls.decrementAndGet()
                }
            }

            val vm = createViewModel("b31", repo, prefsRepo, paginationDispatcher = paginationDispatcher)
            vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), callback)

            // Wait until neighbor chapter 1 preload enters pagination on the dedicated thread
            assertTrue("Neighbor preload should start", neighborEntered.await(5, java.util.concurrent.TimeUnit.SECONDS))

            // User jumps to chapter 3 while chapter 1 preload is in flight
            vm.jumpToChapter(3, targetCharOffset = 0)
            releaseNeighbor.countDown()

            assertTrue("Active chapter 3 should paginate promptly", ch3Done.await(5, java.util.concurrent.TimeUnit.SECONDS))

            // Wait briefly for main state emission after pagination completes
            val deadline = System.currentTimeMillis() + 3000L
            while (vm.uiState.value.pages.none { it.chapterIndex == 3 } && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L)
            }

            assertEquals(1, maxConcurrentCalls.get())
            assertEquals("All measurements must run on one fixed thread ID", 1, observedThreadIds.size)
            assertTrue(observedThreadNames.all { it.startsWith("inktrail-paginator-priority-test") })
            assertEquals("Cancelled neighbor chapter 1 must abort after page 1", 1, neighborMeasureCount.get())
            assertEquals(3, vm.uiState.value.currentChapterIndex)
            assertTrue(vm.uiState.value.pages.any { it.chapterIndex == 3 })
        } finally {
            paginationDispatcher.close()
        }
    }

    @Test
    fun `callback replacement mid-pagination on dedicated dispatcher never lets stale callback pollute UI`() = runTest {
        val paginationDispatcher = createPaginationDispatcher("inktrail-paginator-cb-test")
        try {
            val ch0 = Chapter(1L, "b32", 0, "第一章", 0L, 200L)
            val book = Book("b32", "回调替换", "/tmp/b32.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L, coordSpace = TextCoordSpace.SOURCE_TEXT)

            val repo = mockk<BookRepository>(relaxed = true)
            every { repo.observeBook("b32") } returns flowOf(book)
            every { repo.observeChapters("b32") } returns flowOf(listOf(ch0))
            coEvery { repo.readChapterRawText(book, ch0) } returns "测".repeat(120)

            val prefsRepo = mockk<ReaderPreferencesRepository>(relaxed = true)
            every { prefsRepo.preferences } returns flowOf(ReaderPreferences())

            val oldEntered = java.util.concurrent.CountDownLatch(1)
            val releaseOld = java.util.concurrent.CountDownLatch(1)
            val newFinished = java.util.concurrent.CountDownLatch(1)
            val activeCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val maxConcurrentCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val oldCalls = java.util.concurrent.atomic.AtomicInteger(0)

            val oldCallback = MeasureCallback { text, start ->
                val cur = activeCalls.incrementAndGet()
                maxConcurrentCalls.accumulateAndGet(cur, ::maxOf)
                try {
                    oldCalls.incrementAndGet()
                    oldEntered.countDown()
                    releaseOld.await(5, java.util.concurrent.TimeUnit.SECONDS)
                    minOf(text.length, start + 10)
                } finally {
                    activeCalls.decrementAndGet()
                }
            }
            val newCallback = MeasureCallback { text, start ->
                val cur = activeCalls.incrementAndGet()
                maxConcurrentCalls.accumulateAndGet(cur, ::maxOf)
                try {
                    val end = minOf(text.length, start + 60)
                    if (end >= text.length) newFinished.countDown()
                    end
                } finally {
                    activeCalls.decrementAndGet()
                }
            }

            val vm = createViewModel("b32", repo, prefsRepo, paginationDispatcher = paginationDispatcher)
            vm.updatePaginationEnv(PaginationSpec(800, 1200, 18f, 1.6f, 20, 10), oldCallback)
            assertTrue(oldEntered.await(5, java.util.concurrent.TimeUnit.SECONDS))

            // Replace callback & spec while oldCallback is blocked on dedicated thread
            vm.updatePaginationEnv(PaginationSpec(800, 1200, 22f, 1.6f, 20, 10), newCallback)
            releaseOld.countDown()

            assertTrue(newFinished.await(5, java.util.concurrent.TimeUnit.SECONDS))
            val deadline = System.currentTimeMillis() + 3000L
            while (vm.uiState.value.pages.size != 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L)
            }

            assertEquals(1, maxConcurrentCalls.get())
            assertEquals(1, oldCalls.get())
            assertEquals(2, vm.uiState.value.pages.size)
            assertEquals(60, vm.uiState.value.pages.first().slice.endCharOffset)
        } finally {
            paginationDispatcher.close()
        }
    }
}
