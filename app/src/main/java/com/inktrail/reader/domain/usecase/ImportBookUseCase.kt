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
import com.inktrail.reader.engine.encoding.CharsetDetector
import com.inktrail.reader.engine.importer.BookFormat
import com.inktrail.reader.engine.importer.BookFormatDetector
import com.inktrail.reader.engine.importer.EpubExtractor
import com.inktrail.reader.engine.importer.ExtractedBook
import com.inktrail.reader.engine.importer.MobiExtractor
import com.inktrail.reader.engine.splitter.ChapterSplitter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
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
        var usedImagesDir = false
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
            var title = copied.title

            val readingFilePath: String = when (format) {
                BookFormat.TXT -> copied.filePath
                BookFormat.EPUB, BookFormat.MOBI -> {
                    ensureActive()
                    send(ImportProgress.DetectingEncoding)
                    send(ImportProgress.IndexingChapters)

                    val imagesDir = bookFileStorage.imagesDir(bookId)
                    val extracted: ExtractedBook = when (format) {
                        BookFormat.EPUB -> epubExtractor.extract(File(copied.filePath), imagesDir)
                        else -> mobiExtractor.extract(File(copied.filePath), imagesDir)
                    }
                    usedImagesDir = extracted.images.isNotEmpty()
                    extractedCoverPath = extracted.coverImageFile?.let { coverFile ->
                        runCatching { bookFileStorage.saveCoverImageFromFile(bookId, coverFile) }.getOrNull()
                    }

                    val normalized = buildString {
                        extracted.chapters.forEachIndexed { index, chapter ->
                            if (index > 0) append("\n\n")
                            val heading = chapter.title.trim()
                            if (heading.isNotEmpty() && !heading.looksLikeTocEntry()) {
                                append(heading)
                                append("\n\n")
                            }
                            append(chapter.text.trim())
                            append("\n")
                        }
                    }
                    if (normalized.isBlank()) {
                        throw EmptyBookException("该文件未解析到正文内容")
                    }

                    val normalizedFile = bookFileStorage.writeNormalizedText(bookId, normalized)
                    normalizedTextFile = normalizedFile
                    if (title.isBlank()) title = copied.title
                    normalizedFile.absolutePath
                }
            }

            ensureActive()
            send(ImportProgress.DetectingEncoding)
            val detection = bookFileStorage.openInputStream(readingFilePath).use { stream ->
                charsetDetector.detect(stream)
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
                title = title,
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
                hasInlineImages = usedImagesDir,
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
            bookRepository.saveImportedBook(book, chapters)

            // For rich formats the copied container is only a staging artifact.
            if (format != BookFormat.TXT) {
                bookFileStorage.deleteBookFile(copied.filePath)
            }

            send(ImportProgress.Completed(book))
        } catch (ce: CancellationException) {
            copiedFile?.let { bookFileStorage.deleteBookFile(it.filePath) }
            extractedCoverPath?.let { bookFileStorage.deleteCoverFile(it) }
            cleanedUpRichArtifacts(normalizedTextFile, usedImagesDir, bookId)
            throw ce
        } catch (t: Throwable) {
            copiedFile?.let { bookFileStorage.deleteBookFile(it.filePath) }
            extractedCoverPath?.let { bookFileStorage.deleteCoverFile(it) }
            cleanedUpRichArtifacts(normalizedTextFile, usedImagesDir, bookId)
            send(
                ImportProgress.Failed(
                    message = t.message ?: "导入书籍失败，请确认文件格式或存储权限",
                    cause = t
                )
            )
        }
    }.flowOn(ioDispatcher)

    private fun cleanedUpRichArtifacts(
        normalizedTextFile: File?,
        usedImagesDir: Boolean,
        bookId: String
    ) {
        runCatching { normalizedTextFile?.delete() }
        if (usedImagesDir) {
            runCatching { bookFileStorage.deleteImagesDir(bookId) }
        }
    }

    private fun String.looksLikeTocEntry(): Boolean {
        val lowered = lowercase()
        return lowered == "目录" || lowered == "contents" || lowered == "table of contents" ||
            lowered == "cover" || lowered == "封面"
    }

    companion object {
        private const val COPY_PROGRESS_STEP_BYTES = 64 * 1024L
    }
}
