package com.inktrail.reader.domain.usecase

import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.AnnotationRepository
import com.inktrail.reader.engine.search.ReadingAnchor
import com.inktrail.reader.engine.search.SpoilerFreeFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Coordinates highlight intervals, notes, bookmarks, and spoiler-free filtering of user notes.
 */
class ManageAnnotationUseCase @Inject constructor(
    private val annotationRepository: AnnotationRepository
) {

    fun observeChapterHighlights(bookId: String, chapterIndex: Int): Flow<List<HighlightRange>> =
        annotationRepository.observeChapterHighlights(bookId, chapterIndex)

    fun observeVisibleAnnotations(
        bookId: String,
        anchor: ReadingAnchor,
        spoilerFreeMode: Boolean
    ): Flow<List<HighlightRange>> =
        annotationRepository.observeAllAnnotations(bookId).map { items ->
            filterVisibleByCoordSpace(items, anchor, spoilerFreeMode)
        }

    fun observeVisibleBookmarks(
        bookId: String,
        anchor: ReadingAnchor,
        spoilerFreeMode: Boolean
    ): Flow<List<HighlightRange>> =
        annotationRepository.observeBookmarks(bookId).map { items ->
            filterVisibleByCoordSpace(items, anchor, spoilerFreeMode)
        }

    /**
     * Conservative anti-spoiler filter respecting coordinate spaces:
     * - [TextCoordSpace.SOURCE_TEXT] uses exact `(chapterIndex, endOffset)` comparison against [anchor].
     * - [TextCoordSpace.LEGACY_DISPLAY] never compares its historical `endOffset` against a
     *   `SourceText` [anchor]; under [spoilerFreeMode] it only exposes strictly prior chapters.
     */
    private fun filterVisibleByCoordSpace(
        items: List<HighlightRange>,
        anchor: ReadingAnchor,
        spoilerFreeMode: Boolean
    ): List<HighlightRange> {
        if (!spoilerFreeMode) return items
        return items.filter { item ->
            when (item.coordSpace) {
                TextCoordSpace.SOURCE_TEXT -> SpoilerFreeFilter.isAllowed(
                    chapterIndex = item.chapterIndex,
                    matchEndOffset = item.endOffset,
                    anchor = anchor,
                    spoilerFreeMode = true
                )
                TextCoordSpace.LEGACY_DISPLAY -> item.chapterIndex < anchor.chapterIndex
            }
        }
    }

    suspend fun addOrMergeHighlight(
        bookId: String,
        chapterIndex: Int,
        startOffset: Int,
        endOffset: Int,
        selectedText: String,
        colorHex: Long,
        noteContent: String? = null,
        coordSpace: TextCoordSpace = TextCoordSpace.LEGACY_DISPLAY,
        chapterSourceText: String? = null
    ) {
        annotationRepository.addOrMergeHighlight(
            bookId = bookId,
            chapterIndex = chapterIndex,
            startOffset = startOffset,
            endOffset = endOffset,
            selectedText = selectedText,
            colorHex = colorHex,
            noteContent = noteContent,
            coordSpace = coordSpace,
            chapterSourceText = chapterSourceText
        )
    }

    suspend fun eraseHighlightRange(
        bookId: String,
        chapterIndex: Int,
        eraseStart: Int,
        eraseEnd: Int,
        coordSpace: TextCoordSpace = TextCoordSpace.LEGACY_DISPLAY,
        chapterSourceText: String? = null
    ) {
        annotationRepository.eraseHighlightRange(
            bookId = bookId,
            chapterIndex = chapterIndex,
            eraseStart = eraseStart,
            eraseEnd = eraseEnd,
            coordSpace = coordSpace,
            chapterSourceText = chapterSourceText
        )
    }

    suspend fun updateNote(annotationId: Long, noteContent: String?) {
        annotationRepository.updateNote(annotationId, noteContent)
    }

    suspend fun deleteAnnotation(annotationId: Long) {
        annotationRepository.deleteAnnotation(annotationId)
    }

    suspend fun toggleBookmark(
        bookId: String,
        chapterIndex: Int,
        charOffset: Int,
        previewText: String,
        coordSpace: TextCoordSpace = TextCoordSpace.LEGACY_DISPLAY
    ): Boolean = annotationRepository.toggleBookmark(
        bookId = bookId,
        chapterIndex = chapterIndex,
        charOffset = charOffset,
        previewText = previewText,
        coordSpace = coordSpace
    )
}
