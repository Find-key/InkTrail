package com.inktrail.reader.data.repository

import com.inktrail.reader.data.local.db.AnnotationDao
import com.inktrail.reader.data.local.db.AnnotationEntity
import com.inktrail.reader.data.local.db.toDomain
import com.inktrail.reader.di.IoDispatcher
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.domain.model.TextCoordSpace
import com.inktrail.reader.domain.repository.AnnotationRepository
import com.inktrail.reader.engine.annotation.HighlightInterval
import com.inktrail.reader.engine.annotation.HighlightIntervalManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnnotationRepositoryImpl @Inject constructor(
    private val annotationDao: AnnotationDao,
    private val intervalManager: HighlightIntervalManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : AnnotationRepository {

    private data class ChapterLockKey(
        val bookId: String,
        val chapterIndex: Int
    )

    private class RefCountedMutex(
        val mutex: Mutex = Mutex(),
        var waiters: Int = 0
    )

    private val lockMapMutex = Mutex()
    private val chapterLocks = HashMap<ChapterLockKey, RefCountedMutex>()

    private suspend fun <T> withChapterLock(
        bookId: String,
        chapterIndex: Int,
        block: suspend () -> T
    ): T {
        val key = ChapterLockKey(bookId, chapterIndex)
        val entry = lockMapMutex.withLock {
            chapterLocks.getOrPut(key) { RefCountedMutex() }.also { it.waiters++ }
        }
        return try {
            entry.mutex.withLock { block() }
        } finally {
            withContext(NonCancellable) {
                lockMapMutex.withLock {
                    entry.waiters--
                    if (entry.waiters <= 0) {
                        chapterLocks.remove(key)
                    }
                }
            }
        }
    }

    override fun observeAllAnnotations(bookId: String): Flow<List<HighlightRange>> =
        annotationDao.observeAnnotationsForBook(bookId).map { list -> list.map { it.toDomain() } }

    override fun observeChapterHighlights(
        bookId: String,
        chapterIndex: Int
    ): Flow<List<HighlightRange>> =
        annotationDao.observeHighlightsForChapter(bookId, chapterIndex)
            .map { list -> list.map { it.toDomain() } }

    override fun observeBookmarks(bookId: String): Flow<List<HighlightRange>> =
        annotationDao.observeBookmarksForBook(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun addOrMergeHighlight(
        bookId: String,
        chapterIndex: Int,
        startOffset: Int,
        endOffset: Int,
        selectedText: String,
        colorHex: Long,
        noteContent: String?,
        coordSpace: TextCoordSpace,
        chapterSourceText: String?
    ) = withContext(ioDispatcher) {
        if (startOffset >= endOffset) return@withContext
        withChapterLock(bookId, chapterIndex) {
            val existingEntities = annotationDao.getHighlightsForChapterByCoordSpace(
                bookId = bookId,
                chapterIndex = chapterIndex,
                coordSpace = coordSpace.code
            )
            val existingIntervals = existingEntities.map { it.toInterval() }
            val textById = existingEntities.associate { it.id to it.selectedText }

            val incoming = HighlightInterval(
                id = 0L,
                startOffset = startOffset,
                endOffset = endOffset,
                colorHex = colorHex,
                noteContent = noteContent,
                createdAt = System.currentTimeMillis()
            )
            val mergedIntervals = intervalManager.addOrMerge(existingIntervals, incoming)

            val entitiesToPersist = mergedIntervals.map { interval ->
                val resolvedText = resolveTextForInterval(
                    interval = interval,
                    incomingStart = startOffset,
                    incomingEnd = endOffset,
                    incomingText = selectedText,
                    existingEntities = existingEntities,
                    textById = textById,
                    coordSpace = coordSpace,
                    chapterSourceText = chapterSourceText
                )
                AnnotationEntity(
                    id = interval.id,
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    startOffset = interval.startOffset,
                    endOffset = interval.endOffset,
                    selectedText = resolvedText,
                    noteContent = interval.noteContent,
                    colorHex = interval.colorHex,
                    isBookmark = false,
                    createdAt = interval.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    coordSpace = coordSpace.code
                )
            }

            annotationDao.replaceChapterHighlightsForCoordSpace(
                bookId = bookId,
                chapterIndex = chapterIndex,
                coordSpace = coordSpace.code,
                highlights = entitiesToPersist
            )
        }
    }

    override suspend fun eraseHighlightRange(
        bookId: String,
        chapterIndex: Int,
        eraseStart: Int,
        eraseEnd: Int,
        coordSpace: TextCoordSpace,
        chapterSourceText: String?
    ) = withContext(ioDispatcher) {
        if (eraseStart >= eraseEnd) return@withContext
        withChapterLock(bookId, chapterIndex) {
            val existingEntities = annotationDao.getHighlightsForChapterByCoordSpace(
                bookId = bookId,
                chapterIndex = chapterIndex,
                coordSpace = coordSpace.code
            )
            if (existingEntities.isEmpty()) return@withChapterLock

            val existingIntervals = existingEntities.map { it.toInterval() }
            val textById = existingEntities.associate { it.id to it.selectedText }
            val remaining = intervalManager.erase(existingIntervals, eraseStart, eraseEnd)

            val entitiesToPersist = remaining.map { interval ->
                val resolvedText = resolveTextForInterval(
                    interval = interval,
                    incomingStart = -1,
                    incomingEnd = -1,
                    incomingText = "",
                    existingEntities = existingEntities,
                    textById = textById,
                    coordSpace = coordSpace,
                    chapterSourceText = chapterSourceText
                )
                AnnotationEntity(
                    id = interval.id,
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    startOffset = interval.startOffset,
                    endOffset = interval.endOffset,
                    selectedText = resolvedText,
                    noteContent = interval.noteContent,
                    colorHex = interval.colorHex,
                    isBookmark = false,
                    createdAt = interval.createdAt,
                    coordSpace = coordSpace.code
                )
            }

            annotationDao.replaceChapterHighlightsForCoordSpace(
                bookId = bookId,
                chapterIndex = chapterIndex,
                coordSpace = coordSpace.code,
                highlights = entitiesToPersist
            )
        }
    }

    override suspend fun updateNote(annotationId: Long, noteContent: String?) =
        withContext(ioDispatcher) {
            val cleaned = noteContent?.trim()?.takeIf { it.isNotEmpty() }
            annotationDao.updateNoteContent(annotationId, cleaned)
        }

    override suspend fun deleteAnnotation(annotationId: Long) = withContext(ioDispatcher) {
        annotationDao.deleteAnnotationById(annotationId)
    }

    override suspend fun toggleBookmark(
        bookId: String,
        chapterIndex: Int,
        charOffset: Int,
        previewText: String,
        coordSpace: TextCoordSpace
    ): Boolean = withContext(ioDispatcher) {
        withChapterLock(bookId, chapterIndex) {
            val existing = annotationDao.getBookmarkForChapter(bookId, chapterIndex)
            if (existing != null) {
                annotationDao.deleteAnnotationById(existing.id)
                false
            } else {
                annotationDao.insertAnnotation(
                    AnnotationEntity(
                        bookId = bookId,
                        chapterIndex = chapterIndex,
                        startOffset = charOffset.coerceAtLeast(0),
                        endOffset = charOffset.coerceAtLeast(0),
                        selectedText = previewText,
                        noteContent = null,
                        colorHex = BOOKMARK_COLOR_HEX,
                        isBookmark = true,
                        createdAt = System.currentTimeMillis(),
                        coordSpace = coordSpace.code
                    )
                )
                true
            }
        }
    }

    private fun AnnotationEntity.toInterval(): HighlightInterval = HighlightInterval(
        id = id,
        startOffset = startOffset,
        endOffset = endOffset,
        colorHex = colorHex,
        noteContent = noteContent,
        createdAt = createdAt
    )

    private fun resolveTextForInterval(
        interval: HighlightInterval,
        incomingStart: Int,
        incomingEnd: Int,
        incomingText: String,
        existingEntities: List<AnnotationEntity>,
        textById: Map<Long, String>,
        coordSpace: TextCoordSpace,
        chapterSourceText: String?
    ): String {
        if (interval.startOffset == incomingStart && interval.endOffset == incomingEnd) {
            return incomingText
        }
        val directMatch = existingEntities.firstOrNull {
            it.startOffset == interval.startOffset && it.endOffset == interval.endOffset
        }
        if (directMatch != null) return directMatch.selectedText

        if (coordSpace == TextCoordSpace.SOURCE_TEXT) {
            return resolveSourceSpaceText(
                interval = interval,
                incomingStart = incomingStart,
                incomingEnd = incomingEnd,
                incomingText = incomingText,
                existingEntities = existingEntities,
                textById = textById,
                chapterSourceText = chapterSourceText
            )
        }

        // LEGACY_DISPLAY path: reconstruct text slice from overlapping display-coordinate entities.
        val length = (interval.endOffset - interval.startOffset).coerceAtLeast(0)
        if (length == 0) return ""
        val chars = CharArray(length) { ' ' }

        for (old in existingEntities) {
            val oldText = textById[old.id] ?: old.selectedText
            copySpanIntoBuffer(
                buffer = chars,
                targetStart = interval.startOffset,
                targetEnd = interval.endOffset,
                sourceStart = old.startOffset,
                sourceText = oldText
            )
        }
        if (incomingStart >= 0 && incomingEnd > incomingStart) {
            copySpanIntoBuffer(
                buffer = chars,
                targetStart = interval.startOffset,
                targetEnd = interval.endOffset,
                sourceStart = incomingStart,
                sourceText = incomingText
            )
        }
        return String(chars)
    }

    /**
     * Resolves [AnnotationEntity.selectedText] for [TextCoordSpace.SOURCE_TEXT] highlights without
     * assuming `selectedText.length == endOffset - startOffset`:
     * 1. When [chapterSourceText] is supplied, slices `[interval.startOffset, interval.endOffset)` directly.
     * 2. Otherwise, never allocates a fixed `endOffset - startOffset` CharArray or indexes into
     *    a display excerpt by source offsets:
     *    - For a carve-out / split inside a single parent span, preserves the parent excerpt intact.
     *    - For a merged span across multiple contributors, joins deduplicated excerpts in offset order.
     */
    private fun resolveSourceSpaceText(
        interval: HighlightInterval,
        incomingStart: Int,
        incomingEnd: Int,
        incomingText: String,
        existingEntities: List<AnnotationEntity>,
        textById: Map<Long, String>,
        chapterSourceText: String?
    ): String {
        if (chapterSourceText != null) {
            val safeStart = interval.startOffset.coerceIn(0, chapterSourceText.length)
            val safeEnd = interval.endOffset.coerceIn(safeStart, chapterSourceText.length)
            return chapterSourceText.substring(safeStart, safeEnd)
        }

        val enclosingParent = existingEntities.firstOrNull {
            it.startOffset <= interval.startOffset && it.endOffset >= interval.endOffset
        }
        if (enclosingParent != null) {
            return textById[enclosingParent.id] ?: enclosingParent.selectedText
        }

        data class Contributor(val start: Int, val end: Int, val text: String)

        val contributors = ArrayList<Contributor>(existingEntities.size + 1)
        for (old in existingEntities) {
            if (old.endOffset > interval.startOffset && old.startOffset < interval.endOffset) {
                val t = textById[old.id] ?: old.selectedText
                if (t.isNotEmpty()) {
                    contributors += Contributor(old.startOffset, old.endOffset, t)
                }
            }
        }
        if (incomingStart >= 0 && incomingEnd > incomingStart &&
            incomingEnd > interval.startOffset && incomingStart < interval.endOffset &&
            incomingText.isNotEmpty()
        ) {
            contributors += Contributor(incomingStart, incomingEnd, incomingText)
        }

        if (contributors.isEmpty()) return ""
        contributors.sortWith(compareBy<Contributor> { it.start }.thenBy { it.end })

        val sb = StringBuilder()
        var lastPiece: String? = null
        for (c in contributors) {
            val piece = c.text
            if (piece == lastPiece || (lastPiece != null && lastPiece.contains(piece))) {
                continue
            }
            if (sb.isNotEmpty() && !sb.endsWith('\n') && !piece.startsWith('\n')) {
                sb.append(' ')
            }
            sb.append(piece)
            lastPiece = piece
        }
        return sb.toString()
    }

    private fun copySpanIntoBuffer(
        buffer: CharArray,
        targetStart: Int,
        targetEnd: Int,
        sourceStart: Int,
        sourceText: String
    ) {
        val overlapStart = maxOf(targetStart, sourceStart)
        val overlapEnd = minOf(targetEnd, sourceStart + sourceText.length)
        if (overlapStart >= overlapEnd) return
        for (pos in overlapStart until overlapEnd) {
            buffer[pos - targetStart] = sourceText[pos - sourceStart]
        }
    }

    companion object {
        private const val BOOKMARK_COLOR_HEX = 0xFF3E6899L
    }
}
