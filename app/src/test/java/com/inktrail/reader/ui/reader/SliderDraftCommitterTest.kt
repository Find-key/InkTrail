package com.inktrail.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SliderDraftCommitterTest {

    @Test
    fun `drag updates local preview without committing until drag ends`() {
        val committer = SliderDraftCommitter(18f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(20f)
        committer.onDragChange(22f)
        committer.onDragChange(24f)

        assertEquals(24f, committer.displayValue)
        assertEquals(18f, committer.externalValue)
        assertEquals(emptyList<Float>(), commits)

        committer.onDragEnd { commits.add(it) }

        assertEquals(listOf(24f), commits)
        // Draft stays active until external DataStore emits the committed value
        assertEquals(24f, committer.displayValue)

        committer.onExternalUpdate(24f)
        assertEquals(24f, committer.externalValue)
        assertNull(committer.draft)
        assertEquals(24f, committer.displayValue)
    }

    @Test
    fun `dragging back to original value does not trigger redundant commit`() {
        val committer = SliderDraftCommitter(1.6f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(2.0f)
        committer.onDragChange(1.6f)
        committer.onDragEnd { commits.add(it) }

        assertEquals(emptyList<Float>(), commits)
        assertNull(committer.draft)
        assertEquals(1.6f, committer.displayValue)
    }

    @Test
    fun `newer external preference clears stale draft so local preview never overwrites it`() {
        val committer = SliderDraftCommitter(20)
        val commits = mutableListOf<Int>()

        // User starts dragging locally
        committer.onDragChange(28)
        assertEquals(28, committer.displayValue)

        // Newer external preference arrives (e.g., from another control or DataStore sync)
        committer.onExternalUpdate(24)

        assertEquals(24, committer.externalValue)
        assertNull(committer.draft)
        assertEquals(24, committer.displayValue)

        // Subsequent drag end from stale drag must NOT commit the overwritten draft
        committer.onDragEnd { commits.add(it) }
        assertEquals(emptyList<Int>(), commits)
    }

    @Test
    fun `same external emission during active drag does not clobber in-progress preview`() {
        val committer = SliderDraftCommitter(0.5f)

        committer.onDragChange(0.8f)
        // Unrelated preference change causes recomposition with the same external brightness
        committer.onExternalUpdate(0.5f)

        assertEquals(0.8f, committer.displayValue)
        assertEquals(0.8f, committer.draft)
    }

    @Test
    fun `brightness follow-system (-1f) to explicit 0_5f commits once`() {
        val committer = SliderDraftCommitter(-1f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(0.5f)
        committer.onDragEnd { commits.add(it) }

        assertEquals(listOf(0.5f), commits)
    }

    @Test
    fun `drag cancel discards draft restores externalValue and never commits`() {
        val committer = SliderDraftCommitter(18f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(26f)
        assertEquals(26f, committer.displayValue)

        committer.onDragCancel()

        assertNull(committer.draft)
        assertEquals(18f, committer.displayValue)
        committer.onDragEnd { commits.add(it) }
        assertEquals(emptyList<Float>(), commits)
    }

    @Test
    fun `drag cancel after external update retains newer externalValue`() {
        val committer = SliderDraftCommitter(18f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(26f)
        committer.onExternalUpdate(22f)
        committer.onDragCancel()

        assertNull(committer.draft)
        assertEquals(22f, committer.externalValue)
        assertEquals(22f, committer.displayValue)
        assertEquals(emptyList<Float>(), commits)
    }

    @Test
    fun `can preview and commit normally after drag cancel`() {
        val committer = SliderDraftCommitter(-1f)
        val commits = mutableListOf<Float>()

        committer.onDragChange(0.7f)
        committer.onDragCancel()
        assertEquals(-1f, committer.displayValue)

        committer.onDragChange(0.8f)
        committer.onDragEnd { commits.add(it) }
        assertEquals(listOf(0.8f), commits)
        assertEquals(0.8f, committer.displayValue)
    }
}
