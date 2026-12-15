package com.inktrail.reader.engine.importer

import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Decompresses and flattens a legacy MOBI (v6 / PalmDoc) book into plain-text chapters.
 *
 * Supported: uncompressed (compression = 1) and PalmDoc LZ77 (compression = 2).
 * HUFF/CDIC-compressed (compression = 17480) and DRM-protected books are rejected with a clear
 * message rather than producing garbage.
 *
 * Pure Kotlin, JVM-testable: works on a [File].
 */
class MobiExtractor {

    fun extract(mobiFile: File, imageOutputDir: File): ExtractedBook {
        imageOutputDir.mkdirs()
        val bytes = mobiFile.readBytes()
        if (bytes.size < 78) {
            throw InvalidRichBookException("MOBI 文件过小，无法解析")
        }
        if (String(bytes, 60, 8, Charsets.US_ASCII) != "BOOKMOBI") {
            throw InvalidRichBookException("不是有效的 MOBI 文件（缺少 BOOKMOBI 标识）")
        }

        val recordCount = readU16(bytes, 76)
        val recordOffsets = LongArray(recordCount + 1)
        for (i in 0 until recordCount) {
            recordOffsets[i] = readU32(bytes, 78 + i * 8).toLong()
        }
        recordOffsets[recordCount] = bytes.size.toLong()

        if (recordCount < 2) throw InvalidRichBookException("MOBI 记录数异常")

        // Record 0 = PalmDOC header + MOBI header.
        val rec0Start = recordOffsets[0].toInt()
        val rec0End = recordOffsets[1].toInt()
        if (rec0Start >= rec0End || rec0End > bytes.size) {
            throw InvalidRichBookException("MOBI 头部记录损坏")
        }
        val compression = readU16(bytes, rec0Start)
        val textRecordCount = readU16(bytes, rec0Start + 8)
        val encryption = readU16(bytes, rec0Start + 12)
        if (encryption != 0) {
            throw InvalidRichBookException("该 MOBI 文件受 DRM 保护，暂不支持导入")
        }

        // MOBI header (if present) carries encoding and full-name.
        val mobiHeaderOffset = rec0Start + 16
        val hasMobiHeader = mobiHeaderOffset + 4 <= rec0End &&
            String(bytes, mobiHeaderOffset, 4, Charsets.US_ASCII) == "MOBI"
        val textEncoding = if (hasMobiHeader) readU32(bytes, mobiHeaderOffset + 12) else 65001L
        val charset = if (textEncoding == 1252L) "windows-1252" else "UTF-8"

        if (compression != 1 && compression != 2) {
            throw InvalidRichBookException(
                "该 MOBI 使用了暂不支持的压缩格式（compression=$compression），" +
                    "请先用 Calibre 转换为 EPUB 再导入"
            )
        }

        val out = ByteArrayOutputStream()
        val firstText = 1
        val lastText = minOf(1 + textRecordCount, recordCount)
        for (i in firstText until lastText) {
            val start = recordOffsets[i].toInt()
            val end = recordOffsets[i + 1].toInt()
            if (start < 0 || end > bytes.size || start >= end) continue
            val record = bytes.copyOfRange(start, end)
            val plain = if (compression == 1) record else palmDocDecompress(record)
            out.write(plain)
        }

        var html = String(out.toByteArray(), charsetOf(charset))

        // Legacy MOBI images live in the records that follow the text records and are referenced
        // from HTML as <img recindex="00001">. The MOBI header (offset 0x6C) stores absolute record
        // indices into the PDB record table, so recindex N maps to recordOffsets[firstImage + N - 1].
        val images = LinkedHashMap<String, File>()
        if (hasMobiHeader) {
            val mm = mobiHeaderOffset
            val firstImageRecord = readU32(bytes, mm + 0x6C).toInt()
            val exthFlags = readU32(bytes, mm + 0x80)
            val hasExth = (exthFlags and 0x40L) != 0L
            val imageRecords = if (firstImageRecord in 1 until recordCount) {
                firstImageRecord
            } else if (hasExth) {
                // Fall back to scanning past the text records for image signatures.
                firstText + textRecordCount
            } else {
                0
            }

            if (imageRecords in 1 until recordCount) {
                val byIndex = HashMap<Int, ImageEntry>()
                var recIdx = imageRecords
                while (recIdx < recordCount) {
                    val start = recordOffsets[recIdx].toInt()
                    val end = recordOffsets[recIdx + 1].toInt()
                    if (start < 0 || end > bytes.size || start >= end) {
                        recIdx++
                        continue
                    }
                    val ext = sniffImageExt(bytes, start, end) ?: run { recIdx++; continue }
                    val recindex = recIdx - imageRecords + 1
                    val fileName = InlineImageMarker.sanitizeFileName(
                        rawPath = "mobi_$recindex.$ext",
                        fallbackIndex = recindex
                    )
                    val target = File(imageOutputDir, fileName)
                    run {
                        target.writeBytes(bytes.copyOfRange(start, end))
                    }
                    if (target.exists()) {
                        val dims = ImageDimensionSniffer.sniff(bytes.copyOfRange(start, end))
                        byIndex[recindex] = ImageEntry(
                            fileName = fileName,
                            widthPx = dims?.width ?: 0,
                            heightPx = dims?.height ?: 0
                        )
                        images[fileName] = target
                    }
                    recIdx++
                }

                if (byIndex.isNotEmpty()) {
                    html = replaceMobiImageTags(html, byIndex)
                }
            }
        }

        val chapters = splitMobiChapters(html)
        if (chapters.isEmpty()) {
            throw InvalidRichBookException("MOBI 中未解析到正文内容")
        }
        return ExtractedBook(
            chapters = chapters,
            images = images,
            coverImageFile = images.values.firstOrNull()
        )
    }

