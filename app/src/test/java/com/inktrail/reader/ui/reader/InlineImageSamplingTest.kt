package com.inktrail.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class InlineImageSamplingTest {
    @Test
    fun `fit downsampling respects the limiting dimension and pixel cap`() {
        assertEquals(1, inlineImageSampleSize(600, 800, 1080, 1440))
        assertEquals(8, inlineImageSampleSize(8000, 1000, 1000, 1200))
        assertEquals(8, inlineImageSampleSize(1000, 8000, 1200, 1000))
        assertEquals(4, inlineImageSampleSize(8192, 8192, 8192, 8192))
    }
}
