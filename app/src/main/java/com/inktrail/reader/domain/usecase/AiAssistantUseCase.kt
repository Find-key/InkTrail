package com.inktrail.reader.domain.usecase

import com.inktrail.reader.di.IoDispatcher
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.ai.AiReadingEngine
import com.inktrail.reader.engine.ai.CharacterGraphResult
import com.inktrail.reader.engine.ai.LlmConfig
import com.inktrail.reader.engine.ai.PlotSummaryResult
import com.inktrail.reader.engine.ai.ReadContentBuilder
import com.inktrail.reader.engine.ai.ReadContentExcerpt
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.search.ReadingAnchor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Runs spoiler-free AI reading features (plot summary & character relationship graph)
 * strictly over chapters and character offsets up to [anchor].
 */
class AiAssistantUseCase @Inject constructor(
    private val bookRepository: BookRepository,
    private val textCleaner: TextCleaner,
    private val aiReadingEngine: AiReadingEngine,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun testConnection(config: LlmConfig): String = withContext(ioDispatcher) {
        aiReadingEngine.testConnection(config)
    }

    suspend fun generatePlotSummary(
        config: LlmConfig,
        book: Book,
        anchor: ReadingAnchor,
        cleanerOptions: TextCleanerOptions
    ): PlotSummaryResult = withContext(ioDispatcher) {
        val excerpt = extractReadContent(book, anchor, cleanerOptions)
        aiReadingEngine.generatePlotSummary(config, book.title, excerpt)
    }

    suspend fun generateCharacterGraph(
        config: LlmConfig,
        book: Book,
        anchor: ReadingAnchor,
        cleanerOptions: TextCleanerOptions
    ): CharacterGraphResult = withContext(ioDispatcher) {
        val excerpt = extractReadContent(book, anchor, cleanerOptions)
        aiReadingEngine.generateCharacterGraph(config, book.title, excerpt)
    }

    private suspend fun extractReadContent(
        book: Book,
        anchor: ReadingAnchor,
        cleanerOptions: TextCleanerOptions
    ): ReadContentExcerpt {
        val chapters = bookRepository.getChapters(book.id)
        val slices = ArrayList<ReadContentBuilder.ReadChapterSlice>()

        for (chapter in chapters) {
            if (chapter.chapterIndex > anchor.chapterIndex) break
            val raw = bookRepository.readChapterRawText(book, chapter)
            if (raw.isEmpty()) continue
            val cleaned = textCleaner.clean(raw, cleanerOptions)
            if (cleaned.isEmpty()) continue

            val bounded = if (chapter.chapterIndex == anchor.chapterIndex) {
                val end = anchor.charOffset.coerceIn(0, cleaned.length)
                cleaned.substring(0, end)
            } else {
                cleaned
            }
            val prose = ReadContentBuilder.sanitizeForLlm(bounded)
            if (prose.isNotBlank()) {
                slices += ReadContentBuilder.ReadChapterSlice(
                    chapterIndex = chapter.chapterIndex,
                    title = chapter.title,
                    cleanedText = prose
                )
            }
        }

        return ReadContentBuilder.buildExcerpt(slices)
    }
}
