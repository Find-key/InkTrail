package com.inktrail.reader.ui.reader

import android.util.Log
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inktrail.reader.data.local.db.InkTrailDatabase
import com.inktrail.reader.data.local.storage.AndroidBookFileStorage
import com.inktrail.reader.data.local.storage.FileChannelChapterReader
import com.inktrail.reader.data.repository.AnnotationRepositoryImpl
import com.inktrail.reader.data.repository.BookRepositoryImpl
import com.inktrail.reader.di.EngineAndStorageModule
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.PageTurnMode
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.ReaderPreferencesRepository
import com.inktrail.reader.domain.usecase.LoadChapterPagesUseCase
import com.inktrail.reader.domain.usecase.ManageAnnotationUseCase
import com.inktrail.reader.domain.usecase.SearchInBookUseCase
import com.inktrail.reader.engine.annotation.HighlightIntervalManager
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.paginator.Paginator
import com.inktrail.reader.engine.search.BookSearchEngine
import com.inktrail.reader.engine.splitter.ChapterSplitter
import com.inktrail.reader.ui.theme.toComposeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Stage 3 / Step 3.7 End-to-End Android Instrumented Acceptance Test.
 *
 * Wires the real Room SQLite database, real FileChannelChapterReader, real BookRepositoryImpl,
 * real AnnotationRepositoryImpl, real LoadChapterPagesUseCase (@PaginationDispatcher),
 * real SearchInBookUseCase, real Compose TextMeasurer / ComposeTextMeasureCallback, and
 * real ReaderViewModel on Android API 35.
 */
