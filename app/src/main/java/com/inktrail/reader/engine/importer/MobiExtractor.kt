package com.inktrail.reader.engine.importer

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset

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

    fun extract(mobiFile: File, imageOutputDir: File, emit: (RichTextChunk) -> Unit): ExtractedBook =
        RandomAccessFile(mobiFile, "r").use { file ->
            val size = file.length()
            if (size < 78) throw InvalidRichBookException("MOBI 文件过小，无法解析")
            file.seek(60)
            val signature = ByteArray(8).also(file::readFully).toString(Charsets.US_ASCII)
            if (signature != "BOOKMOBI") throw InvalidRichBookException("不是有效的 MOBI 文件（缺少 BOOKMOBI 标识）")
            file.seek(76)
            val count = file.readUnsignedShort()
            if (count < 2 || size < 78 + count * 8) throw InvalidRichBookException("MOBI 记录数异常")
            val offsets = LongArray(count + 1)
            for (i in 0 until count) {
                offsets[i] = file.readInt().toLong() and 0xffffffffL
                file.skipBytes(4)
            }
            offsets[count] = size
            if (offsets[0] < 78 + count * 8 || offsets[1] - offsets[0] < 16 ||
                (0 until count).any { offsets[it] > offsets[it + 1] }
            ) throw InvalidRichBookException("MOBI 记录偏移损坏")

            file.seek(offsets[0])
            val header = ByteArray(minOf(148L, offsets[1] - offsets[0]).toInt()).also(file::readFully)
            val compression = readU16(header, 0)
            val textCount = readU16(header, 8)
            if (textCount !in 1 until count) throw InvalidRichBookException("MOBI 正文记录数异常")
            if (readU16(header, 12) != 0) throw InvalidRichBookException("该 MOBI 文件受 DRM 保护，暂不支持导入")
            if (compression !in 1..2) {
                throw InvalidRichBookException("该 MOBI 使用了暂不支持的压缩格式（compression=$compression），请先转换为 EPUB")
            }
            val hasMobi = header.size >= 32 && String(header, 16, 4, Charsets.US_ASCII) == "MOBI"
            val charset = if (hasMobi && readU32(header, 28) == 1252L) Charset.forName("windows-1252") else Charsets.UTF_8
            val firstImage = if (hasMobi && header.size >= 128) readU32(header, 16 + 0x6C).toInt() else 0
            val hasExth = hasMobi && header.size >= 148 && (readU32(header, 16 + 0x80) and 0x40L) != 0L
            val imageStart = when {
                firstImage in (textCount + 1) until count -> firstImage
                hasExth -> textCount + 1
                else -> count
            }
            imageOutputDir.mkdirs()
            val images = LinkedHashMap<String, File>()
            val markers = HashMap<Int, String>()
            val buffer = ByteArray(32 * 1024)
            for (i in imageStart until count) {
                val length = offsets[i + 1] - offsets[i]
                if (length < 8) continue
                file.seek(offsets[i])
                val n = minOf(length, buffer.size.toLong()).toInt()
                file.readFully(buffer, 0, n)
                val ext = sniffImageExt(buffer, 0, n) ?: continue
                val index = i - imageStart + 1
                val target = File(imageOutputDir, "mobi_$index.$ext")
                target.outputStream().use { out ->
                    out.write(buffer, 0, n)
                    var left = length - n
                    while (left > 0) {
                        val chunk = minOf(left, buffer.size.toLong()).toInt()
                        file.readFully(buffer, 0, chunk)
                        out.write(buffer, 0, chunk)
                        left -= chunk
                    }
                }
                images[target.name] = target
                markers[index] = ImageDimensionSniffer.markerFor(target)
            }

            val recIndex = Regex("""\brecindex\s*=\s*["']?0*(\d+)""", RegexOption.IGNORE_CASE)
            val parser = RichTextStream(
                fallbackTitle = "正文",
                splitHeadings = true,
                image = { tag -> recIndex.find(tag)?.groupValues?.get(1)?.toIntOrNull()?.let(markers::get) },
                emit = emit
            )
            // One decoder spans all records: UTF-8 characters and HTML tags may straddle records.
            file.seek(offsets[1])
            val input = TextRecords(file, offsets, textCount, compression == 2)
            if (!input.reader(charset).use(parser::read)) throw InvalidRichBookException("MOBI 中未解析到正文内容")
            ExtractedBook(images, images.values.firstOrNull())
        }

    private class TextRecords(
        private val file: RandomAccessFile,
        private val offsets: LongArray,
        private val count: Int,
        private val compressed: Boolean
    ) : InputStream() {
        private var next = 1
        private var pos = 0
        private var end = 0
        private val plain = ByteArray(64 * 1024)

        override fun read(): Int = if (ready()) plain[pos++].toInt() and 255 else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!ready()) return -1
            val n = minOf(len, end - pos)
            plain.copyInto(b, off, pos, pos + n)
            pos += n
            return n
        }

        private fun ready(): Boolean {
            while (pos == end) {
                if (next > count) return false
                pos = 0
                end = 0
                if (!compressed) {
                    val n = minOf(offsets[count + 1] - file.filePointer, plain.size.toLong()).toInt()
                    if (n == 0) return false
                    file.readFully(plain, 0, n)
                    end = n
                } else {
                    val size = offsets[next + 1] - offsets[next]
                    if (size > 128 * 1024) throw InvalidRichBookException("PalmDoc 压缩记录过大")
                    val record = ByteArray(size.toInt()).also(file::readFully)
                    decompress(record)
                    next++
                }
            }
            return true
        }

        private fun put(value: Byte) {
            if (end == plain.size) throw InvalidRichBookException("PalmDoc 解压记录过大")
            plain[end++] = value
        }

        // PalmDoc back-references are local to a record and may overlap the output cursor.
        private fun decompress(record: ByteArray) {
            var i = 0
            while (i < record.size) {
                val c = record[i++].toInt() and 255
                when (c) {
                    in 1..8 -> repeat(minOf(c, record.size - i)) { put(record[i++]) }
                    in 0x80..0xbf -> {
                        if (i == record.size) break
                        val pair = (c shl 8) or (record[i++].toInt() and 255)
                        val distance = (pair shr 3) and 0x7ff
                        if (distance in 1..end) repeat((pair and 7) + 3) { put(plain[end - distance]) }
                    }
                    in 0xc0..0xff -> {
                        put(32)
                        put((c xor 0x80).toByte())
                    }
                    else -> put(c.toByte())
                }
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

    private fun readU16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or
            ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or
            (b[off + 3].toLong() and 0xFF)
}
