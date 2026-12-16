package com.inktrail.reader.ui.reader

import android.os.Looper
import android.util.Log
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inktrail.reader.di.EngineAndStorageModule
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.ReaderFontFamily
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.domain.usecase.LoadChapterPagesUseCase
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.PaginationCancelledException
import com.inktrail.reader.ui.theme.toComposeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/**
 * Stage 3 / Step 3.6-D production-chain Android instrumented integration test.
 *
 * Uses the real Compose [TextMeasurer] (`rememberTextMeasurer(cacheSize = 64)`), real
 * [ComposeTextMeasureCallback], real [EngineAndStorageModule.providePaginationDispatcher],
 * and real [LoadChapterPagesUseCase.paginateAsync] call chain on Android API 35.
 */
@RunWith(AndroidJUnit4::class)
class ProductionPaginationIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val productionPaginationDispatcher = EngineAndStorageModule.providePaginationDispatcher()

    @After
    fun tearDown() {
        // Close the locally created test instance of the production dispatcher so this test
        // leaves zero lingering daemon threads in the instrumentation process.
        (productionPaginationDispatcher as? ExecutorCoroutineDispatcher)?.close()
    }

    private data class ProductionComposeEnv(
        val prodMeasurer: TextMeasurer,
        val fontFamilyResolver: FontFamily.Resolver,
        val density: Density,
        val layoutDirection: LayoutDirection
    )

    private fun captureProductionEnv(): ProductionComposeEnv {
        var env: ProductionComposeEnv? = null
        composeRule.setContent {
            env = ProductionComposeEnv(
                prodMeasurer = rememberTextMeasurer(cacheSize = 64),
                fontFamilyResolver = LocalFontFamilyResolver.current,
                density = LocalDensity.current,
                layoutDirection = LocalLayoutDirection.current
            )
        }
        composeRule.waitForIdle()
        return requireNotNull(env)
    }

    private fun buildStyle(fontSizeSp: Float = 18f): TextStyle = TextStyle(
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

    private fun buildCallback(
        measurer: TextMeasurer,
        density: Density,
        style: TextStyle,
        widthPx: Int = 920,
        heightPx: Int = 1600
    ): ComposeTextMeasureCallback {
        val paragraphSpacingPx = with(density) { 10.dp.toPx() }
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val blankLineHeightPx = ComposeTextMeasureCallback.computeBlankLineHeightPx(
            fontSizePx = fontSizePx,
            lineHeightMultiplier = 1.6f,
            paragraphSpacingPx = paragraphSpacingPx
        )
        return ComposeTextMeasureCallback(
            textMeasurer = measurer,
            bodyTextStyle = style,
            contentWidthPx = widthPx,
            contentHeightPx = heightPx,
            paragraphSpacingPx = paragraphSpacingPx,
            blankLineHeightPx = blankLineHeightPx
        )
    }

    private fun buildSampleChapter(): String = buildString {
        appendLine("　　第一章：生产分页链路集成验收")
        appendLine()
        repeat(24) { idx ->
            appendLine(
                "　　第 ${idx + 1} 段：验证 LoadChapterPagesUseCase.paginateAsync 在真实 Android 15 运行时" +
                    "通过 @PaginationDispatcher（inktrail-paginator）串行调用 Compose TextMeasurer，" +
                    "覆盖霞鹜文楷、English 12345、标点「测试」与 Emoji 😀✨ 𠮷。"
            )
        }
    }

    private fun createUseCase(): LoadChapterPagesUseCase = LoadChapterPagesUseCase(
        bookRepository = StubBookRepository(),
        textCleaner = EngineAndStorageModule.provideTextCleaner(),
        paginator = EngineAndStorageModule.providePaginator(),
        defaultDispatcher = EngineAndStorageModule.provideDefaultDispatcher(),
        paginationDispatcher = productionPaginationDispatcher
    )

    @Test
    fun productionPaginateAsyncRunsOnInktrailPaginatorThreadAndMatchesMainReference() {
        val env = captureProductionEnv()
        val useCase = createUseCase()
        val style = buildStyle(18f)
        val prodCallback = buildCallback(env.prodMeasurer, env.density, style)

        // Independent uncached Main-thread reference TextMeasurer to avoid cache contamination
        val mainRefMeasurer = TextMeasurer(
            defaultFontFamilyResolver = env.fontFamilyResolver,
            defaultDensity = env.density,
            defaultLayoutDirection = env.layoutDirection,
            cacheSize = 0
        )
        val mainRefCallback = buildCallback(mainRefMeasurer, env.density, style)

        val chapterText = buildSampleChapter()
        val observedThreadNames = Collections.synchronizedSet(linkedSetOf<String>())
        val observedThreadIds = Collections.synchronizedSet(linkedSetOf<Long>())

        val trackingProdCallback = MeasureCallback { text, start ->
            val current = Thread.currentThread()
            observedThreadNames += current.name
            @Suppress("DEPRECATION")
            observedThreadIds += current.id
            assertNotEquals(
                "Production TextMeasurer.measure must NOT execute on Main Looper",
                Looper.getMainLooper(),
                Looper.myLooper()
            )
            prodCallback.measurePageEnd(text, start)
        }

        runBlocking {
            val cleaned = useCase.cleanTextWithMappingAsync(chapterText, TextCleanerOptions(enabled = true))
            val (bgPages, bgAnchorPage) = useCase.paginateAsync(
                cleanedText = cleaned.text,
                anchorCharOffset = 0,
                measureCallback = trackingProdCallback
            )

            val (mainPages, mainAnchorPage) = withContext(Dispatchers.Main) {
                assertEquals(Looper.getMainLooper(), Looper.myLooper())
                useCase.paginate(
                    cleanedText = cleaned.text,
                    anchorCharOffset = 0,
                    measureCallback = mainRefCallback
                )
            }

            assertTrue("Expected multi-page production output", bgPages.size >= 3)
            assertEquals(1, observedThreadIds.size)
            assertTrue(
                "Expected inktrail-paginator thread, got $observedThreadNames",
                observedThreadNames.all { it.startsWith("inktrail-paginator") }
            )
            assertEquals(mainAnchorPage, bgAnchorPage)
            assertEquals("Page count mismatch vs Main reference", mainPages.size, bgPages.size)
            for (i in mainPages.indices) {
                assertEquals("Page $i startCharOffset mismatch", mainPages[i].startCharOffset, bgPages[i].startCharOffset)
                assertEquals("Page $i endCharOffset mismatch", mainPages[i].endCharOffset, bgPages[i].endCharOffset)
                assertEquals("Page $i text mismatch", mainPages[i].text, bgPages[i].text)
            }

            Log.i(
                TAG,
                "PASS prod paginateAsync pages=${bgPages.size} thread=${observedThreadNames.first()} id=${observedThreadIds.first()}"
            )
        }
    }

    @Test
    fun cancellingMidPaginationLeavesCacheUncommittedAndImmediateFollowUpTaskSucceeds() {
        val env = captureProductionEnv()
        val useCase = createUseCase()
        val chapterText = buildSampleChapter()
        val lruCache = ChapterLruCache(maxCapacity = 3)
        val specOld = PaginationSpec(920, 1600, 18f, 1.6f, 20, 10)
        val specNew = PaginationSpec(920, 1600, 22f, 1.6f, 20, 10)

        val oldCallback = buildCallback(env.prodMeasurer, env.density, buildStyle(18f))
        val newCallback = buildCallback(env.prodMeasurer, env.density, buildStyle(22f))
        val observedThreadIds = Collections.synchronizedSet(linkedSetOf<Long>())

        runBlocking {
            val cleanerOpts = TextCleanerOptions(enabled = true)
            val cleaned = useCase.cleanTextWithMappingAsync(chapterText, cleanerOpts)

            // 1. Cancel mid-pagination at page 2; verify exception is thrown and cache stays empty
            var cancelFlag = false
            var oldMeasuredPages = 0
            val cancellingOldCallback = MeasureCallback { text, start ->
                @Suppress("DEPRECATION")
                observedThreadIds += Thread.currentThread().id
                assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
                oldMeasuredPages++
                if (oldMeasuredPages == 2) {
                    cancelFlag = true
                }
                oldCallback.measurePageEnd(text, start)
            }

            var cancelledException: PaginationCancelledException? = null
            try {
                val (partialPages, _) = useCase.paginateAsync(
                    cleanedText = cleaned.text,
                    anchorCharOffset = 0,
                    measureCallback = cancellingOldCallback,
                    isCancelled = { cancelFlag }
                )
                // Must never reach cache commit when cancelled
                lruCache.put(
                    CachedChapter(
                        chapterIndex = 0,
                        title = "第一章",
                        rawText = chapterText,
                        cleanedText = cleaned.text,
                        offsetMapping = cleaned.mapping,
                        cleanerOptions = cleanerOpts,
                        paginationSpec = specOld,
                        pages = partialPages
                    )
                )
            } catch (e: PaginationCancelledException) {
                cancelledException = e
            }

            assertNotNull("Expected PaginationCancelledException", cancelledException)
            assertEquals("Must abort right after page 2", 2, oldMeasuredPages)
            assertNull("Cancelled pagination must not commit partial result to cache", lruCache.peek(0))

            // 2. Immediately launch a new pagination task on the same production dispatcher
            val (newPages, _) = useCase.paginateAsync(
                cleanedText = cleaned.text,
                anchorCharOffset = 0,
                measureCallback = MeasureCallback { text, start ->
                    @Suppress("DEPRECATION")
                    observedThreadIds += Thread.currentThread().id
                    assertTrue(Thread.currentThread().name.startsWith("inktrail-paginator"))
                    newCallback.measurePageEnd(text, start)
                }
            )
            assertFalse(newPages.isEmpty())
            assertEquals(cleaned.text, newPages.joinToString("") { it.text })

            lruCache.put(
                CachedChapter(
                    chapterIndex = 0,
                    title = "第一章",
                    rawText = chapterText,
                    cleanedText = cleaned.text,
                    offsetMapping = cleaned.mapping,
                    cleanerOptions = cleanerOpts,
                    paginationSpec = specNew,
                    pages = newPages
                )
            )

            assertEquals(specNew, lruCache.peek(0)?.paginationSpec)
            assertEquals(1, observedThreadIds.size)
            Log.i(TAG, "PASS cancel & immediate follow-up pages=${newPages.size} threadId=${observedThreadIds.first()}")
        }
    }

    private class StubBookRepository : BookRepository {
        override fun observeBooks(): Flow<List<Book>> = emptyFlow()
        override fun observeBook(bookId: String): Flow<Book?> = emptyFlow()
        override suspend fun getBook(bookId: String): Book? = null
        override suspend fun getChapters(bookId: String): List<Chapter> = emptyList()
        override fun observeChapters(bookId: String): Flow<List<Chapter>> = emptyFlow()
        override suspend fun getChapter(bookId: String, chapterIndex: Int): Chapter? = null
        override suspend fun readChapterRawText(book: Book, chapter: Chapter): String = ""
        override suspend fun saveImportedBook(book: Book, chapters: List<Chapter>) = Unit
        override suspend fun updateReadingProgress(bookId: String, chapterIndex: Int, charOffset: Int, coordSpace: TextCoordSpace) = Unit
        override suspend fun touchLastReadAt(bookId: String, lastReadAt: Long) = Unit
        override suspend fun updateBookCover(bookId: String, coverPath: String?) = Unit
        override suspend fun setBookCoverFromImageUri(bookId: String, uriString: String): String = ""
        override suspend fun deleteBook(bookId: String) = Unit
    }

    companion object {
        private const val TAG = "ProdPaginationIntTest"
    }
}
