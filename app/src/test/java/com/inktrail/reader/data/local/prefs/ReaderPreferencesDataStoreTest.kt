package com.inktrail.reader.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.model.ReaderTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPreferencesDataStoreTest {

    @Test
    fun `fresh DataStore defaults to classic Ink and Paper without dynamic color`() = runTest {
        val repository = ReaderPreferencesDataStore(FakePreferencesDataStore())

        val prefs = repository.preferences.first()

        assertFalse(prefs.useDynamicColor)
        assertFalse(prefs.einkMode)
        assertEquals(ReaderTheme.PAPER_WHITE, prefs.theme)
        assertEquals(ReaderTheme.PAPER_WHITE, prefs.preferredPaperTheme)
        assertEquals(ReaderTheme.PAPER_WHITE, prefs.resolvedReaderTheme)
    }

    @Test
    fun `persisted Material You setting and paper theme remain preserved across reads`() = runTest {
        val seededStore = FakePreferencesDataStore(
            preferencesOf(
                booleanPreferencesKey("use_dynamic_color") to true,
                stringPreferencesKey("theme_name") to ReaderTheme.DEEP_NIGHT.name
            )
        )
        val repository = ReaderPreferencesDataStore(seededStore)

        val loaded = repository.preferences.first()

        assertTrue(loaded.useDynamicColor)
        assertEquals(ReaderTheme.DEEP_NIGHT, loaded.theme)
        assertEquals(ReaderTheme.DEEP_NIGHT, loaded.preferredPaperTheme)
        assertEquals(ReaderTheme.DEEP_NIGHT, loaded.resolvedReaderTheme)
    }

    @Test
    fun `toggling einkMode on and off preserves prior non-eink paper theme`() = runTest {
        val repository = ReaderPreferencesDataStore(FakePreferencesDataStore())

        repository.updateTheme(ReaderTheme.PARCHMENT)
        var prefs = repository.preferences.first()
        assertEquals(ReaderTheme.PARCHMENT, prefs.preferredPaperTheme)
        assertEquals(ReaderTheme.PARCHMENT, prefs.resolvedReaderTheme)
        assertFalse(prefs.einkMode)

        repository.updateEinkMode(true)
        prefs = repository.preferences.first()
        assertTrue(prefs.einkMode)
        assertEquals(ReaderTheme.E_INK, prefs.resolvedReaderTheme)
        assertEquals(ReaderTheme.PARCHMENT, prefs.preferredPaperTheme)

        repository.updateEinkMode(false)
        prefs = repository.preferences.first()
        assertFalse(prefs.einkMode)
        assertEquals(ReaderTheme.PARCHMENT, prefs.preferredPaperTheme)
        assertEquals(ReaderTheme.PARCHMENT, prefs.resolvedReaderTheme)
    }

    @Test
    fun `updating paper theme never clears einkMode and E_INK paper write is ignored`() = runTest {
        val repository = ReaderPreferencesDataStore(FakePreferencesDataStore())

        repository.updateTheme(ReaderTheme.OLED_BLACK)
        repository.updateEinkMode(true)

        // Attempt to persist E_INK directly into theme_name must be rejected
        repository.updateTheme(ReaderTheme.E_INK)
        var prefs = repository.preferences.first()
        assertTrue(prefs.einkMode)
        assertEquals(ReaderTheme.OLED_BLACK, prefs.preferredPaperTheme)
        assertEquals(ReaderTheme.E_INK, prefs.resolvedReaderTheme)

        // Updating paper preference while E-Ink is active stores it without disabling global einkMode
        repository.updateTheme(ReaderTheme.EYE_CARE_GREEN)
        prefs = repository.preferences.first()
        assertTrue(prefs.einkMode)
        assertEquals(ReaderTheme.EYE_CARE_GREEN, prefs.preferredPaperTheme)
        assertEquals(ReaderTheme.E_INK, prefs.resolvedReaderTheme)
    }

    @Test
    fun `legacy persisted E_INK theme_name falls back cleanly without breaking E-Ink mode`() = runTest {
        val seededStore = FakePreferencesDataStore(
            preferencesOf(
                stringPreferencesKey("theme_name") to ReaderTheme.E_INK.name,
                booleanPreferencesKey("eink_mode") to true
            )
        )
        val repository = ReaderPreferencesDataStore(seededStore)

        val einkActive = repository.preferences.first()
        assertTrue(einkActive.einkMode)
        assertEquals(ReaderTheme.PAPER_WHITE, einkActive.preferredPaperTheme)
        assertEquals(ReaderTheme.E_INK, einkActive.resolvedReaderTheme)

        repository.updateEinkMode(false)
        val restored = repository.preferences.first()
        assertFalse(restored.einkMode)
        assertEquals(ReaderTheme.PAPER_WHITE, restored.resolvedReaderTheme)
    }

    private class FakePreferencesDataStore(
        initial: Preferences = emptyPreferences()
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        private val mutex = Mutex()

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                val updated = transform(state.value)
                state.value = updated
                updated
            }
    }
}
