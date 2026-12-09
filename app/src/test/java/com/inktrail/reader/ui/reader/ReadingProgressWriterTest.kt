package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.TextCoordSpace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingProgressWriterTest {

    @Test
    fun `identical progress submitted repeatedly writes only once`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            persisted += snapshot
        }

        val p1 = ReadingProgressSnapshot("book-1", 0, 120, TextCoordSpace.SOURCE_TEXT)
        writer.submit(p1)
        advanceUntilIdle()
        writer.submit(p1)
        writer.submit(p1)
        writer.flush(p1)
        advanceUntilIdle()

        assertEquals(listOf(p1), persisted)
    }

    @Test
    fun `rapid consecutive page turns serialize strictly and final DB value is always latest`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val activeWrites = AtomicInteger(0)
        var maxConcurrentWrites = 0
        val firstWriteStarted = CompletableDeferred<Unit>()
        val releaseFirstWrite = CompletableDeferred<Unit>()

        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            val current = activeWrites.incrementAndGet()
            maxConcurrentWrites = maxOf(maxConcurrentWrites, current)
            try {
                if (snapshot.charOffset == 100) {
                    firstWriteStarted.complete(Unit)
                    releaseFirstWrite.await()
                }
                persisted += snapshot
            } finally {
                activeWrites.decrementAndGet()
            }
        }

        val p1 = ReadingProgressSnapshot("book-1", 0, 100, TextCoordSpace.SOURCE_TEXT)
        val p2 = ReadingProgressSnapshot("book-1", 0, 200, TextCoordSpace.SOURCE_TEXT)
        val p3 = ReadingProgressSnapshot("book-1", 0, 300, TextCoordSpace.SOURCE_TEXT)
        val p4 = ReadingProgressSnapshot("book-1", 1, 50, TextCoordSpace.SOURCE_TEXT)

        writer.submit(p1)
        firstWriteStarted.await()

        // Rapid page turns while p1 is still writing
        writer.submit(p2)
        writer.submit(p3)
        writer.submit(p4)

        releaseFirstWrite.complete(Unit)
        advanceUntilIdle()

        // Strictly serialized (never concurrent) and intermediate obsolete turns coalesced to latest p4
        assertEquals(1, maxConcurrentWrites)
        assertEquals(listOf(p1, p4), persisted)
        assertEquals(p4, persisted.last())
    }

    @Test
    fun `multiple exit flushes triggered together coalesce without duplicate writes or stale overwrite`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            if (!firstStarted.isCompleted) {
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
            persisted += snapshot
        }

        val finalProgress = ReadingProgressSnapshot("book-1", 2, 480, TextCoordSpace.SOURCE_TEXT)

        // Simulate onBack -> ON_PAUSE -> ON_STOP -> DisposableEffect.onDispose -> onCleared firing back-to-back
        writer.flushAsync(finalProgress)
        firstStarted.await()
        writer.flushAsync(finalProgress)
        writer.flushAsync(finalProgress)
        writer.flushAsync(finalProgress)
        writer.flushAsync(finalProgress)

        releaseFirst.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(finalProgress), persisted)
    }

    @Test
    fun `different bookId, chapterIndex, charOffset, or coordSpace are never falsely deduplicated`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            persisted += snapshot
        }

        val a = ReadingProgressSnapshot("book-1", 0, 50, TextCoordSpace.LEGACY_DISPLAY)
        val b = ReadingProgressSnapshot("book-1", 0, 50, TextCoordSpace.SOURCE_TEXT)
        val c = ReadingProgressSnapshot("book-1", 1, 50, TextCoordSpace.SOURCE_TEXT)
        val d = ReadingProgressSnapshot("book-1", 1, 80, TextCoordSpace.SOURCE_TEXT)
        val e = ReadingProgressSnapshot("book-2", 1, 80, TextCoordSpace.SOURCE_TEXT)

        listOf(a, b, c, d, e).forEach {
            writer.submit(it)
            advanceUntilIdle()
        }

        assertEquals(listOf(a, b, c, d, e), persisted)
    }

    @Test
    fun `new progress arriving during in-flight save is never lost even when followed by exit flush`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val write1Started = CompletableDeferred<Unit>()
        val releaseWrite1 = CompletableDeferred<Unit>()

        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            if (snapshot.charOffset == 10) {
                write1Started.complete(Unit)
                releaseWrite1.await()
            }
            persisted += snapshot
        }

        val oldProgress = ReadingProgressSnapshot("book-1", 0, 10, TextCoordSpace.SOURCE_TEXT)
        val newProgress = ReadingProgressSnapshot("book-1", 0, 250, TextCoordSpace.SOURCE_TEXT)

        writer.submit(oldProgress)
        write1Started.await()

        // User turns page while write1 is still in flight, then immediately exits
        writer.submit(newProgress)
        writer.flushAsync(newProgress)
        writer.flushAsync(newProgress)

        releaseWrite1.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(oldProgress, newProgress), persisted)
    }

    @Test
    fun `failed write does not mark progress persisted so subsequent exit flush retries`() = runTest {
        var attempts = 0
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            attempts++
            if (attempts == 1) {
                throw IllegalStateException("transient sqlite busy")
            }
            persisted += snapshot
        }

        val target = ReadingProgressSnapshot("book-1", 3, 99, TextCoordSpace.SOURCE_TEXT)
        writer.submit(target)
        advanceUntilIdle()

        assertEquals(1, attempts)
        assertTrue(persisted.isEmpty())

        // Exit flush must retry because first attempt failed
        writer.flush(target)
        advanceUntilIdle()

        assertEquals(2, attempts)
        assertEquals(listOf(target), persisted)
    }

    @Test
    fun `markPersisted skips redundant write when exiting without changing progress`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            persisted += snapshot
        }

        val baseline = ReadingProgressSnapshot("book-1", 1, 45, TextCoordSpace.SOURCE_TEXT)
        writer.markPersisted(baseline)

        writer.flush(baseline)
        writer.flush(baseline)
        advanceUntilIdle()

        assertTrue(persisted.isEmpty())
    }

    @Test
    fun `suspend flush awaits both in-flight write and latest pending write`() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val write1Started = CompletableDeferred<Unit>()
        val releaseWrite1 = CompletableDeferred<Unit>()
        val write2Started = CompletableDeferred<Unit>()
        val releaseWrite2 = CompletableDeferred<Unit>()

        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            when (snapshot.charOffset) {
                10 -> {
                    write1Started.complete(Unit)
                    releaseWrite1.await()
                }
                200 -> {
                    write2Started.complete(Unit)
                    releaseWrite2.await()
                }
            }
            persisted += snapshot
        }

        val p1 = ReadingProgressSnapshot("book-1", 0, 10, TextCoordSpace.SOURCE_TEXT)
        val p2 = ReadingProgressSnapshot("book-1", 0, 200, TextCoordSpace.SOURCE_TEXT)

        writer.submit(p1)
        write1Started.await()

        var flushCompleted = false
        val flushJob = launch {
            writer.flush(p2)
            flushCompleted = true
        }
        advanceUntilIdle()
        assertFalse(flushCompleted)

        // Completing write 1 starts write 2; flush must still be waiting
        releaseWrite1.complete(Unit)
        write2Started.await()
        assertFalse(flushCompleted)

        // Completing write 2 unblocks flush
        releaseWrite2.complete(Unit)
        flushJob.join()

        assertTrue(flushCompleted)
        assertEquals(listOf(p1, p2), persisted)
    }

    @Test
    fun `multiple concurrent flush callers all await completion without hanging even on write error`() = runTest {
        var attempts = 0
        val write1Started = CompletableDeferred<Unit>()
        val releaseWrite1 = CompletableDeferred<Unit>()
        val persisted = mutableListOf<ReadingProgressSnapshot>()

        val writer = ReadingProgressWriter(scope = this) { snapshot ->
            attempts++
            if (attempts == 1) {
                write1Started.complete(Unit)
                releaseWrite1.await()
                throw IllegalStateException("disk full")
            }
            persisted += snapshot
        }

        val p1 = ReadingProgressSnapshot("book-1", 0, 50, TextCoordSpace.SOURCE_TEXT)
        val flush1 = async { writer.flush(p1) }
        write1Started.await()
        val flush2 = async { writer.flush(p1) }
        val flush3 = async { writer.flush(p1) }

        releaseWrite1.complete(Unit)
        val results = listOf(flush1.await(), flush2.await(), flush3.await())
        assertTrue(results.all { it is ProgressFlushResult.Failed && it.cause.message == "disk full" })
        assertTrue(persisted.isEmpty())

        // Retry succeeds because failed write did not poison lastPersisted
        assertEquals(ProgressFlushResult.Succeeded, writer.flush(p1))
        assertEquals(listOf(p1), persisted)
    }

    @Test
    fun `pending write is not lost when scope is cancelled concurrently during in-flight write`() = runTest {
        val dedicatedScope = CoroutineScope(coroutineContext + SupervisorJob())
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val write1Started = CompletableDeferred<Unit>()
        val releaseWrite1 = CompletableDeferred<Unit>()

        val writer = ReadingProgressWriter(scope = dedicatedScope) { snapshot ->
            if (snapshot.charOffset == 10) {
                write1Started.complete(Unit)
                releaseWrite1.await()
            }
            persisted += snapshot
        }

        val p1 = ReadingProgressSnapshot("book-1", 0, 10, TextCoordSpace.SOURCE_TEXT)
        val p2 = ReadingProgressSnapshot("book-1", 0, 99, TextCoordSpace.SOURCE_TEXT)

        writer.submit(p1)
        write1Started.await()
        val barrier = writer.enqueueAndGetBarrier(p2)

        // Cancel scope while p1 is in-flight and p2 is pending -> NonCancellable drainLoop still finishes p2
        dedicatedScope.cancel()
        releaseWrite1.complete(Unit)
        assertEquals(ProgressFlushResult.Succeeded, barrier?.await())

        assertEquals(listOf(p1, p2), persisted)
    }

    @Test
    fun `scope cancelled before unstarted drainLoop dispatches still persists accepted progress without premature wakeup`() = runTest {
        // StandardTestDispatcher queues coroutines without running them until runCurrent/advanceUntilIdle,
        // deterministically reproducing cancellation before drainLoop starts executing.
        val queuedDispatcher = StandardTestDispatcher(testScheduler)
        val dedicatedScope = CoroutineScope(queuedDispatcher + SupervisorJob())
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val releasePersist = CompletableDeferred<Unit>()
        var drainStarted = false

        val writer = ReadingProgressWriter(scope = dedicatedScope) { snapshot ->
            drainStarted = true
            releasePersist.await()
            persisted += snapshot
        }

        val pFinal = ReadingProgressSnapshot("book-1", 2, 512, TextCoordSpace.SOURCE_TEXT)

        // Two concurrent flush waiters synchronously enqueue/attach to the barrier while drainLoop
        // is still queued (not started) on queuedDispatcher.
        val waiter1 = async(start = CoroutineStart.UNDISPATCHED) { writer.flush(pFinal) }
        val waiter2 = async(start = CoroutineStart.UNDISPATCHED) { writer.flush(pFinal) }

        assertFalse("drainLoop must not have started before scope cancellation", drainStarted)
        assertFalse(waiter1.isCompleted)
        assertFalse(waiter2.isCompleted)

        // Cancel scope BEFORE drainLoop executes a single instruction
        dedicatedScope.cancel()

        // Advance scheduler: ATOMIC + NonCancellable drainLoop starts and blocks on releasePersist;
        // neither waiter may wake up prematurely!
        testScheduler.runCurrent()
        assertTrue("ATOMIC drainLoop must still start after scope cancellation", drainStarted)
        assertFalse(waiter1.isCompleted)
        assertFalse(waiter2.isCompleted)
        assertTrue(persisted.isEmpty())

        // Release persist -> both waiters wake with Succeeded and pFinal is durably persisted
        releasePersist.complete(Unit)
        advanceUntilIdle()

        assertEquals(ProgressFlushResult.Succeeded, waiter1.await())
        assertEquals(ProgressFlushResult.Succeeded, waiter2.await())
        assertEquals(listOf(pFinal), persisted)
    }

    @Test
    fun `flush on already-cancelled scope explicitly reports Cancelled instead of Succeeded`() = runTest {
        val dedicatedScope = CoroutineScope(coroutineContext + SupervisorJob())
        dedicatedScope.cancel()

        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val writer = ReadingProgressWriter(scope = dedicatedScope) { snapshot ->
            persisted += snapshot
        }

        val p1 = ReadingProgressSnapshot("book-1", 1, 88, TextCoordSpace.SOURCE_TEXT)
        val result = writer.flush(p1)

        assertTrue(result is ProgressFlushResult.Cancelled)
        assertTrue(persisted.isEmpty())
    }
}