    /** Rewrites <img recindex="N"> into inline image placeholder lines. */
    private data class ImageEntry(val fileName: String, val widthPx: Int, val heightPx: Int)

    private fun replaceMobiImageTags(html: String, byIndex: Map<Int, ImageEntry>): String {
        val regex = Regex(
            pattern = """<img\b[^>]*recindex\s*=\s*["']?0*(\d+)["']?[^>]*>""",
            option = RegexOption.IGNORE_CASE
        )
        return regex.replace(html) { match ->
            val idx = match.groupValues[1].toIntOrNull()
            val entry = idx?.let { byIndex[it] }
            if (entry != null) {
                val marker = InlineImageMarker.encode(
                    fileName = entry.fileName,
                    widthPx = entry.widthPx,
                    heightPx = entry.heightPx
                )
                "\n$marker\n"
            } else {
                "\n"
            }
        }
    }

    private fun sniffImageExt(bytes: ByteArray, start: Int, end: Int): String? {
        if (end - start < 8) return null
        val isPng = (bytes[start].toInt() and 0xFF) == 0x89 &&
            bytes[start + 1] == 0x50.toByte() && bytes[start + 2] == 0x4E.toByte()
        if (isPng) return "png"
        if (bytes[start] == 0xFF.toByte() && bytes[start + 1] == 0xD8.toByte()) return "jpg"
        if (bytes[start] == 'G'.code.toByte() && bytes[start + 1] == 'I'.code.toByte()) return "gif"
        if (end - start > 12 &&
            bytes[start] == 'R'.code.toByte() && bytes[start + 1] == 'I'.code.toByte() &&
            bytes[start + 8] == 'W'.code.toByte() && bytes[start + 9] == 'E'.code.toByte()
        ) return "webp"
        return null
    }

    private fun charsetOf(name: String) = try {
        java.nio.charset.Charset.forName(name)
    } catch (_: Exception) {
        Charsets.UTF_8
    }

