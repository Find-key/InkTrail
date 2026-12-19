package com.inktrail.reader.engine.converter

import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker
import org.junit.Assert.assertEquals
import org.junit.Test

class ChineseScriptConverterTest {

    @Test
    fun `mapped conversion preserves style boundaries and image names under every cleaner flag`() {
        val cleaner = TextCleaner()
        val marker = InlineImageMarker.encode("插圖1.jpg", 1081, 1600)
        val styled = InlineStyleMarker.bold("歡迎") + InlineStyleMarker.italic("ABC") + "來到。"
        val raw = "\uFEFF\r\n$styled\r\n$marker"
        for (flags in 0..31) {
            val options = TextCleanerOptions(
                enabled = flags and 1 != 0,
                mergeBlankLines = flags and 2 != 0,
                fixHardLineBreaks = flags and 4 != 0,
                addCjkSpacing = flags and 8 != 0,
                normalizeParagraphIndent = flags and 16 != 0,
                chineseConversionMode = ChineseConversionMode.TO_SIMPLIFIED
            )
            val result = cleaner.cleanWithMapping(raw, options)
            assertEquals(cleaner.clean(raw, options), result.text)
            assertEquals(marker, result.text.substringAfterLast('\n'))
            val gap = if (options.enabled && options.addCjkSpacing) " " else ""
            val expected = InlineStyleMarker.bold("欢迎") + gap + InlineStyleMarker.italic("ABC") + gap + "来到。"
            assertEquals(true, result.text.contains(expected))
            val start = result.text.indexOf("欢迎")
            val source = result.mapping.displayRangeToSource(start, start + 2)
            assertEquals("歡迎", raw.substring(source.start, source.endExclusive))
        }
    }

    @Test
    fun `converts traditional to simplified and vice versa while preserving length`() {
        val trad = "為美好的世界獻上祝福！歡迎來到異世界。"
        val simp = ChineseScriptConverter.convert(trad, ChineseConversionMode.TO_SIMPLIFIED)
        assertEquals("为美好的世界献上祝福！欢迎来到异世界。", simp)
        assertEquals(trad.length, simp.length)

        val backToTrad = ChineseScriptConverter.convert(simp, ChineseConversionMode.TO_TRADITIONAL)
        assertEquals("爲美好的世界獻上祝福！歡迎來到異世界。", backToTrad)
        assertEquals(simp.length, backToTrad.length)

        assertEquals(trad, ChineseScriptConverter.convert(trad, ChineseConversionMode.NONE))
    }

    @Test
    fun `preserves inline image markers and emphasis sentinels`() {
        val marker = InlineImageMarker.encode("插圖1.jpg", 1081, 1600)
        val styled = "${InlineStyleMarker.ESCAPE}B體上${InlineStyleMarker.ESCAPE}b的衣物"
        val input = "$styled\n$marker"

        val converted = TextCleaner().clean(
            input,
            TextCleanerOptions(
                enabled = true,
                chineseConversionMode = ChineseConversionMode.TO_SIMPLIFIED
            )
        )
        val lines = converted.split('\n')
        assertEquals("${InlineStyleMarker.ESCAPE}B体上${InlineStyleMarker.ESCAPE}b的衣物", lines[0])
        assertEquals(marker, lines[1])
    }
}
