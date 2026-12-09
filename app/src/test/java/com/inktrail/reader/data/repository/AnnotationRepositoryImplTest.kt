package com.inktrail.reader.data.repository

import com.inktrail.reader.data.local.db.AnnotationDao
import com.inktrail.reader.data.local.db.AnnotationEntity
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.engine.annotation.HighlightIntervalManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class AnnotationRepositoryImplTest {

    @Test
    fun `merges overlapping highlights and preserves reconstructed selected text`() = runTest {
        val existing = listOf(
            AnnotationEntity(
                id = 1L,
                bookId = "book1",
                chapterIndex = 0,
                startOffset = 0,
                endOffset = 6,
                selectedText = "春风吹过江南",
                noteContent = "笔记1",
                colorHex = 0xFFFFEB3BL,
                isBookmark = false,
                createdAt = 100L
            )
        )
        val dao = mockk<AnnotationDao>(relaxed = true)
        coEvery {
            dao.getHighlightsForChapterByCoordSpace("book1", 0, TextCoordSpace.LEGACY_DISPLAY.code)
        } returns existing
        val persistedSlot = slot<List<AnnotationEntity>>()
        coEvery {
            dao.replaceChapterHighlightsForCoordSpace(
                "book1",
                0,
                TextCoordSpace.LEGACY_DISPLAY.code,
                capture(persistedSlot)
            )
        } just runs

        val repo = AnnotationRepositoryImpl(
            annotationDao = dao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        repo.addOrMergeHighlight(
            bookId = "book1",
            chapterIndex = 0,
            startOffset = 4,
            endOffset = 10,
            selectedText = "江南烟雨画舫",
            colorHex = 0xFFFFEB3BL,
            noteContent = null
        )

        assertEquals(1, persistedSlot.captured.size)
        val merged = persistedSlot.captured.single()
        assertEquals(0, merged.startOffset)
        assertEquals(10, merged.endOffset)
        assertEquals("春风吹过江南烟雨画舫", merged.selectedText)
        assertEquals("笔记1", merged.noteContent)
    }

    @Test
    fun `erasing middle span splits entity and slices selected text`() = runTest {
        val existing = listOf(
            AnnotationEntity(
                id = 7L,
                bookId = "book1",
                chapterIndex = 2,
                startOffset = 0,
                endOffset = 10,
                selectedText = "0123456789",
                noteContent = "保留笔记",
                colorHex = 0xFF81C784L,
                isBookmark = false,
                createdAt = 200L
            )
        )
        val dao = mockk<AnnotationDao>(relaxed = true)
        coEvery {
            dao.getHighlightsForChapterByCoordSpace("book1", 2, TextCoordSpace.LEGACY_DISPLAY.code)
        } returns existing
        val persistedSlot = slot<List<AnnotationEntity>>()
        coEvery {
            dao.replaceChapterHighlightsForCoordSpace(
                "book1",
                2,
                TextCoordSpace.LEGACY_DISPLAY.code,
                capture(persistedSlot)
            )
        } just runs

        val repo = AnnotationRepositoryImpl(
            annotationDao = dao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        repo.eraseHighlightRange("book1", 2, eraseStart = 3, eraseEnd = 7)

        assertEquals(2, persistedSlot.captured.size)
        assertEquals("012", persistedSlot.captured[0].selectedText)
        assertEquals("789", persistedSlot.captured[1].selectedText)
    }

    @Test
    fun `toggleBookmark creates when absent and deletes when present`() = runTest {
        val dao = mockk<AnnotationDao>(relaxed = true)
        coEvery { dao.getBookmarkForChapter("book1", 3) } returnsMany listOf(
            null,
            AnnotationEntity(
                id = 99L,
                bookId = "book1",
                chapterIndex = 3,
                startOffset = 42,
                endOffset = 42,
                selectedText = "第四章",
                noteContent = null,
                colorHex = 0xFF3E6899L,
                isBookmark = true,
                createdAt = 500L
            )
        )
        coEvery { dao.insertAnnotation(any()) } returns 99L

        val repo = AnnotationRepositoryImpl(
            annotationDao = dao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val added = repo.toggleBookmark("book1", 3, 42, "第四章")
        assertTrue(added)
        coVerify(exactly = 1) { dao.insertAnnotation(match { it.isBookmark && it.chapterIndex == 3 }) }

        val removed = repo.toggleBookmark("book1", 3, 42, "第四章")
        assertFalse(removed)
        coVerify(exactly = 1) { dao.deleteAnnotationById(99L) }
    }

    @Test
    fun `concurrent addOrMergeHighlight of different colors serializes without losing either highlight`() = runTest {
        val fakeDao = InMemoryAnnotationDao(readDelayMs = 20L)
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        val chapterText = "0123456789abcdefghij"

        val job1 = async {
            repo.addOrMergeHighlight(
                bookId = "b1",
                chapterIndex = 0,
                startOffset = 0,
                endOffset = 6,
                selectedText = chapterText.substring(0, 6),
                colorHex = 0xFFFFE082L
            )
        }
        val job2 = async {
            repo.addOrMergeHighlight(
                bookId = "b1",
                chapterIndex = 0,
                startOffset = 10,
                endOffset = 16,
                selectedText = chapterText.substring(10, 16),
                colorHex = 0xFFA5D6A7L
            )
        }
        awaitAll(job1, job2)

        val persisted = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(2, persisted.size)
        assertEquals(0 to 6, persisted[0].startOffset to persisted[0].endOffset)
        assertEquals(10 to 16, persisted[1].startOffset to persisted[1].endOffset)
        persisted.forEach { entity ->
            assertEquals(entity.endOffset - entity.startOffset, entity.selectedText.length)
        }
    }

    @Test
    fun `concurrent add and erase on same chapter do not overwrite each other`() = runTest {
        val chapterText = "ABCDEFGHIJKLMNOPQRST"
        val fakeDao = InMemoryAnnotationDao(readDelayMs = 15L)
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        repo.addOrMergeHighlight("b1", 0, 0, 12, chapterText.substring(0, 12), 0xFFFFE082L)

        val eraseJob = async {
            repo.eraseHighlightRange("b1", 0, eraseStart = 4, eraseEnd = 8)
        }
        val addJob = async {
            repo.addOrMergeHighlight("b1", 0, 12, 18, chapterText.substring(12, 18), 0xFFFFE082L)
        }
        awaitAll(eraseJob, addJob)

        val persisted = fakeDao.getHighlightsForChapter("b1", 0)
        // [0, 4) remains, [8, 12) merged with [12, 18) into [8, 18)
        assertEquals(2, persisted.size)
        assertEquals(0 to 4, persisted[0].startOffset to persisted[0].endOffset)
        assertEquals("ABCD", persisted[0].selectedText)
        assertEquals(8 to 18, persisted[1].startOffset to persisted[1].endOffset)
        assertEquals("IJKLMNOPQR", persisted[1].selectedText)
        persisted.forEach { entity ->
            assertEquals(entity.endOffset - entity.startOffset, entity.selectedText.length)
        }
    }

    @Test
    fun `writes across different chapters do not block each other`() = runTest {
        val ch0Entered = CompletableDeferred<Unit>()
        val releaseCh0 = CompletableDeferred<Unit>()
        val fakeDao = object : InMemoryAnnotationDao() {
            override suspend fun getHighlightsForChapterByCoordSpace(
                bookId: String,
                chapterIndex: Int,
                coordSpace: Int
            ): List<AnnotationEntity> {
                if (chapterIndex == 0) {
                    ch0Entered.complete(Unit)
                    releaseCh0.await()
                }
                return super.getHighlightsForChapterByCoordSpace(bookId, chapterIndex, coordSpace)
            }
        }
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        val ch0Job = async {
            repo.addOrMergeHighlight("b1", 0, 0, 5, "01234", 0xFFFFE082L)
        }
        ch0Entered.await()

        // Chapter 1 write must finish without waiting for Chapter 0's lock to release
        repo.addOrMergeHighlight("b1", 1, 0, 5, "abcde", 0xFFA5D6A7L)
        assertEquals(1, fakeDao.getHighlightsForChapter("b1", 1).size)

        releaseCh0.complete(Unit)
        ch0Job.await()
        assertEquals(1, fakeDao.getHighlightsForChapter("b1", 0).size)
    }

    @Test
    fun `preserves selectedText length invariant across newlines, adjacent merge, erase and re-add`() = runTest {
        val chapterText = "\n第一段内容\n\n第二段结束 \n"
        val fakeDao = InMemoryAnnotationDao()
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        // Span with leading & trailing newlines across paragraphs
        repo.addOrMergeHighlight("b1", 0, 0, 10, chapterText.substring(0, 10), 0xFFFFE082L)
        // Adjacent same-color span with trailing newline and space
        repo.addOrMergeHighlight("b1", 0, 10, chapterText.length, chapterText.substring(10), 0xFFFFE082L)

        var persisted = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(1, persisted.size)
        assertEquals(chapterText, persisted[0].selectedText)
        assertEquals(chapterText.length, persisted[0].endOffset - persisted[0].startOffset)

        // Erase middle [4, 9) -> leaves [0, 4) with leading '\n' and [9, len) with trailing ' \n'
        repo.eraseHighlightRange("b1", 0, eraseStart = 4, eraseEnd = 9)
        persisted = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(2, persisted.size)
        assertEquals(chapterText.substring(0, 4), persisted[0].selectedText)
        assertEquals(chapterText.substring(9), persisted[1].selectedText)
        persisted.forEach { entity ->
            assertEquals(entity.endOffset - entity.startOffset, entity.selectedText.length)
        }

        // Re-add erased gap [4, 9) with same color -> reconstructs exact full string
        repo.addOrMergeHighlight("b1", 0, 4, 9, chapterText.substring(4, 9), 0xFFFFE082L)
        persisted = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(1, persisted.size)
        assertEquals(chapterText, persisted[0].selectedText)
        assertEquals(persisted[0].endOffset - persisted[0].startOffset, persisted[0].selectedText.length)
    }

    @Test
    fun `mixed coordSpace isolation - SOURCE_TEXT add and erase never alter overlapping LEGACY_DISPLAY highlights`() = runTest {
        val fakeDao = InMemoryAnnotationDao()
        // Pre-existing legacy highlight at [0, 10)
        fakeDao.insertAnnotation(
            AnnotationEntity(
                id = 10L,
                bookId = "b1",
                chapterIndex = 0,
                startOffset = 0,
                endOffset = 10,
                selectedText = "旧清洗坐标系高亮片段",
                noteContent = "旧笔记",
                colorHex = 0xFFFFE082L,
                isBookmark = false,
                createdAt = 100L,
                coordSpace = TextCoordSpace.LEGACY_DISPLAY.code
            )
        )
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        // Add overlapping same-color SOURCE_TEXT highlight at [2, 12)
        repo.addOrMergeHighlight(
            bookId = "b1",
            chapterIndex = 0,
            startOffset = 2,
            endOffset = 12,
            selectedText = "新原文坐标系片段",
            colorHex = 0xFFFFE082L,
            noteContent = "新笔记",
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )

        val allAfterAdd = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(2, allAfterAdd.size)
        val legacy = allAfterAdd.single { it.coordSpace == TextCoordSpace.LEGACY_DISPLAY.code }
        val source = allAfterAdd.single { it.coordSpace == TextCoordSpace.SOURCE_TEXT.code }
        // Legacy record must remain byte-for-byte untouched
        assertEquals(10L, legacy.id)
        assertEquals(0 to 10, legacy.startOffset to legacy.endOffset)
        assertEquals("旧清洗坐标系高亮片段", legacy.selectedText)
        assertEquals("旧笔记", legacy.noteContent)
        // Source record stored independently
        assertEquals(2 to 12, source.startOffset to source.endOffset)
        assertEquals("新原文坐标系片段", source.selectedText)

        // Erase SOURCE_TEXT across [0, 20) -> must remove only SOURCE_TEXT, never touch LEGACY_DISPLAY
        repo.eraseHighlightRange(
            bookId = "b1",
            chapterIndex = 0,
            eraseStart = 0,
            eraseEnd = 20,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )

        val allAfterErase = fakeDao.getHighlightsForChapter("b1", 0)
        assertEquals(1, allAfterErase.size)
        assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, allAfterErase.single().coordSpace)
        assertEquals("旧清洗坐标系高亮片段", allAfterErase.single().selectedText)
    }

    @Test
    fun `mixed coordSpace isolation - LEGACY_DISPLAY erase never alters SOURCE_TEXT highlights`() = runTest {
        val fakeDao = InMemoryAnnotationDao()
        fakeDao.insertAnnotation(
            AnnotationEntity(
                id = 20L,
                bookId = "b1",
                chapterIndex = 1,
                startOffset = 5,
                endOffset = 15,
                selectedText = "原文坐标高亮",
                noteContent = null,
                colorHex = 0xFFA5D6A7L,
                isBookmark = false,
                createdAt = 200L,
                coordSpace = TextCoordSpace.SOURCE_TEXT.code
            )
        )
        fakeDao.insertAnnotation(
            AnnotationEntity(
                id = 21L,
                bookId = "b1",
                chapterIndex = 1,
                startOffset = 5,
                endOffset = 15,
                selectedText = "0123456789",
                noteContent = null,
                colorHex = 0xFFA5D6A7L,
                isBookmark = false,
                createdAt = 201L,
                coordSpace = TextCoordSpace.LEGACY_DISPLAY.code
            )
        )
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        repo.eraseHighlightRange(
            bookId = "b1",
            chapterIndex = 1,
            eraseStart = 0,
            eraseEnd = 20,
            coordSpace = TextCoordSpace.LEGACY_DISPLAY
        )

        val remaining = fakeDao.getHighlightsForChapter("b1", 1)
        assertEquals(1, remaining.size)
        assertEquals(20L, remaining.single().id)
        assertEquals(TextCoordSpace.SOURCE_TEXT.code, remaining.single().coordSpace)
        assertEquals("原文坐标高亮", remaining.single().selectedText)
    }

    @Test
    fun `SOURCE_TEXT merge and erase with chapterSourceText slices exact raw text despite display length difference`() = runTest {
        // Raw text has CRLF and spaces: length = 15 ("我用\r\nKotlin  写代码")
        val rawText = "我用\r\nKotlin  写代码"
        val fakeDao = InMemoryAnnotationDao()
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        // Caller passes cleaned display excerpt whose length != endOffset - startOffset
        repo.addOrMergeHighlight(
            bookId = "b1",
            chapterIndex = 0,
            startOffset = 0,
            endOffset = 10,
            selectedText = "我用 Kotlin", // length 9 != 10
            colorHex = 0xFFFFE082L,
            coordSpace = TextCoordSpace.SOURCE_TEXT,
            chapterSourceText = rawText
        )
        repo.addOrMergeHighlight(
            bookId = "b1",
            chapterIndex = 0,
            startOffset = 4,
            endOffset = rawText.length,
            selectedText = "Kotlin 写代码", // length 10 != 11
            colorHex = 0xFFFFE082L,
            coordSpace = TextCoordSpace.SOURCE_TEXT,
            chapterSourceText = rawText
        )

        val merged = fakeDao.getHighlightsForChapterByCoordSpace("b1", 0, TextCoordSpace.SOURCE_TEXT.code)
        assertEquals(1, merged.size)
        assertEquals(0 to rawText.length, merged[0].startOffset to merged[0].endOffset)
        assertEquals(rawText, merged[0].selectedText)

        // Erase middle [2, 10) ("\r\nKotlin") -> slices exact raw prefix and suffix
        repo.eraseHighlightRange(
            bookId = "b1",
            chapterIndex = 0,
            eraseStart = 2,
            eraseEnd = 10,
            coordSpace = TextCoordSpace.SOURCE_TEXT,
            chapterSourceText = rawText
        )
        val split = fakeDao.getHighlightsForChapterByCoordSpace("b1", 0, TextCoordSpace.SOURCE_TEXT.code)
        assertEquals(2, split.size)
        assertEquals(0 to 2, split[0].startOffset to split[0].endOffset)
        assertEquals("我用", split[0].selectedText)
        assertEquals(10 to rawText.length, split[1].startOffset to split[1].endOffset)
        assertEquals("  写代码", split[1].selectedText)
    }

    @Test
    fun `SOURCE_TEXT merge and erase without chapterSourceText does not assume length equality or pad spaces`() = runTest {
        val fakeDao = InMemoryAnnotationDao()
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        // Span length is 20, display excerpt length is 4 (e.g. raw span had many spaces/newlines)
        repo.addOrMergeHighlight(
            bookId = "b1",
            chapterIndex = 0,
            startOffset = 0,
            endOffset = 20,
            selectedText = "前段摘录",
            colorHex = 0xFFFFE082L,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )
        // Adjacent merge without chapterSourceText: span becomes [0, 35)
        repo.addOrMergeHighlight(
            bookId = "b1",
            chapterIndex = 0,
            startOffset = 20,
            endOffset = 35,
            selectedText = "后段摘录",
            colorHex = 0xFFFFE082L,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )

        val merged = fakeDao.getHighlightsForChapterByCoordSpace("b1", 0, TextCoordSpace.SOURCE_TEXT.code)
        assertEquals(1, merged.size)
        assertEquals(0 to 35, merged[0].startOffset to merged[0].endOffset)
        assertEquals("前段摘录 后段摘录", merged[0].selectedText)
        assertFalse("Must not pad to 35 chars", merged[0].selectedText.length == 35)

        // Erase middle [10, 25) without chapterSourceText: split pieces keep parent excerpt intact without crashing
        repo.eraseHighlightRange(
            bookId = "b1",
            chapterIndex = 0,
            eraseStart = 10,
            eraseEnd = 25,
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )
        val split = fakeDao.getHighlightsForChapterByCoordSpace("b1", 0, TextCoordSpace.SOURCE_TEXT.code)
        assertEquals(2, split.size)
        assertEquals(0 to 10, split[0].startOffset to split[0].endOffset)
        assertEquals("前段摘录 后段摘录", split[0].selectedText)
        assertEquals(25 to 35, split[1].startOffset to split[1].endOffset)
        assertEquals("前段摘录 后段摘录", split[1].selectedText)
    }

    @Test
    fun `toggleBookmark records explicit coordSpace`() = runTest {
        val fakeDao = InMemoryAnnotationDao()
        val repo = AnnotationRepositoryImpl(
            annotationDao = fakeDao,
            intervalManager = HighlightIntervalManager(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val added = repo.toggleBookmark(
            bookId = "b1",
            chapterIndex = 2,
            charOffset = 128,
            previewText = "书签预览文本",
            coordSpace = TextCoordSpace.SOURCE_TEXT
        )
        assertTrue(added)
        val saved = fakeDao.getBookmarkForChapter("b1", 2)!!
        assertEquals(128, saved.startOffset)
        assertEquals(128, saved.endOffset)
        assertEquals("书签预览文本", saved.selectedText)
        assertEquals(TextCoordSpace.SOURCE_TEXT.code, saved.coordSpace)
    }

    private open class InMemoryAnnotationDao(
        private val readDelayMs: Long = 0L
    ) : AnnotationDao {
        private val idSeq = AtomicLong(1L)
        private val rows = mutableListOf<AnnotationEntity>()

        override fun observeAnnotationsForBook(bookId: String): Flow<List<AnnotationEntity>> = flowOf(emptyList())
        override fun observeHighlightsForChapter(bookId: String, chapterIndex: Int): Flow<List<AnnotationEntity>> = flowOf(emptyList())
        override fun observeBookmarksForBook(bookId: String): Flow<List<AnnotationEntity>> = flowOf(emptyList())

        override suspend fun getHighlightsForChapter(bookId: String, chapterIndex: Int): List<AnnotationEntity> {
            if (readDelayMs > 0L) delay(readDelayMs)
            return rows.filter { it.bookId == bookId && it.chapterIndex == chapterIndex && !it.isBookmark }
                .sortedBy { it.startOffset }
        }

        override suspend fun getHighlightsForChapterByCoordSpace(
            bookId: String,
            chapterIndex: Int,
            coordSpace: Int
        ): List<AnnotationEntity> {
            if (readDelayMs > 0L) delay(readDelayMs)
            return rows.filter {
                it.bookId == bookId &&
                    it.chapterIndex == chapterIndex &&
                    !it.isBookmark &&
                    it.coordSpace == coordSpace
            }.sortedBy { it.startOffset }
        }

        override suspend fun getBookmarkForChapter(bookId: String, chapterIndex: Int): AnnotationEntity? =
            rows.firstOrNull { it.bookId == bookId && it.chapterIndex == chapterIndex && it.isBookmark }

        override suspend fun insertAnnotation(annotation: AnnotationEntity): Long {
            val assignedId = if (annotation.id == 0L) idSeq.getAndIncrement() else annotation.id
            rows.removeAll { it.id == assignedId }
            rows += annotation.copy(id = assignedId)
            return assignedId
        }

        override suspend fun insertAnnotations(annotations: List<AnnotationEntity>) {
            annotations.forEach { insertAnnotation(it) }
        }

        override suspend fun updateNoteContent(id: Long, noteContent: String?) {
            val idx = rows.indexOfFirst { it.id == id }
            if (idx >= 0) rows[idx] = rows[idx].copy(noteContent = noteContent)
        }

        override suspend fun deleteAnnotationById(id: Long) {
            rows.removeAll { it.id == id }
        }

        override suspend fun deleteHighlightsForChapter(bookId: String, chapterIndex: Int) {
            rows.removeAll { it.bookId == bookId && it.chapterIndex == chapterIndex && !it.isBookmark }
        }

        override suspend fun deleteHighlightsForChapterByCoordSpace(
            bookId: String,
            chapterIndex: Int,
            coordSpace: Int
        ) {
            rows.removeAll {
                it.bookId == bookId &&
                    it.chapterIndex == chapterIndex &&
                    !it.isBookmark &&
                    it.coordSpace == coordSpace
            }
        }

        override suspend fun replaceChapterHighlights(
            bookId: String,
            chapterIndex: Int,
            highlights: List<AnnotationEntity>
        ) {
            deleteHighlightsForChapter(bookId, chapterIndex)
            insertAnnotations(highlights)
        }

        override suspend fun replaceChapterHighlightsForCoordSpace(
            bookId: String,
            chapterIndex: Int,
            coordSpace: Int,
            highlights: List<AnnotationEntity>
        ) {
            deleteHighlightsForChapterByCoordSpace(bookId, chapterIndex, coordSpace)
            insertAnnotations(highlights)
        }
    }
}
