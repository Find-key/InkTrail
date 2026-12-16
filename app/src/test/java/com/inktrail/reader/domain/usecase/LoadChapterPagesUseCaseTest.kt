package com.inktrail.reader.domain.usecase

import com.inktrail.reader.di.createPaginationDispatcher
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.Paginator
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoadChapterPagesUseCaseTest {

    private val book = Book(
        id = "book-1",
        title = "测试书籍",
        filePath = "/tmp/book.txt",
        fileSizeBytes = 1024L,
        charsetName = "UTF-8",
        totalChapters = 1,
        currentChapterIndex = 0,
        currentCharOffset = 0,
        lastReadAt = 0L,
        createdAt = 0L
    )

    private val chapter = Chapter(
        bookId = "book-1",
        chapterIndex = 0,
        title = "第一章",
        startByteOffset = 0L,
        endByteOffset = 100L
    )

    @Test
    fun `clean text with cleaner disabled produces identity mapping and paginates DisplayText`() = runTest {
        val rawText = "第一章 启程\n正文内容保持原样。"
        val repo = mockk<BookRepository>()
        coEvery { repo.readChapterRawText(book, chapter) } returns rawText

        val useCase = LoadChapterPagesUseCase(
            bookRepository = repo,
            textCleaner = TextCleaner(),
            paginator = Paginator(),
            defaultDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val loaded = useCase(
            book = book,
            chapter = chapter,
            cleanerOptions = TextCleanerOptions(enabled = false),
            anchorCharOffset = 0,
            measureCallback = MeasureCallback { text, start -> (start + 6).coerceAtMost(text.length) }
        )

        assertEquals(rawText, loaded.rawText)
        assertEquals(rawText, loaded.cleanedText)
        assertTrue(loaded.offsetMapping.isIdentity)
        assertEquals(rawText.length, loaded.offsetMapping.sourceLength)
        assertEquals(loaded.cleanedText.length, loaded.offsetMapping.displayLength)
        assertEquals(loaded.cleanedText, loaded.pages.joinToString("") { it.text })
    }

    @Test
    fun `dirty text produces non-identity mapping matching rawText and cleanedText and paginates DisplayText only`() = runTest {
        val rawText = "\uFEFF  只见\r\n远处我用Kotlin   \r\n\r\n\r\n  天亮了。"
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = true,
            addCjkSpacing = true,
            normalizeParagraphIndent = true
        )
        val repo = mockk<BookRepository>()
        coEvery { repo.readChapterRawText(book, chapter) } returns rawText

        val cleaner = TextCleaner()
        val useCase = LoadChapterPagesUseCase(
            bookRepository = repo,
            textCleaner = cleaner,
            paginator = Paginator(),
            defaultDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val loaded = useCase(
            book = book,
            chapter = chapter,
            cleanerOptions = opts,
            anchorCharOffset = 0,
            measureCallback = MeasureCallback { text, start -> (start + 8).coerceAtMost(text.length) }
        )

        assertEquals(rawText, loaded.rawText)
        assertEquals(cleaner.clean(rawText, opts), loaded.cleanedText)
        assertFalse(loaded.offsetMapping.isIdentity)
        assertEquals(rawText.length, loaded.offsetMapping.sourceLength)
        assertEquals(loaded.cleanedText.length, loaded.offsetMapping.displayLength)
        // Pages strictly reconstruct DisplayText (cleanedText), never rawText
        assertEquals(loaded.cleanedText, loaded.pages.joinToString("") { it.text })
        assertEquals(0, loaded.pages.first().startCharOffset)
        assertEquals(loaded.cleanedText.length, loaded.pages.last().endCharOffset)
    }

    @Test
    fun `cleanTextWithMappingAsync and hasOversizedSingleLineAsync run on injected defaultDispatcher with identical results`() = runTest {
        var dispatchCount = 0
        val trackingDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                dispatchCount++
                block.run()
            }
        }
        val cleaner = TextCleaner()
        val useCase = LoadChapterPagesUseCase(
            bookRepository = mockk(relaxed = true),
            textCleaner = cleaner,
            paginator = Paginator(),
            defaultDispatcher = trackingDispatcher
        )

        val rawText = "\uFEFF  第一段\r\n继续句子   \r\n\r\n\r\n  第二段我用Kotlin。"
        val opts = TextCleanerOptions(enabled = true)
        val expected = cleaner.cleanWithMapping(rawText, opts)
        val actual = useCase.cleanTextWithMappingAsync(rawText, opts)

        assertEquals(1, dispatchCount)
        assertEquals(expected.text, actual.text)
        assertEquals(expected.mapping.sourceLength, actual.mapping.sourceLength)
        assertEquals(expected.mapping.displayLength, actual.mapping.displayLength)
        assertEquals(
            expected.mapping.displayRangeToSource(0, expected.text.length),
            actual.mapping.displayRangeToSource(0, actual.text.length)
        )

        assertFalse(useCase.hasOversizedSingleLineAsync("短行\n短行", threshold = 20))
        assertTrue(useCase.hasOversizedSingleLineAsync("A".repeat(25), threshold = 20))
        assertEquals(3, dispatchCount)
    }

    @Test
    fun `paginateAsync serializes all requests on one dedicated thread and closes cleanly without leaking threads`() = runTest {
        val paginationDispatcher = createPaginationDispatcher("inktrail-paginator-unit-test")
        val observedThreadIds = Collections.synchronizedSet(linkedSetOf<Long>())
        val observedThreadNames = Collections.synchronizedSet(linkedSetOf<String>())
        val activeCalls = AtomicInteger(0)
        val maxConcurrentCalls = AtomicInteger(0)

        try {
            val useCase = LoadChapterPagesUseCase(
                bookRepository = mockk(relaxed = true),
                textCleaner = TextCleaner(),
                paginator = Paginator(),
                defaultDispatcher = UnconfinedTestDispatcher(testScheduler),
                paginationDispatcher = paginationDispatcher
            )

            val sharedCallback = MeasureCallback { text, start ->
                val active = activeCalls.incrementAndGet()
                maxConcurrentCalls.accumulateAndGet(active, ::maxOf)
                try {
                    val t = Thread.currentThread()
                    @Suppress("DEPRECATION")
                    observedThreadIds += t.id
                    observedThreadNames += t.name
                    Thread.sleep(2L)
                    minOf(text.length, start + 25)
                } finally {
                    activeCalls.decrementAndGet()
                }
            }

            val jobs = (1..6).map { idx ->
                async {
                    useCase.paginateAsync("第${idx}章".repeat(40), 0, sharedCallback)
                }
            }
            val results = jobs.awaitAll()

            assertEquals(6, results.size)
            assertEquals("Multiple requests must never invoke MeasureCallback concurrently", 1, maxConcurrentCalls.get())
            assertEquals("All requests must run on one fixed thread ID", 1, observedThreadIds.size)
            assertTrue(observedThreadNames.all { it.startsWith("inktrail-paginator-unit-test") })
        } finally {
            paginationDispatcher.close()
        }

        val executor = paginationDispatcher.executor as ExecutorService
        assertTrue(executor.isShutdown)
        assertTrue("Executor must terminate cleanly without lingering tasks", executor.awaitTermination(2, TimeUnit.SECONDS))
    }
}
