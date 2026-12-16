package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.TextCoordSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Immutable persistence key for reading progress. Deduplication is strictly scoped to
 * (bookId, chapterIndex, charOffset, coordSpace) so changes across books, chapters,
 * offsets, or coordinate spaces are never falsely deduplicated.
 */
internal data class ReadingProgressSnapshot(
    val bookId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val coordSpace: TextCoordSpace
) {
    fun normalized(): ReadingProgressSnapshot = copy(
        chapterIndex = chapterIndex.coerceAtLeast(0),
        charOffset = charOffset.coerceAtLeast(0)
    )
}

/**
 * Explicit terminal outcome for a progress flush/drain cycle so callers never confuse
 * a failed or cancelled write with a successful persistence.
 */
internal sealed interface ProgressFlushResult {
    data object Succeeded : ProgressFlushResult
    data class Failed(val cause: Throwable) : ProgressFlushResult
    data class Cancelled(val cause: CancellationException? = null) : ProgressFlushResult
}

/**
 * Serializes and deduplicates reading progress persistence using a single active drain loop
 * with latest-wins coalescing:
 * - Guarantees strictly ordered writes (at most one [persist] call in flight at a time),
 *   preventing older asynchronous writes from overwriting newer progress.
 * - Starts the drain coroutine with [CoroutineStart.ATOMIC] into [NonCancellable] so an
 *   accepted snapshot is never dropped if [scope] is cancelled before dispatch.
 * - Rejects new writes on an already-cancelled [scope] with [ProgressFlushResult.Cancelled]
 *   rather than falsely reporting success.
 * - [flush] suspends until both any in-flight write and the latest queued pending write have
 *   finished, returning the explicit [ProgressFlushResult]; multiple concurrent [flush]
 *   callers share the same completion barrier.
 * - Updates [lastPersisted] only after [persist] completes successfully, so a failed write
 *   never suppresses a subsequent retry and never leaves waiters hung.
 */
internal class ReadingProgressWriter(
    private val scope: CoroutineScope,
    private val persist: suspend (ReadingProgressSnapshot) -> Unit
) {
    private val lock = Any()
    private var lastPersisted: ReadingProgressSnapshot? = null
    private var inFlight: ReadingProgressSnapshot? = null
    private var pending: ReadingProgressSnapshot? = null
    private var isDraining: Boolean = false
    private var drainCompletion: CompletableDeferred<ProgressFlushResult>? = null

    /**
     * Seeds the already-persisted baseline loaded from Room when opening a book,
     * avoiding redundant progress-coordinate writes if the user exits without turning pages.
     */
    fun markPersisted(snapshot: ReadingProgressSnapshot) {
        val normalized = snapshot.normalized()
        synchronized(lock) {
            if (lastPersisted == null && inFlight == null && pending == null) {
                lastPersisted = normalized
            }
        }
    }

    /**
     * Submits a normal progress update (page settle or chapter jump) asynchronously.
     */
    fun submit(snapshot: ReadingProgressSnapshot) {
        enqueueAndGetBarrier(snapshot)
    }

    /**
     * Fire-and-forget flush for non-suspend lifecycle callbacks (onBack, ON_PAUSE, ON_STOP, onDispose).
     */
    fun flushAsync(snapshot: ReadingProgressSnapshot) {
        enqueueAndGetBarrier(snapshot)
    }

    /**
     * Enqueues [snapshot] if not already persisted/in-flight/pending and suspends until
     * the active in-flight write and latest pending write have completed, returning the
     * explicit [ProgressFlushResult].
     */
    suspend fun flush(snapshot: ReadingProgressSnapshot): ProgressFlushResult {
        return enqueueAndGetBarrier(snapshot)?.await() ?: ProgressFlushResult.Succeeded
    }

    /**
     * Enqueues [snapshot] (when non-null) and returns a [Deferred] barrier that completes
     * with [ProgressFlushResult] once the active drain loop finishes all in-flight and
     * pending writes, or null if nothing needs to be written and the writer is idle.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun enqueueAndGetBarrier(snapshot: ReadingProgressSnapshot?): Deferred<ProgressFlushResult>? {
        val normalized = snapshot?.normalized()
        var barrierToAwait: CompletableDeferred<ProgressFlushResult>? = null
        var shouldStartDrain = false

        synchronized(lock) {
            if (normalized == null) {
                return if (isDraining) drainCompletion else null
            }

            if (pending == normalized) {
                return drainCompletion
            }
            if (pending == null) {
                if (inFlight == normalized) {
                    return drainCompletion
                }
                if (lastPersisted == normalized) {
                    return if (isDraining) drainCompletion else null
                }
            }

            if (!isDraining && !scope.isActive) {
                return CompletableDeferred(ProgressFlushResult.Cancelled())
            }

            pending = normalized
            if (!isDraining) {
                isDraining = true
                val newBarrier = CompletableDeferred<ProgressFlushResult>()
                drainCompletion = newBarrier
                barrierToAwait = newBarrier
                shouldStartDrain = true
            } else {
                barrierToAwait = drainCompletion
            }
        }

        if (shouldStartDrain) {
            val barrier = barrierToAwait!!
            val job = scope.launch(start = CoroutineStart.ATOMIC) {
                drainLoop(barrier)
            }
            job.invokeOnCompletion { cause ->
                synchronized(lock) {
                    if (drainCompletion === barrier && !barrier.isCompleted) {
                        isDraining = false
                        inFlight = null
                        drainCompletion = null
                        val fallbackResult = when (cause) {
                            is CancellationException -> ProgressFlushResult.Cancelled(cause)
                            null -> ProgressFlushResult.Cancelled()
                            else -> ProgressFlushResult.Failed(cause)
                        }
                        barrier.complete(fallbackResult)
                    }
                }
            }
        }

        return barrierToAwait
    }

    private suspend fun drainLoop(barrier: CompletableDeferred<ProgressFlushResult>) {
        withContext(NonCancellable) {
            var lastFailure: Throwable? = null
            var terminalResult: ProgressFlushResult? = null
            try {
                while (true) {
                    val next = synchronized(lock) {
                        val candidate = pending
                        if (candidate == null) {
                            isDraining = false
                            if (drainCompletion === barrier) {
                                drainCompletion = null
                            }
                            terminalResult = lastFailure?.let { ProgressFlushResult.Failed(it) }
                                ?: ProgressFlushResult.Succeeded
                            return@withContext
                        }
                        pending = null
                        if (candidate == lastPersisted) {
                            lastFailure = null
                            null
                        } else {
                            inFlight = candidate
                            candidate
                        }
                    } ?: continue

                    var succeeded = false
                    try {
                        persist(next)
                        succeeded = true
                        lastFailure = null
                    } catch (ce: CancellationException) {
                        terminalResult = ProgressFlushResult.Cancelled(ce)
                        throw ce
                    } catch (t: Throwable) {
                        // Keep lastPersisted unchanged so subsequent submit/flush can retry.
                        lastFailure = t
                    } finally {
                        synchronized(lock) {
                            if (succeeded) {
                                lastPersisted = next
                            }
                            inFlight = null
                        }
                    }
                }
            } finally {
                val finalResult = terminalResult
                    ?: lastFailure?.let { ProgressFlushResult.Failed(it) }
                    ?: ProgressFlushResult.Cancelled()
                synchronized(lock) {
                    if (drainCompletion === barrier) {
                        isDraining = false
                        inFlight = null
                        drainCompletion = null
                    }
                }
                barrier.complete(finalResult)
            }
        }
    }
}
