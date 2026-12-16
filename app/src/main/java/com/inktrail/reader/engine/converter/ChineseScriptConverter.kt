package com.inktrail.reader.engine.converter

import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

enum class ChineseConversionMode(val displayName: String) {
    NONE("保持原文"),
    TO_SIMPLIFIED("繁转简"),
    TO_TRADITIONAL("简转繁");

    companion object {
        fun fromName(name: String?): ChineseConversionMode =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * Pure-Kotlin 1-to-1 Simplified/Traditional Chinese character converter.
 *
 * Uses length-preserving character mappings so chapter character offsets,
 * reading anchors, and highlight intervals remain strictly aligned across modes.
 * Preserves [InlineImageMarker] lines and [InlineStyleMarker] sentinels verbatim.
 */
object ChineseScriptConverter {

    private val t2sTable: CharArray by lazy { loadTable("/converter/t2s_chars.txt") }
    private val s2tTable: CharArray by lazy { loadTable("/converter/s2t_chars.txt") }

    fun convert(text: String, mode: ChineseConversionMode): String {
        if (mode == ChineseConversionMode.NONE || text.isEmpty()) return text
        val table = when (mode) {
            ChineseConversionMode.NONE -> return text
            ChineseConversionMode.TO_SIMPLIFIED -> t2sTable
            ChineseConversionMode.TO_TRADITIONAL -> s2tTable
        }

        if (InlineImageMarker.containsMarker(text)) {
            return text.split('\n').joinToString("\n") { line ->
                if (InlineImageMarker.isMarker(line)) line else convertPlain(line, table)
            }
        }
        return convertPlain(text, table)
    }

    private fun convertPlain(text: String, table: CharArray): String {
        var out: CharArray? = null
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == InlineStyleMarker.ESCAPE && i + 1 < text.length) {
                i += 2
                continue
            }
            val code = ch.code
            if (code in CJK_START..CJK_END) {
                val mapped = table[code - CJK_START]
                if (mapped != '\u0000' && mapped != ch) {
                    if (out == null) {
                        out = text.toCharArray()
                    }
                    out[i] = mapped
                }
            }
            i++
        }
        return if (out == null) text else String(out)
    }

    private fun loadTable(resourcePath: String): CharArray {
        val table = CharArray(CJK_END - CJK_START + 1)
        val stream = ChineseScriptConverter::class.java.getResourceAsStream(resourcePath)
            ?: return table
        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
            reader.forEachLine { line ->
                if (line.length >= 2) {
                    val src = line[0].code
                    val dst = line[1]
                    if (src in CJK_START..CJK_END) {
                        table[src - CJK_START] = dst
                    }
                }
            }
        }
        return table
    }

    private const val CJK_START = 0x4E00
    private const val CJK_END = 0x9F9F
}
