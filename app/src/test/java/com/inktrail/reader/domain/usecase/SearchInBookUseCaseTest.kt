package com.inktrail.reader.domain.usecase

import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.cleaner.TextOffsetMapping
import com.inktrail.reader.engine.search.BookSearchEngine
import com.inktrail.reader.engine.search.ReadingAnchor
import com.inktrail.reader.engine.search.SearchHitCoordSpace
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchInBookUseCaseTest {

    @Test
    fun `streams search with text cleaner alignment and skips future chapters in spoiler free mode`() = runTest {
        val book = Book(
            id = "b1",
            title = "测试",
            filePath = "/tmp/b1.txt",
            fileSizeBytes = 1000L,
            charsetName = "UTF-8",
            totalChapters = 3,
            currentChapterIndex = 1,
            currentCharOffset = 20,
            lastReadAt = 0L,
            createdAt = 0L
        )
        val ch0 = Chapter(1L, "b1", 0, "第一章", 0L, 100L)
        val ch1 = Chapter(2L, "b1", 1, "第二章", 100L, 200L)
        val ch2 = Chapter(3L, "b1", 2, "第三章", 200L, 300L)

        // Note hard line break inside "墨辙\n密钥" -> TextCleaner joins it into "墨辙密钥"
        val raw0 = "发现墨辙\n密钥。"
        val raw1 = "再次看到墨辙密钥，后面还有墨辙密钥。"
        val raw2 = "第三章最终墨辙密钥。"

        val repo = mockk<BookRepository>()
        coEvery { repo.getChapters("b1") } returns listOf(ch0, ch1, ch2)
        coEvery { repo.readChapterRawText(book, ch0) } returns raw0
        coEvery { repo.readChapterRawText(book, ch1) } returns raw1
        coEvery { repo.readChapterRawText(book, ch2) } returns raw2

        val useCase = SearchInBookUseCase(
            bookRepository = repo,
            textCleaner = TextCleaner(),
            searchEngine = BookSearchEngine(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val cleaned1 = TextCleaner().clean(raw1, TextCleanerOptions())
        val firstMatchEndInCh1 = cleaned1.indexOf("墨辙密钥") + 4
        val anchor = ReadingAnchor(chapterIndex = 1, charOffset = firstMatchEndInCh1)

        val spoilerFreeHits = useCase(
            book = book,
            query = "墨辙密钥",
            anchor = anchor,
            spoilerFreeMode = true,
            cleanerOptions = TextCleanerOptions()
        )

        assertEquals(2, spoilerFreeHits.size)
        assertEquals(0, spoilerFreeHits[0].chapterIndex)
        assertEquals(SearchHitCoordSpace.SOURCE_TEXT, spoilerFreeHits[0].coordSpace)
        // "发现墨辙\n密钥。" -> SourceText span for "墨辙\n密钥" is [2, 7), NOT DisplayText [2, 6)
        assertEquals(2, spoilerFreeHits[0].matchStartOffset)
        assertEquals(7, spoilerFreeHits[0].matchEndOffset)
        assertEquals("墨辙\n密钥", raw0.substring(spoilerFreeHits[0].matchStartOffset, spoilerFreeHits[0].matchEndOffset))

        assertEquals(1, spoilerFreeHits[1].chapterIndex)
        assertEquals(SearchHitCoordSpace.SOURCE_TEXT, spoilerFreeHits[1].coordSpace)
        // Chapter 2 must never be read from disk when spoiler-free mode is active
        coVerify(exactly = 0) { repo.readChapterRawText(book, ch2) }

        val fullHits = useCase(
            book = book,
            query = "墨辙密钥",
            anchor = anchor,
            spoilerFreeMode = false,
            cleanerOptions = TextCleanerOptions()
        )
        assertEquals(4, fullHits.size)
        assertTrue(fullHits.all { it.coordSpace == SearchHitCoordSpace.SOURCE_TEXT })
    }

    @Test
    fun `maps dirty chapter hits to SourceText, enforces SourceText spoiler anchor, and skips synthetic-only hits`() = runTest {
        val raw = "\uFEFF  前言   \r\n\r\n\r\n  我用Kotlin查找密钥，后面还有密钥。"
        val ch0 = Chapter(1L, "b2", 0, "第一章", 0L, 200L)
        val book = Book("b2", "测试2", "/tmp/b2.txt", 200L, "UTF-8", 1, 0, 0, 0L, 0L)

        val repo = mockk<BookRepository>()
        coEvery { repo.getChapters("b2") } returns listOf(ch0)
        coEvery { repo.readChapterRawText(book, ch0) } returns raw

        val useCase = SearchInBookUseCase(
            bookRepository = repo,
            textCleaner = TextCleaner(),
            searchEngine = BookSearchEngine(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )
        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = true,
            addCjkSpacing = true,
            normalizeParagraphIndent = true
        )

        val firstRawStart = raw.indexOf("密钥")
        val firstRawEnd = firstRawStart + 2
        // Anchor is in SourceText right after the first "密钥"
        val anchor = ReadingAnchor(chapterIndex = 0, charOffset = firstRawEnd)

        val hits = useCase(
            book = book,
            query = "密钥",
            anchor = anchor,
            spoilerFreeMode = true,
            cleanerOptions = opts
        )
        assertEquals(1, hits.size)
        assertEquals(SearchHitCoordSpace.SOURCE_TEXT, hits[0].coordSpace)
        assertEquals(firstRawStart, hits[0].matchStartOffset)
        assertEquals(firstRawEnd, hits[0].matchEndOffset)

        // Searching strictly synthetic CJK-Latin space on "我用Kotlin" returns empty (no bogus empty SourceText hit)
        val synRaw = "我用Kotlin"
        val synCleaned = TextCleaner().cleanWithMapping(synRaw, TextCleanerOptions(addCjkSpacing = true))
        val synHits = BookSearchEngine().searchInChapter(
            chapterIndex = 0,
            chapterTitle = "第一章",
            chapterText = synCleaned.text,
            query = " ",
            offsetMapping = synCleaned.mapping
        )
        assertTrue(synHits.isEmpty())

        // Mismatched offsetMapping length fails fast instead of silently clamping
        assertThrows(IllegalArgumentException::class.java) {
            BookSearchEngine().searchInChapter(
                chapterIndex = 0,
                chapterTitle = "第一章",
                chapterText = "abc",
                query = "a",
                offsetMapping = TextOffsetMapping.identity("abcd")
            )
        }
    }

    @Test
    fun `two-stage fast path skips cleanWithMapping on non-matching chapters and preserves case-insensitive, hard-wrap, and maxResults semantics`() = runTest {
        val ch0 = Chapter(1L, "b3", 0, "第一章 无命中", 0L, 100L)
        val ch1 = Chapter(2L, "b3", 1, "第二章 大小写与硬换行", 100L, 200L)
        val ch2 = Chapter(3L, "b3", 2, "第三章 无命中", 200L, 300L)
        val ch3 = Chapter(4L, "b3", 3, "第四章 超出上限", 300L, 400L)
        val book = Book("b3", "快路径测试", "/tmp/b3.txt", 400L, "UTF-8", 4, 3, 100, 0L, 0L)

        val raw0 = "\uFEFF  这一章完全没有任何关键词。   \r\n\r\n\r\n  继续普通叙述。"
        val raw1 = "\uFEFF  第一处我用Kot\r\nlin写程序，第二处是KOTLIN和kotlin。"
        val raw2 = "  第三章同样没有目标词。\r\n"
        val raw3 = "  第四章也有Kotlin，但应被maxResults截断。"

        val opts = TextCleanerOptions(
            enabled = true,
            mergeBlankLines = true,
            fixHardLineBreaks = true,
            addCjkSpacing = true,
            normalizeParagraphIndent = true
        )

        val cleanerSpy = spyk(TextCleaner())
        // Verify clean() and cleanWithMapping().text consistency on every sample
        for (raw in listOf(raw0, raw1, raw2, raw3)) {
            assertEquals(cleanerSpy.clean(raw, opts), cleanerSpy.cleanWithMapping(raw, opts).text)
        }

        val repo = mockk<BookRepository>()
        coEvery { repo.getChapters("b3") } returns listOf(ch0, ch1, ch2, ch3)
        coEvery { repo.readChapterRawText(book, ch0) } returns raw0
        coEvery { repo.readChapterRawText(book, ch1) } returns raw1
        coEvery { repo.readChapterRawText(book, ch2) } returns raw2
        coEvery { repo.readChapterRawText(book, ch3) } returns raw3

        val freshSpy = spyk(TextCleaner())
        val useCase = SearchInBookUseCase(
            bookRepository = repo,
            textCleaner = freshSpy,
            searchEngine = BookSearchEngine(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        // Query "kotlin" (case-insensitive) with maxResults = 3:
        // - ch0: no match -> cleanWithMapping NOT called
        // - ch1: 2 matches ("KOTLIN", "kotlin"; "Kot\r\nlin" joins with ASCII space -> "Kot lin" so doesn't match "kotlin")
        //   Let's also test hard-wrapped CJK below; here ch1 yields 2 hits, ch2 no match, ch3 yields 1st hit -> reaches maxResults = 3.
        val hits = useCase(
            book = book,
            query = "kotlin",
            anchor = ReadingAnchor(chapterIndex = 3, charOffset = raw3.length),
            spoilerFreeMode = false,
            cleanerOptions = opts,
            maxResults = 3
        )

        assertEquals(3, hits.size)
        assertEquals(listOf(1, 1, 3), hits.map { it.chapterIndex })
        assertTrue(hits.all { it.coordSpace == SearchHitCoordSpace.SOURCE_TEXT })
        assertEquals("KOTLIN", raw1.substring(hits[0].matchStartOffset, hits[0].matchEndOffset))
        assertEquals("kotlin", raw1.substring(hits[1].matchStartOffset, hits[1].matchEndOffset))
        assertEquals("Kotlin", raw3.substring(hits[2].matchStartOffset, hits[2].matchEndOffset))

        // Non-matching chapters ch0 and ch2 MUST NEVER invoke cleanWithMapping()
        verify(exactly = 0) { freshSpy.cleanWithMapping(raw0, opts) }
        verify(exactly = 0) { freshSpy.cleanWithMapping(raw2, opts) }
        // Matching chapters ch1 and ch3 invoke cleanWithMapping() exactly once each
        verify(exactly = 1) { freshSpy.cleanWithMapping(raw1, opts) }
        verify(exactly = 1) { freshSpy.cleanWithMapping(raw3, opts) }
    }
}