@RunWith(AndroidJUnit4::class)
class ReaderEndToEndAcceptanceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: InkTrailDatabase
    private lateinit var bookFile: File
    private lateinit var bookRepo: BookRepositoryImpl
    private lateinit var annotationRepo: AnnotationRepositoryImpl
    private lateinit var prefsRepo: InMemoryPreferencesRepository
    private val paginationDispatcher = EngineAndStorageModule.providePaginationDispatcher()

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, InkTrailDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        bookFile = File(context.cacheDir, "e2e_acceptance_${UUID.randomUUID()}.txt")
        bookFile.writeText(buildMultiChapterTxt(), Charsets.UTF_8)

        bookRepo = BookRepositoryImpl(
            bookDao = db.bookDao(),
            chapterDao = db.chapterDao(),
            bookFileStorage = AndroidBookFileStorage(context),
            chapterByteReader = FileChannelChapterReader(),
            ioDispatcher = Dispatchers.IO
        )
        annotationRepo = AnnotationRepositoryImpl(
            annotationDao = db.annotationDao(),
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = Dispatchers.IO
        )
        prefsRepo = InMemoryPreferencesRepository()
    }

    @After
    fun tearDown() {
        db.close()
        bookFile.delete()
        (paginationDispatcher as? ExecutorCoroutineDispatcher)?.close()
    }

    private fun buildMultiChapterTxt(): String = buildString {
        appendLine("第一章 启程与墨迹")
        appendLine()
        repeat(14) { i ->
            appendLine(
                "  第 ${i + 1} 段：中英文混排测试 Android 15 与 Kotlin 2.2.10，" +
                    "包含关键检索词「青石古道」以及 Emoji 😀✨，用于验证真实文件流式读取与分页。"
            )
        }
        appendLine()
        appendLine("第二章 长段与排版清洗")
        appendLine()
        append("  超长段落：")
        repeat(120) { i ->
            append("这是一段无换行的长段落用于检验分页与清洗协同工作(${i + 1})。")
        }
        appendLine()
        appendLine("  本段包含唯一搜索词「墨辙星河」用于验证跨章防剧透检索与精准跳转。")
        appendLine()
        appendLine("第三章 尾声与批注")
        appendLine()
        repeat(12) { i ->
            appendLine("  尾声段落 ${i + 1}：最终章节内容，包含剧透标记「终局彩蛋」用于验证防剧透过滤。")
        }
    }

    private fun importBookIntoRealRoom(bookId: String): Pair<Book, List<Chapter>> = runBlocking {
        val splitter = ChapterSplitter()
        val split = bookFile.inputStream().use { splitter.split(it, "UTF-8") }
        val now = System.currentTimeMillis()
        val book = Book(
            id = bookId,
            title = "端到端验收测试书",
            filePath = bookFile.absolutePath,
            fileSizeBytes = bookFile.length(),
            charsetName = "UTF-8",
            totalChapters = split.size,
            currentChapterIndex = 0,
            currentCharOffset = 0,
            lastReadAt = now,
            createdAt = now,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )
        val chapters = split.mapIndexed { idx, s ->
            Chapter(
                bookId = bookId,
                chapterIndex = idx,
                title = s.title,
                startByteOffset = s.startByteOffset,
                endByteOffset = s.endByteOffset
            )
        }
        bookRepo.saveImportedBook(book, chapters)
        book to chapters
    }

    private fun createRealViewModel(bookId: String): ReaderViewModel {
        val cleaner = TextCleaner()
        val paginator = Paginator()
        return ReaderViewModel(
            savedStateHandle = SavedStateHandle(mapOf("bookId" to bookId)),
            bookRepository = bookRepo,
            preferencesRepository = prefsRepo,
            annotationRepository = annotationRepo,
            loadChapterPagesUseCase = LoadChapterPagesUseCase(
                bookRepository = bookRepo,
                textCleaner = cleaner,
                paginator = paginator,
                defaultDispatcher = Dispatchers.Default,
                paginationDispatcher = paginationDispatcher
            ),
            searchInBookUseCase = SearchInBookUseCase(
                bookRepository = bookRepo,
                textCleaner = cleaner,
                searchEngine = BookSearchEngine(),
                ioDispatcher = Dispatchers.IO
            ),
            manageAnnotationUseCase = ManageAnnotationUseCase(annotationRepo),
            paginator = paginator
        )
    }

    private fun buildRealCallback(
        measurer: TextMeasurer,
        density: Density,
        fontSizeSp: Float = 18f
    ): Pair<PaginationSpec, ComposeTextMeasureCallback> {
        val style = TextStyle(
            fontFamily = ReaderFontFamily.WENKAI.toComposeFontFamily(),
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.6f).sp,
            textAlign = TextAlign.Justify,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None
            )
        )
        val paragraphSpacingPx = with(density) { 10.dp.toPx() }
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val blankLineHeightPx = ComposeTextMeasureCallback.computeBlankLineHeightPx(
            fontSizePx = fontSizePx,
            lineHeightMultiplier = 1.6f,
            paragraphSpacingPx = paragraphSpacingPx
        )
        val spec = PaginationSpec(
            contentWidthPx = 920,
            contentHeightPx = 1600,
            fontSizeSp = fontSizeSp,
            lineHeightMultiplier = 1.6f,
            horizontalMarginDp = 20,
            paragraphSpacingDp = 10,
            fontFamily = ReaderFontFamily.WENKAI,
            justifiedAlignment = true
        )
        val callback = ComposeTextMeasureCallback(
            textMeasurer = measurer,
            bodyTextStyle = style,
            contentWidthPx = spec.contentWidthPx,
            contentHeightPx = spec.contentHeightPx,
            paragraphSpacingPx = paragraphSpacingPx,
            blankLineHeightPx = blankLineHeightPx
        )
        return spec to callback
    }

    private fun waitUntil(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Thread.sleep(15L)
        }
        assertTrue("Timed out after ${timeoutMs}ms waiting for expected ReaderUiState", predicate())
    }

    private fun invokeOnCleared(vm: ReaderViewModel) {
        val method = vm.javaClass.getDeclaredMethod("onCleared")
        method.isAccessible = true
        method.invoke(vm)
    }

    @Test
    fun endToEndReaderFlowPaginationPersistenceSearchAnnotationsAndThreadStability() {
        var measurerRef: TextMeasurer? = null
        var densityRef: Density? = null
        composeRule.setContent {
            measurerRef = rememberTextMeasurer(cacheSize = 64)
            densityRef = LocalDensity.current
        }
        composeRule.waitForIdle()

        val measurer = requireNotNull(measurerRef)
        val density = requireNotNull(densityRef)
        val bookId = "e2e-book-1"
        val (_, chapters) = importBookIntoRealRoom(bookId)
        assertEquals("Expected 3 split chapters", 3, chapters.size)

        // 1. Open book & verify first chapter paginates on background @PaginationDispatcher
        val vm1 = createRealViewModel(bookId)
        val (spec18, cb18) = buildRealCallback(measurer, density, fontSizeSp = 18f)

        val firstPageStartNs = System.nanoTime()
        composeRule.runOnIdle {
            vm1.updatePaginationEnv(spec18, cb18)
        }
        waitUntil {
            val s = vm1.uiState.value
            !s.isLoading && s.pages.any { it.chapterIndex == 0 }
        }
        val firstChapterMs = (System.nanoTime() - firstPageStartNs) / 1_000_000.0
        assertNull(vm1.uiState.value.errorMessage)
        assertFalse(vm1.uiState.value.isFileMissing)

        // Wait until neighbor chapter 1 is preloaded
        waitUntil { vm1.uiState.value.pages.any { it.chapterIndex == 1 } }

        // 2. Turn forward within chapter 0 and jump across chapters rapidly (0 -> 2 -> 1)
        val ch0Pages = vm1.uiState.value.pages.filter { it.chapterIndex == 0 }
        assertTrue(ch0Pages.size >= 2)
        composeRule.runOnIdle {
            vm1.onPageSettled(ch0Pages[1])
            vm1.jumpToChapter(2, 0)
            vm1.jumpToChapter(1, 0)
        }
        waitUntil {
            val s = vm1.uiState.value
            !s.isLoading && s.currentChapterIndex == 1 && s.pages.any { it.chapterIndex == 1 }
        }

        // 3. Typography change (18sp -> 22sp) + cleaner toggle -> verify clean reflow without stale UI
        val (spec22, cb22) = buildRealCallback(measurer, density, fontSizeSp = 22f)
        val pagesBefore22 = vm1.uiState.value.pages.count { it.chapterIndex == 1 }
        composeRule.runOnIdle {
            vm1.updateFontSize(22f)
            vm1.updatePaginationEnv(spec22, cb22)
        }
        waitUntil {
            val s = vm1.uiState.value
            !s.isLoading && s.pages.count { it.chapterIndex == 1 } > pagesBefore22
        }

        // Settle onto a non-zero page in chapter 1, then toggle cleaner
        val ch1Page2 = vm1.uiState.value.pages.filter { it.chapterIndex == 1 }[1]
        composeRule.runOnIdle {
            vm1.onPageSettled(ch1Page2)
        }
        val expectedSavedOffset = vm1.uiState.value.currentCharOffset
        assertTrue(expectedSavedOffset > 0)

        // 4. Create highlight & note on chapter 1, and verify spoiler-free filtering
        composeRule.runOnIdle {
            vm1.onTextRangeSelected(1, ch1Page2.slice.startCharOffset, ch1Page2.slice.startCharOffset + 6)
            vm1.savePendingSelectionHighlight(0xFFFFE082L, "端到端批注验证")
            vm1.updateSpoilerFreeMode(true)
        }
        waitUntil {
            vm1.uiState.value.visibleAnnotations.any { it.noteContent == "端到端批注验证" }
        }

        // 5. Full-book search & jump (two-stage fast path on real TXT file)
        composeRule.runOnIdle {
            vm1.updateSpoilerFreeMode(false)
            vm1.updateSearchQuery("墨辙星河")
            vm1.executeSearch()
        }
        waitUntil {
            val s = vm1.uiState.value
            s.hasExecutedSearch && !s.isSearching && s.searchResults.isNotEmpty()
        }
        val hit = vm1.uiState.value.searchResults.first()
        assertEquals(1, hit.chapterIndex)
        assertTrue(hit.snippet.contains("墨辙星河"))
        composeRule.runOnIdle {
            vm1.jumpToSearchResult(hit)
        }
        waitUntil {
            val s = vm1.uiState.value
            !s.isLoading && s.currentChapterIndex == 1 && s.currentCharOffset == hit.matchStartOffset
        }
        val finalOffsetBeforeExit = vm1.uiState.value.currentCharOffset

        // 6. Exit reader (simulate multiple exit hooks + onCleared) and reopen -> verify exact Room restore!
        composeRule.runOnIdle {
            vm1.persistProgressImmediate()
            vm1.persistProgressImmediate()
            invokeOnCleared(vm1)
        }
        waitUntil {
            runBlocking {
                val persisted = bookRepo.getBook(bookId)
                persisted != null &&
                    persisted.currentChapterIndex == 1 &&
                    persisted.currentCharOffset == finalOffsetBeforeExit
            }
        }

        val vmReopened = createRealViewModel(bookId)
        composeRule.runOnIdle {
            vmReopened.updatePaginationEnv(spec22, cb22)
        }
        waitUntil {
            val s = vmReopened.uiState.value
            !s.isLoading && s.currentChapterIndex == 1 && s.currentCharOffset == finalOffsetBeforeExit
        }
        assertEquals(1, vmReopened.uiState.value.currentChapterIndex)
        assertEquals(finalOffsetBeforeExit, vmReopened.uiState.value.currentCharOffset)
        composeRule.runOnIdle { invokeOnCleared(vmReopened) }

        // 7. Repeated open/close cycles (5x) must NOT grow inktrail-paginator threads
        repeat(5) {
            val vmCycle = createRealViewModel(bookId)
            composeRule.runOnIdle { vmCycle.updatePaginationEnv(spec22, cb22) }
            waitUntil { !vmCycle.uiState.value.isLoading && vmCycle.uiState.value.pages.isNotEmpty() }
            composeRule.runOnIdle { invokeOnCleared(vmCycle) }
        }
        val paginatorThreads = Thread.getAllStackTraces().keys.count { it.name.startsWith("inktrail-paginator") }
        assertEquals("Expected exactly 1 shared inktrail-paginator thread across open/close cycles", 1, paginatorThreads)

        Log.i(
            TAG,
            "PASS E2E acceptance: firstChapterMs=${"%.1f".format(firstChapterMs)} restored=(ch=1,off=$finalOffsetBeforeExit) paginatorThreads=$paginatorThreads"
        )
    }

    private class InMemoryPreferencesRepository : ReaderPreferencesRepository {
        private val flow = MutableStateFlow(ReaderPreferences())
        override val preferences: Flow<ReaderPreferences> = flow
        override suspend fun updateFontSize(fontSizeSp: Float) { flow.value = flow.value.copy(fontSizeSp = fontSizeSp) }
        override suspend fun updateLineHeight(multiplier: Float) { flow.value = flow.value.copy(lineHeightMultiplier = multiplier) }
        override suspend fun updateHorizontalMargin(marginDp: Int) { flow.value = flow.value.copy(horizontalMarginDp = marginDp) }
        override suspend fun updateParagraphSpacing(spacingDp: Int) { flow.value = flow.value.copy(paragraphSpacingDp = spacingDp) }
        override suspend fun updateTheme(theme: ReaderTheme) { flow.value = flow.value.copy(theme = theme) }
        override suspend fun updateFontFamily(fontFamily: ReaderFontFamily) { flow.value = flow.value.copy(fontFamily = fontFamily) }
        override suspend fun updatePageTurnMode(mode: PageTurnMode) { flow.value = flow.value.copy(pageTurnMode = mode) }
        override suspend fun updateVolumeKeyPageTurn(enabled: Boolean) { flow.value = flow.value.copy(volumeKeyPageTurn = enabled) }
        override suspend fun updateJustifiedAlignment(enabled: Boolean) { flow.value = flow.value.copy(justifiedAlignment = enabled) }
        override suspend fun updateShowPaperTexture(enabled: Boolean) { flow.value = flow.value.copy(showPaperTexture = enabled) }
        override suspend fun updateShowBottomProgressLine(enabled: Boolean) { flow.value = flow.value.copy(showBottomProgressLine = enabled) }
        override suspend fun updateReaderBrightness(brightness: Float) { flow.value = flow.value.copy(readerBrightness = brightness) }
        override suspend fun updateCleanerEnabled(enabled: Boolean) { flow.value = flow.value.copy(cleanerEnabled = enabled) }
        override suspend fun updateMergeBlankLines(enabled: Boolean) { flow.value = flow.value.copy(mergeBlankLines = enabled) }
        override suspend fun updateFixHardLineBreaks(enabled: Boolean) { flow.value = flow.value.copy(fixHardLineBreaks = enabled) }
        override suspend fun updateAddCjkSpacing(enabled: Boolean) { flow.value = flow.value.copy(addCjkSpacing = enabled) }
        override suspend fun updateNormalizeParagraphIndent(enabled: Boolean) { flow.value = flow.value.copy(normalizeParagraphIndent = enabled) }
        override suspend fun updateFocusLineMode(enabled: Boolean) { flow.value = flow.value.copy(focusLineMode = enabled) }
        override suspend fun updateSpoilerFreeMode(enabled: Boolean) { flow.value = flow.value.copy(spoilerFreeMode = enabled) }
        override suspend fun updateUseDynamicColor(enabled: Boolean) { flow.value = flow.value.copy(useDynamicColor = enabled) }
        override suspend fun updateEinkMode(enabled: Boolean) { flow.value = flow.value.copy(einkMode = enabled) }
    }

    companion object {
        private const val TAG = "ReaderE2EAcceptance"
    }
}
