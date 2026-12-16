package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.PageSlice
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.cleaner.TextOffsetMapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterLruCacheTest {

    private val cleaner = TextCleaner()

    @Test
    fun `evicts least recently accessed chapter when exceeding max capacity of 3`() {
        val cache = ChapterLruCache(maxCapacity = 3)
        cache.put(entry(0))
        cache.put(entry(1))
        cache.put(entry(2))

        // Touch chapter 0 so chapter 1 becomes the least recently used entry
        val hit = cache.get(0)!!
        assertEquals(hit.rawText.length, hit.offsetMapping.sourceLength)
        assertEquals(hit.cleanedText.length, hit.offsetMapping.displayLength)
        assertTrue(hit.offsetMapping.isIdentity)

        cache.put(entry(3))

        assertEquals(3, cache.size())
        assertNull(cache.peek(1))
        assertEquals(setOf(0, 2, 3), cache.cachedIndices())
    }

    @Test
    fun `cache update replaces mapping atomically with cleanedText when cleaner options change`() {
        val cache = ChapterLruCache(maxCapacity = 3)
        val raw = "我用\r\nKotlin"
        val disabledOpts = TextCleanerOptions(enabled = false)
        val enabledOpts = TextCleanerOptions(enabled = true, fixHardLineBreaks = true, addCjkSpacing = true)

        val disabledRes = cleaner.cleanWithMapping(raw, disabledOpts)
        cache.put(
            CachedChapter(
                chapterIndex = 0,
                title = "第一章",
                rawText = raw,
                cleanedText = disabledRes.text,
                offsetMapping = disabledRes.mapping,
                cleanerOptions = disabledOpts,
                paginationSpec = null,
                pages = listOf(PageSlice(0, 0, disabledRes.text.length, disabledRes.text))
            )
        )
        assertTrue(cache.get(0)!!.offsetMapping.isIdentity)

        val enabledRes = cleaner.cleanWithMapping(raw, enabledOpts)
        cache.put(
            CachedChapter(
                chapterIndex = 0,
                title = "第一章",
                rawText = raw,
                cleanedText = enabledRes.text,
                offsetMapping = enabledRes.mapping,
                cleanerOptions = enabledOpts,
                paginationSpec = null,
                pages = listOf(PageSlice(0, 0, enabledRes.text.length, enabledRes.text))
            )
        )
        val updated = cache.get(0)!!
        assertFalse(updated.offsetMapping.isIdentity)
        assertEquals(raw.length, updated.offsetMapping.sourceLength)
        assertEquals(updated.cleanedText.length, updated.offsetMapping.displayLength)
        assertEquals("我用 Kotlin", updated.cleanedText)
    }

    @Test
    fun `CachedChapter rejects mismatched mapping lengths against rawText or cleanedText`() {
        val wrongSourceMapping = TextOffsetMapping.identity("abc")
        assertThrows(IllegalArgumentException::class.java) {
            CachedChapter(
                chapterIndex = 0,
                title = "第一章",
                rawText = "abcd",
                cleanedText = "abc",
                offsetMapping = wrongSourceMapping,
                cleanerOptions = TextCleanerOptions(),
                paginationSpec = null,
                pages = emptyList()
            )
        }

        val wrongDisplayMapping = TextOffsetMapping.identity("abcd")
        assertThrows(IllegalArgumentException::class.java) {
            CachedChapter(
                chapterIndex = 0,
                title = "第一章",
                rawText = "abcd",
                cleanedText = "abc",
                offsetMapping = wrongDisplayMapping,
                cleanerOptions = TextCleanerOptions(),
                paginationSpec = null,
                pages = emptyList()
            )
        }
    }

    private fun entry(index: Int): CachedChapter {
        val text = "clean-$index"
        return CachedChapter(
            chapterIndex = index,
            title = "第${index + 1}章",
            rawText = text,
            cleanedText = text,
            offsetMapping = TextOffsetMapping.identity(text),
            cleanerOptions = TextCleanerOptions(enabled = false),
            paginationSpec = null,
            pages = listOf(PageSlice(0, 0, text.length, text))
        )
    }
}
