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
import com.inktrail.reader.engine.ai.TermExplanationResult
import com.inktrail.reader.engine.ai.TermReference
import com.inktrail.reader.engine.cleaner.MappingBias
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.search.BookSearchEngine
import com.inktrail.reader.engine.search.ReadingAnchor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

/**
 * Runs spoiler-free AI reading features (plot summary & character relationship graph)
 * strictly over chapters and character offsets up to [anchor].
 */
class AiAssistantUseCase @Inject constructor(
    private val bookRepository: BookRepository,
    private val textCleaner: TextCleaner,
    private val searchEngine: BookSearchEngine,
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

    /** Selection offsets and returned reference offsets are always source coordinates. */
    suspend fun explainTerm(
        config: LlmConfig,
        book: Book,
        term: String,
        selectionChapterIndex: Int,
        selectionStartOffset: Int,
        selectionEndOffset: Int,
        cleanerOptions: TextCleanerOptions,
        maxReferences: Int = 6
    ): TermExplanationResult = withContext(ioDispatcher) {
        val cleanTerm = ReadContentBuilder.sanitizeForLlm(term)
        val chapters = bookRepository.getChapters(book.id)
        val anchorBeforeSelection = ReadingAnchor(
            chapterIndex = selectionChapterIndex,
            charOffset = selectionStartOffset.coerceAtLeast(0)
        )

        var surroundingContext = ""
        val references = ArrayList<TermReference>()

        for (chapter in chapters) {
            ensureActive()
            if (chapter.chapterIndex > selectionChapterIndex) break
            val current = chapter.chapterIndex == selectionChapterIndex
            if (!current && references.size >= maxReferences) continue
            val raw = bookRepository.readChapterRawText(book, chapter)
            val (cleaned, mapping) = textCleaner.cleanWithMapping(raw, cleanerOptions)
            if (current) {
                val selected = mapping.sourceRangeToDisplay(selectionStartOffset, selectionEndOffset)
                // Never include the old +120 suffix: a selection may end at the page boundary.
                val ctxStart = (selected.start - 120).coerceAtLeast(0)
                surroundingContext = ReadContentBuilder.sanitizeForLlm(cleaned.substring(ctxStart, selected.endExclusive))
            }

            if (cleanTerm.isNotEmpty() && references.size < maxReferences) {
                val hits = searchEngine.searchInChapter(
                    chapterIndex = chapter.chapterIndex,
                    chapterTitle = chapter.title,
                    chapterText = cleaned,
                    query = cleanTerm,
                    anchor = anchorBeforeSelection,
                    spoilerFreeMode = true,
                    offsetMapping = mapping,
                    maxResults = maxReferences - references.size
                )
                for (hit in hits) {
                    if (references.size >= maxReferences) break
                    val cleanQuote = ReadContentBuilder.sanitizeForLlm(hit.snippet)
                    if (cleanQuote.isNotBlank()) {
                        references += TermReference(
                            chapterIndex = hit.chapterIndex,
                            chapterTitle = hit.chapterTitle,
                            charOffset = hit.matchStartOffset,
                            quote = cleanQuote
                        )
                    }
                }
            }
        }

        aiReadingEngine.explainTerm(
            config = config,
            bookTitle = book.title,
            term = cleanTerm,
            surroundingContext = surroundingContext,
            earlierReferences = references
        )
    }

    private suspend fun extractReadContent(
        book: Book,
        anchor: ReadingAnchor,
        cleanerOptions: TextCleanerOptions
    ): ReadContentExcerpt {
        val chapters = bookRepository.getChapters(book.id)
        val excerpt = ReadContentBuilder.RecentExcerpt()
        for (chapter in chapters.asReversed()) {
            coroutineContext.ensureActive()
            if (chapter.chapterIndex > anchor.chapterIndex) continue
            if (excerpt.full) return excerpt.build(skippedEarlier = true)
            val current = chapter.chapterIndex == anchor.chapterIndex
            if (current && anchor.charOffset <= 0) continue
            val raw = bookRepository.readChapterRawText(book, chapter)
            val bounded = if (current) {
                val (text, mapping) = textCleaner.cleanWithMapping(raw, cleanerOptions)
                val end = mapping.sourceOffsetToDisplay(anchor.charOffset.coerceAtMost(raw.length), MappingBias.END)
                text.substring(0, end)
            } else textCleaner.clean(raw, cleanerOptions)
            excerpt.prepend(chapter.chapterIndex, chapter.title, ReadContentBuilder.sanitizeForLlm(bounded))
        }
        return excerpt.build()
    }
}
