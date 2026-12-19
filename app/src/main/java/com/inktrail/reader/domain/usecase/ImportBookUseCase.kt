package com.inktrail.reader.domain.usecase

import com.inktrail.reader.data.local.storage.BookFileStorage
import com.inktrail.reader.data.local.storage.CopiedBookFile
import com.inktrail.reader.data.local.storage.EmptyBookException
import com.inktrail.reader.di.IoDispatcher
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.BookFormat as DomainBookFormat
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.ImportProgress
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.encoding.CharsetDetectionResult
import com.inktrail.reader.engine.encoding.CharsetDetector
import com.inktrail.reader.engine.importer.BookFormat
import com.inktrail.reader.engine.importer.BookFormatDetector
import com.inktrail.reader.engine.importer.EpubExtractor
import com.inktrail.reader.engine.importer.MobiExtractor
import com.inktrail.reader.engine.importer.RichTextChunk
import com.inktrail.reader.engine.splitter.ChapterSplitter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

/**
 * Orchestrates the local book import pipeline.
 *
 * Plain TXT keeps the original fast path: copy to private storage, detect encoding, streaming
 * byte-offset chapter index.
 *
 * EPUB / MOBI are *flattened* first: the container is parsed by [EpubExtractor] / [MobiExtractor]
 * into ordered plain-text chapters (images extracted alongside as block placeholders), then the
 * normalized text is written back to disk and fed through the exact same byte-offset pipeline.
 * This keeps pagination, anchors, highlights and the LRU cache unchanged for all formats.
 */
