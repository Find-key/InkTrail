package com.inktrail.reader.domain.usecase

import com.inktrail.reader.di.DefaultDispatcher
import com.inktrail.reader.di.PaginationDispatcher
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.cleaner.CleanedTextResult
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.cleaner.TextOffsetMapping
import com.inktrail.reader.engine.paginator.MeasureCallback
import com.inktrail.reader.engine.paginator.Paginator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CleanedChapterText(
    val rawText: String,
    val cleanedText: String,
    val offsetMapping: TextOffsetMapping
) {
    init {
        require(offsetMapping.sourceLength == rawText.length) {
            "offsetMapping.sourceLength (${offsetMapping.sourceLength}) != rawText.length (${rawText.length})"
        }
        require(offsetMapping.displayLength == cleanedText.length) {
            "offsetMapping.displayLength (${offsetMapping.displayLength}) != cleanedText.length (${cleanedText.length})"
        }
    }
}

data class LoadedChapterContent(
    val chapter: Chapter,
    val rawText: String,
    val cleanedText: String,
    val offsetMapping: TextOffsetMapping,
    val pages: List<PageSlice>,
    val initialPageIndex: Int
) {
    init {
        require(offsetMapping.sourceLength == rawText.length) {
            "offsetMapping.sourceLength (${offsetMapping.sourceLength}) != rawText.length (${rawText.length})"
        }
        require(offsetMapping.displayLength == cleanedText.length) {
            "offsetMapping.displayLength (${offsetMapping.displayLength}) != cleanedText.length (${cleanedText.length})"
        }
    }
}

/**
 * Loads a chapter slice from disk via byte offsets, applies typography cleaning with
 * bidirectional offset mapping, and paginates DisplayText while keeping the anchor offset on screen.
 */
class LoadChapterPagesUseCase @Inject constructor(
    private val bookRepository: BookRepository,
    private val textCleaner: TextCleaner,
    private val paginator: Paginator,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    @PaginationDispatcher private val paginationDispatcher: CoroutineDispatcher = defaultDispatcher
) {

    suspend fun loadCleanChapterText(
        book: Book,
        chapter: Chapter,
        cleanerOptions: TextCleanerOptions
    ): CleanedChapterText {
        val rawText = bookRepository.readChapterRawText(book, chapter)
        val cleaned = withContext(defaultDispatcher) {
            textCleaner.cleanWithMapping(rawText, cleanerOptions)
        }
        return CleanedChapterText(
            rawText = rawText,
            cleanedText = cleaned.text,
            offsetMapping = cleaned.mapping
        )
    }

    suspend fun cleanTextWithMappingAsync(
        rawText: String,
        cleanerOptions: TextCleanerOptions
    ): CleanedTextResult = withContext(defaultDispatcher) {
        textCleaner.cleanWithMapping(rawText, cleanerOptions)
    }

    suspend fun hasOversizedSingleLineAsync(
        text: String,
        threshold: Int
    ): Boolean = withContext(defaultDispatcher) {
        var lineStart = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                if (i - lineStart > threshold) return@withContext true
                lineStart = i + 1
            }
        }
        (text.length - lineStart) > threshold
    }

    fun cleanTextWithMapping(
        rawText: String,
        cleanerOptions: TextCleanerOptions
    ): CleanedTextResult = textCleaner.cleanWithMapping(rawText, cleanerOptions)

    fun cleanText(
        rawText: String,
        cleanerOptions: TextCleanerOptions
    ): String = textCleaner.clean(rawText, cleanerOptions)

    suspend fun paginateAsync(
        cleanedText: String,
        anchorCharOffset: Int,
        measureCallback: MeasureCallback,
        isCancelled: () -> Boolean = { false }
    ): Pair<List<PageSlice>, Int> = withContext(paginationDispatcher) {
        val pages = paginator.paginate(cleanedText, measureCallback, isCancelled)
        val targetPage = paginator.findPageIndexForOffset(pages, anchorCharOffset)
        pages to targetPage
    }

    fun paginate(
        cleanedText: String,
        anchorCharOffset: Int,
        measureCallback: MeasureCallback,
        isCancelled: () -> Boolean = { false }
    ): Pair<List<PageSlice>, Int> {
        val pages = paginator.paginate(cleanedText, measureCallback, isCancelled)
        val targetPage = paginator.findPageIndexForOffset(pages, anchorCharOffset)
        return pages to targetPage
    }

    suspend operator fun invoke(
        book: Book,
        chapter: Chapter,
        cleanerOptions: TextCleanerOptions,
        anchorCharOffset: Int,
        measureCallback: MeasureCallback
    ): LoadedChapterContent {
        val cleaned = loadCleanChapterText(book, chapter, cleanerOptions)
        val (pages, initialPage) = paginateAsync(cleaned.cleanedText, anchorCharOffset, measureCallback)
        return LoadedChapterContent(
            chapter = chapter,
            rawText = cleaned.rawText,
            cleanedText = cleaned.cleanedText,
            offsetMapping = cleaned.offsetMapping,
            pages = pages,
            initialPageIndex = initialPage
        )
    }
}