    /** PalmDoc LZ77 decompression. */
    private fun palmDocDecompress(record: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(record.size * 4)
        var i = 0
        while (i < record.size) {
            val c = record[i].toInt() and 0xFF
            i++
            when {
                c == 0x00 -> out.write(0)
                c in 0x01..0x08 -> {
                    repeat(c) {
                        if (i < record.size) { out.write(record[i].toInt() and 0xFF); i++ }
                    }
                }
                c <= 0x7F -> out.write(c)
                c in 0x80..0xBF -> {
                    if (i >= record.size) break
                    val next = record[i].toInt() and 0xFF
                    i++
                    val pair = (c shl 8) or next
                    val distance = (pair shr 3) and 0x07FF
                    val length = (pair and 0x07) + 3
                    copyBack(out, distance, length)
                }                else -> {
                    // 0xC0..0xFF: one space followed by a literal.
                    out.write(' '.code)
                    out.write(c xor 0x80)
                }
            }
        }
        return out.toByteArray()
    }

    private fun copyBack(out: ByteArrayOutputStream, distance: Int, length: Int) {
        if (distance <= 0) return
        repeat(length) {
            val current = out.toByteArray()
            val src = current.size - distance
            if (src < 0) return@repeat
            out.write(current[src].toInt() and 0xFF)
        }
    }

    private fun splitMobiChapters(html: String): List<ExtractedChapter> {
        var body = html
        body = body.replace(Regex("""<head\b.*?</head>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        body = body.replace(Regex("""<style\b.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        body = body.replace(Regex("""<script\b.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        // Split on filepos / pagebreak anchors and heading tags as chapter boundaries.
        val boundaries = Regex("""<mbp:pagebreak\b[^>]*>|</?(?:h1|h2|h3|h4)\b[^>]*>""", RegexOption.IGNORE_CASE)
        val sections = ArrayList<ExtractedChapter>()
        var cursor = 0
        var pendingTitle: String? = null

        val matches = boundaries.findAll(body).toList()
        if (matches.isEmpty()) {
            val text = htmlToText(body)
            if (text.isNotBlank()) sections += ExtractedChapter("正文", text)
            return sections
        }

        matches.forEachIndexed { idx, m ->
            val segmentStart = if (idx == 0) 0 else cursor
            val segmentEnd = if (idx == 0) m.range.first else m.range.first
            if (idx > 0) {
                val segment = body.substring(segmentStart, segmentEnd)
                val title = pendingTitle ?: headingOf(body, m.range.first) ?: "第 ${sections.size + 1} 节"
                val text = htmlToText(segment)
                if (text.isNotBlank()) sections += ExtractedChapter(title, text)
            }
            cursor = m.range.last + 1
            pendingTitle = headingOf(body, m.range.first)
        }
        val tail = body.substring(cursor.coerceAtMost(body.length))
        val tailText = htmlToText(tail)
        if (tailText.isNotBlank()) {
            sections += ExtractedChapter(pendingTitle ?: "第 ${sections.size + 1} 节", tailText)
        }
        return sections
    }

    private fun headingOf(html: String, at: Int): String? {
        val end = minOf(html.length, at + 400)
        val window = html.substring(at, end)
        val m = Regex("""<h[1-4][^>]*>(.*?)</h[1-4]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(window) ?: return null
        val cleaned = m.groupValues[1].replace(Regex("<[^>]+>"), "").trim()
        return cleaned.ifBlank { null }
    }

    private fun htmlToText(html: String): String {
        var body = html
        body = body.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        body = body.replace(Regex("""</(p|div|h[1-6]|li|blockquote|tr)>""", RegexOption.IGNORE_CASE), "\n\n")
        body = body.replace(Regex("""<[^>]+>"""), "")
        val unified = body.replace("\r\n", "\n").replace('\r', '\n')
        val lines = unified.split('\n').map { it.replace('\u00A0', ' ').trimEnd() }
        val out = ArrayList<String>(lines.size)
        var blankRun = 0
        lines.forEach { line ->
            if (line.isBlank()) {
                blankRun++
                if (blankRun <= 1) out += ""
            } else {
                blankRun = 0
                out += line
            }
        }
        return out.joinToString("\n").trim('\n')
    }

    private fun readU16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or
            ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or
            (b[off + 3].toLong() and 0xFF)
}