class ImportBookUseCase @Inject constructor(
    private val bookFileStorage: BookFileStorage,
    private val bookRepository: BookRepository,
    private val charsetDetector: CharsetDetector,
    private val chapterSplitter: ChapterSplitter,
    private val epubExtractor: EpubExtractor,
    private val mobiExtractor: MobiExtractor,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    operator fun invoke(sourceUri: String): Flow<ImportProgress> = channelFlow {
        val bookId = UUID.randomUUID().toString()
        var copiedFile: CopiedBookFile? = null
        var normalizedTextFile: File? = null
        var extractedCoverPath: String? = null
        var hasInlineImages = false
        var committed = false
        var lastReportedBytes = -COPY_PROGRESS_STEP_BYTES

        try {
            send(ImportProgress.Copying(bytesCopied = 0L, totalBytes = null))
            val copied = bookFileStorage.copyFromUri(
                uriString = sourceUri,
                bookId = bookId
            ) { bytesCopied, totalBytes ->
                if (bytesCopied - lastReportedBytes >= COPY_PROGRESS_STEP_BYTES ||
                    (totalBytes != null && bytesCopied >= totalBytes)
                ) {
                    lastReportedBytes = bytesCopied
                    trySend(ImportProgress.Copying(bytesCopied, totalBytes))
                }
            }
            copiedFile = copied

            val format = BookFormatDetector.detect(File(copied.filePath), copied.filePath)
            send(ImportProgress.DetectingEncoding)

            val readingFilePath: String = when (format) {
                BookFormat.TXT -> copied.filePath
                BookFormat.EPUB, BookFormat.MOBI -> {
                    ensureActive()

                    val normalizedFile = bookFileStorage.normalizedTextFile(bookId)
                    normalizedTextFile = normalizedFile
                    val imagesDir = bookFileStorage.imagesDir(bookId)
                    val extracted = normalizedFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                        var first = true
                        val emit: (RichTextChunk) -> Unit = { chunk ->
                            ensureActive()
                            chunk.title?.trim()?.let { heading ->
                                if (!first) writer.append("\n\n")
                                first = false
                                if (heading.isNotEmpty() && !heading.looksLikeTocEntry() &&
                                    chunk.text.lineSequence().first().trim() != heading
                                ) writer.append(heading).append("\n\n")
                            }
                            writer.append(chunk.text)
                        }
                        val source = File(copied.filePath)
                        val result = when (format) {
                            BookFormat.EPUB -> epubExtractor.extract(source, imagesDir, emit)
                            else -> mobiExtractor.extract(source, imagesDir, emit)
                        }
                        writer.append('\n')
                        result
                    }
                    hasInlineImages = extracted.images.isNotEmpty()
                    extractedCoverPath = extracted.coverImageFile?.let { coverFile ->
                        runCatching { bookFileStorage.saveCoverImageFromFile(bookId, coverFile) }.getOrNull()
                    }
                    if (!hasInlineImages) bookFileStorage.deleteImagesDir(bookId)
                    normalizedFile.absolutePath
                }
            }

            ensureActive()
            // Flattened output is always UTF-8, even if the first sample is entirely ASCII.
            val detection = if (format == BookFormat.TXT) {
                bookFileStorage.openInputStream(readingFilePath).use { charsetDetector.detect(it) }
            } else {
                CharsetDetectionResult("UTF-8", hasBom = false, bomLength = 0, isCertain = true)
            }

            ensureActive()
            send(ImportProgress.IndexingChapters)
            val slices = bookFileStorage.openInputStream(readingFilePath).use { stream ->
                chapterSplitter.split(
                    inputStream = stream,
                    charsetName = detection.charsetName,
                    bomLength = detection.bomLength
                )
            }
            if (slices.isEmpty()) {
                throw EmptyBookException("文本文件为空或不包含有效章节内容")
            }

            ensureActive()
            send(ImportProgress.SavingToDatabase)
            val now = System.currentTimeMillis()
            val book = Book(
                id = bookId,
                title = copied.title,
                filePath = readingFilePath,
                fileSizeBytes = File(readingFilePath).length(),
                charsetName = detection.charsetName,
                totalChapters = slices.size,
                currentChapterIndex = 0,
                currentCharOffset = 0,
                lastReadAt = now,
                createdAt = now,
                coverPath = extractedCoverPath,
                format = when (format) {
                    BookFormat.EPUB -> DomainBookFormat.EPUB
                    BookFormat.MOBI -> DomainBookFormat.MOBI
                    BookFormat.TXT -> DomainBookFormat.TXT
                },
                hasInlineImages = hasInlineImages,
                coordSpace = TextCoordSpace.SOURCE_TEXT
            )
            val chapters = slices.map { slice ->
                Chapter(
                    bookId = bookId,
                    chapterIndex = slice.chapterIndex,
                    title = slice.title,
                    startByteOffset = slice.startByteOffset,
                    endByteOffset = slice.endByteOffset
                )
            }
            // Once Room commits, cancellation must never delete files owned by that row.
            ensureActive()
            withContext(NonCancellable) {
                bookRepository.saveImportedBook(book, chapters)
                committed = true
            }
            send(ImportProgress.Completed(book))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            send(ImportProgress.Failed(t.message ?: "导入书籍失败，请确认文件格式或存储权限", t))
        } finally {
            if (!committed || normalizedTextFile != null) {
                copiedFile?.let { runCatching { bookFileStorage.deleteBookFile(it.filePath) } }
            }
            if (!committed) {
                extractedCoverPath?.let { runCatching { bookFileStorage.deleteCoverFile(it) } }
                normalizedTextFile?.let {
                    runCatching { bookFileStorage.deleteBookFile(it.absolutePath) }
                    runCatching { bookFileStorage.deleteImagesDir(bookId) }
                }
            }
        }
    }.flowOn(ioDispatcher)

    private fun String.looksLikeTocEntry(): Boolean {
        val lowered = lowercase()
        return lowered == "目录" || lowered == "contents" || lowered == "table of contents" ||
            lowered == "cover" || lowered == "封面"
    }

    companion object {
        private const val COPY_PROGRESS_STEP_BYTES = 64 * 1024L
    }
}
