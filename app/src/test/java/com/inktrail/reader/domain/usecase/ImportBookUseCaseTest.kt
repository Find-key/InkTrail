package com.inktrail.reader.domain.usecase

import com.inktrail.reader.data.local.storage.BookFileStorage
import com.inktrail.reader.data.local.storage.CopiedBookFile
import com.inktrail.reader.data.local.storage.EmptyBookException
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.encoding.CharsetDetector
import com.inktrail.reader.engine.importer.EpubExtractor
import com.inktrail.reader.engine.importer.MobiExtractor
import com.inktrail.reader.engine.splitter.ChapterSplitter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ImportBookUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun stagedEpub(body: String): File {
        val staged = tempFolder.newFile("staged.txt") // Detect the container independently of extension.
        ZipOutputStream(staged.outputStream()).use { zip ->
            fun entry(name: String, contents: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(contents.toByteArray())
                zip.closeEntry()
            }
            entry("META-INF/container.xml", """<rootfile full-path="book.opf"/>""")
            entry("book.opf", """<item id="c" href="c.xhtml"/><itemref idref="c"/>""")
            entry("c.xhtml", body)
            entry("pic.jpg", "image")
        }
        return staged
    }

    private fun richStorage(staged: File, output: File, images: File): BookFileStorage {
        val storage = mockk<BookFileStorage>()
        every { storage.copyFromUri(any(), any(), any()) } returns CopiedBookFile("book", staged.path, staged.length())
        every { storage.normalizedTextFile(any()) } returns output
        every { storage.imagesDir(any()) } returns images
        every { storage.deleteBookFile(any()) } answers { File(firstArg<String>()).delete() }
        every { storage.deleteImagesDir(any()) } answers { images.deleteRecursively() }
        every { storage.openInputStream(output.absolutePath) } answers { output.inputStream() }
        every { storage.saveCoverImageFromFile(any(), any()) } returns "cover.jpg"
        return storage
    }

    @Test
    fun `cancellation during database commit keeps normalized UTF8 text and images but deletes staging`() = runTest {
        val staged = stagedEpub("""<head><title>标题</title></head><body><h1>第一章</h1><p>已读。</p><img src="pic.jpg"/></body>""")
        val output = tempFolder.newFile("normalized.txt")
        val images = tempFolder.newFolder("images")
        val storage = richStorage(staged, output, images)
        val repo = mockk<BookRepository>()
        val committing = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val book = slot<Book>()
        coEvery { repo.saveImportedBook(capture(book), any()) } coAnswers {
            committing.complete(Unit)
            finish.await()
        }
        val useCase = ImportBookUseCase(storage, repo, CharsetDetector(), ChapterSplitter(),
            EpubExtractor(), MobiExtractor(), UnconfinedTestDispatcher(testScheduler))
        val job = launch { useCase("staged.txt").toList() }
        committing.await()
        job.cancel()
        finish.complete(Unit)
        job.join()
        assertEquals("UTF-8", book.captured.charsetName)
        assertTrue(book.captured.hasInlineImages)
        assertEquals(output.absolutePath, book.captured.filePath)
        assertTrue(output.readText().startsWith("第一章\n\n已读。"))
        assertTrue(!staged.exists() && File(images, "pic.jpg").isFile)
        verify(exactly = 0) { storage.deleteCoverFile(any()) }
    }

    @Test
    fun `failed extraction rolls back partial rich text and images before image flag is known`() = runTest {
        val staged = stagedEpub("""<img src="pic.jpg"/>""" + "文".repeat(70000) + "<" + "a".repeat(70000))
        val output = tempFolder.newFile("normalized.txt")
        val images = tempFolder.newFolder("images")
        val storage = richStorage(staged, output, images)
        val useCase = ImportBookUseCase(storage, mockk(), CharsetDetector(), ChapterSplitter(),
            EpubExtractor(), MobiExtractor(), UnconfinedTestDispatcher(testScheduler))
        val failure = useCase("partial.epub").toList().last() as ImportProgress.Failed
        assertEquals("HTML 标签过长", failure.message)
        assertTrue(!staged.exists() && !output.exists() && !images.exists())
    }

    @Test
    fun `emits full progress sequence and persists detected chapters for gbk book`() = runTest {
        val content = "第一章 开篇\n雨夜点灯。\n第二章 远行\n天明出发。"
        val gbkBytes = content.toByteArray(Charset.forName("GBK"))
        val cachedFile = tempFolder.newFile("imported.txt").apply { writeBytes(gbkBytes) }

        val storage = mockk<BookFileStorage>()
        every { storage.copyFromUri(any(), any(), any()) } answers {
            val onProgress = thirdArg<(Long, Long?) -> Unit>()
            onProgress(gbkBytes.size.toLong(), gbkBytes.size.toLong())
            CopiedBookFile(
                title = "测试小说",
                filePath = cachedFile.absolutePath,
                fileSizeBytes = gbkBytes.size.toLong()
            )
        }
        every { storage.openInputStream(cachedFile.absolutePath) } answers {
            cachedFile.inputStream().buffered()
        }
        every { storage.deleteBookFile(any()) } returns true

        val bookSlot = slot<Book>()
        val chaptersSlot = slot<List<Chapter>>()
        val repository = mockk<BookRepository>()
        coEvery { repository.saveImportedBook(capture(bookSlot), capture(chaptersSlot)) } just runs

        val useCase = ImportBookUseCase(
            bookFileStorage = storage,
            bookRepository = repository,
            charsetDetector = CharsetDetector(),
            chapterSplitter = ChapterSplitter(),
            epubExtractor = EpubExtractor(),
            mobiExtractor = MobiExtractor(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val events = useCase("content://docs/test.txt").toList()

        assertTrue(events.any { it is ImportProgress.Copying })
        assertTrue(events.any { it is ImportProgress.DetectingEncoding })
        assertTrue(events.any { it is ImportProgress.IndexingChapters })
        assertTrue(events.any { it is ImportProgress.SavingToDatabase })
        val completed = events.last() as ImportProgress.Completed

        assertEquals("测试小说", completed.book.title)
        assertEquals(2, completed.book.totalChapters)
        assertTrue(completed.book.charsetName == "GB18030" || completed.book.charsetName == "GBK")
        assertEquals(2, chaptersSlot.captured.size)
        assertEquals("第一章 开篇", chaptersSlot.captured[0].title)
        assertEquals("第二章 远行", chaptersSlot.captured[1].title)
        assertEquals(0L, chaptersSlot.captured[0].startByteOffset)
        assertEquals(gbkBytes.size.toLong(), chaptersSlot.captured[1].endByteOffset)
    }

    @Test
    fun `cleans up copied file and emits Failed when storage throws EmptyBookException`() = runTest {
        val storage = mockk<BookFileStorage>()
        every { storage.copyFromUri(any(), any(), any()) } throws EmptyBookException("空文件")
        every { storage.deleteBookFile(any()) } returns true
        val repository = mockk<BookRepository>(relaxed = true)

        val useCase = ImportBookUseCase(
            bookFileStorage = storage,
            bookRepository = repository,
            charsetDetector = CharsetDetector(),
            chapterSplitter = ChapterSplitter(),
            epubExtractor = EpubExtractor(),
            mobiExtractor = MobiExtractor(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val events = useCase("content://docs/empty.txt").toList()

        val last = events.last()
        assertTrue(last is ImportProgress.Failed)
        assertEquals("空文件", (last as ImportProgress.Failed).message)
        coVerify(exactly = 0) { repository.saveImportedBook(any(), any()) }
    }

    @Test
    fun `deletes copied file on failure during indexing`() = runTest {
        val emptyCached = tempFolder.newFile("empty_after_copy.txt")
        val storage = mockk<BookFileStorage>()
        every { storage.copyFromUri(any(), any(), any()) } returns CopiedBookFile(
            title = "坏文件",
            filePath = emptyCached.absolutePath,
            fileSizeBytes = 0L
        )
        every { storage.openInputStream(emptyCached.absolutePath) } answers {
            emptyCached.inputStream()
        }
        every { storage.deleteBookFile(emptyCached.absolutePath) } returns true
        val repository = mockk<BookRepository>(relaxed = true)

        val useCase = ImportBookUseCase(
            bookFileStorage = storage,
            bookRepository = repository,
            charsetDetector = CharsetDetector(),
            chapterSplitter = ChapterSplitter(),
            epubExtractor = EpubExtractor(),
            mobiExtractor = MobiExtractor(),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val events = useCase("content://docs/zero.txt").toList()

        assertTrue(events.last() is ImportProgress.Failed)
        verify(exactly = 1) { storage.deleteBookFile(emptyCached.absolutePath) }
        coVerify(exactly = 0) { repository.saveImportedBook(any(), any()) }
    }
}
