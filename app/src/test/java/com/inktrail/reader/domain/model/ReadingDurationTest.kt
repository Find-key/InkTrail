package com.inktrail.reader.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingDurationTest {

    @Test
    fun `formatReadingDuration formats seconds minutes and hours cleanly`() {
        assertEquals("0 分钟", formatReadingDuration(0L))
        assertEquals("0 分钟", formatReadingDuration(-10L))
        assertEquals("不足 1 分钟", formatReadingDuration(25L))
        assertEquals("1 分钟", formatReadingDuration(60L))
        assertEquals("45 分钟", formatReadingDuration(45 * 60L + 30L))
        assertEquals("1 小时", formatReadingDuration(3600L))
        assertEquals("2 小时 15 分钟", formatReadingDuration(2 * 3600L + 15 * 60L))
    }
}
