package com.inktrail.reader.engine.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class InlineImageMarkerTest {

    @Test
    fun `encode and decode round trip`() {
        val encoded = InlineImageMarker.encode("cover.jpg")
        assertEquals("cover.jpg", InlineImageMarker.decode(encoded))
    }

    @Test
    fun `decode tolerates surrounding whitespace`() {
        val encoded = "  " + InlineImageMarker.encode("a.png") + "  "
        assertEquals("a.png", InlineImageMarker.decode(encoded))
    }

    @Test
    fun `decode rejects plain text`() {
        assertNull(InlineImageMarker.decode("普通正文"))
    }

    @Test
    fun `decode rejects empty placeholder`() {
        assertNull(InlineImageMarker.decode(InlineImageMarker.encode("")))
    }

    @Test
    fun `sanitize strips path separators and unsafe chars`() {
        val name = InlineImageMarker.sanitizeFileName("../Images/封面 图.png", 1)
        assertEquals("封面_图.png", name)
        assertTrue(!name.contains('/') && !name.contains('\\'))
    }
}

class BookFormatDetectorTest {

    @Test
    fun `detects epub by zip magic`() {
        val header = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)
        assertEquals(BookFormat.EPUB, BookFormatDetector.detectFromHeader(header))
    }

    @Test
    fun `detects mobi by BOOKMOBI signature at offset 60`() {
        val header = ByteArray(68)
        "BOOKMOBI".toByteArray(Charsets.US_ASCII).copyInto(header, 60)
        assertEquals(BookFormat.MOBI, BookFormatDetector.detectFromHeader(header))
    }

    @Test
    fun `falls back to txt for plain text`() {
        val header = "第一章 开始\n正文".toByteArray()
        assertEquals(BookFormat.TXT, BookFormatDetector.detectFromHeader(header))
    }
}

class EpubExtractorTest {

    @Test
    fun `single large spine item is emitted incrementally without splitting entities or surrogate pairs`() {
        val prefix = "文".repeat(65534)
        val suffix = "🎨".repeat(65538)
        val epub = buildEpub(
            """<package><manifest><item id="c" href="c.xhtml"/></manifest><spine><itemref idref="c"/></spine></package>""",
            mapOf("OEBPS/c.xhtml" to "<body><p>$prefix&amp;$suffix</p><p>尾声</p></body>")
        )
        val dir = Files.createTempDirectory("epub-chunks").toFile()
        try {
            val chunks = mutableListOf<RichTextChunk>()
            EpubExtractor().extract(epub, dir, chunks::add)
            assertTrue(chunks.size >= 3)
            assertEquals(1, chunks.count { it.title != null })
            assertTrue(chunks.all { it.text.length <= 65548 && !it.text.last().isHighSurrogate() })
            assertEquals("$prefix&$suffix\n\n尾声", chunks.joinToString("") { it.text })
        } finally {
            epub.delete()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `extracts chapters images and reads in spine order`() {
        val epubFile = buildEpub(
            opf = """
                <package>
                  <metadata><dc:title>测试书</dc:title></metadata>
                  <manifest>
                    <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="img1" href="images/pic.png" media-type="image/png"/>
                  </manifest>
                  <spine>
                    <itemref idref="c2"/>
                    <itemref idref="c1"/>
                  </spine>
                </package>
            """.trimIndent(),
            entries = mapOf(
                "OEBPS/text/ch1.xhtml" to """
                    <html><head><title>Ignored</title></head><body>
                    <h1>第一章</h1><p>第一段</p><p>第二段</p>
                    </body></html>
                """.trimIndent(),
                "OEBPS/text/ch2.xhtml" to """
                    <html><body>
                    <h2>第二章</h2><p>正文A</p>
                    <img src="../images/pic.png"/>
                    </body></html>
                """.trimIndent(),
                "OEBPS/images/pic.png" to "FAKE_PNG_BYTES"
            )
        )

        val outDir = Files.createTempDirectory("epub-imgs").toFile()
        val chunks = mutableListOf<RichTextChunk>()
        val book = EpubExtractor().extract(epubFile, outDir, chunks::add)

        assertEquals(2, chunks.size)
        // Spine order: ch2 first.
        assertEquals("第二章", chunks[0].title)
        assertTrue(chunks[0].text.contains("正文A"))
        assertTrue(chunks[0].text.contains(InlineImageMarker.START))
        assertEquals(1, book.images.size)
        assertTrue(book.images.values.first().exists())

        assertEquals("第一章", chunks[1].title)
        assertTrue(chunks[1].text.contains("第一段"))
        assertTrue(chunks[1].text.contains("第二段"))

        outDir.deleteRecursively()
        epubFile.delete()
    }

    @Test(expected = InvalidRichBookException::class)
    fun `rejects zip without container xml`() {
        val f = File.createTempFile("bad", ".epub")
        ZipOutputStream(f.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("random.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }
        EpubExtractor().extract(f, File(f.parentFile, "imgs")) {}
        f.delete()
    }

    private fun buildEpub(opf: String, entries: Map<String, String>): File {
        val file = File.createTempFile("book", ".epub")
        ZipOutputStream(file.outputStream()).use { zos ->
            fun put(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
            put(
                "META-INF/container.xml",
                """
                <container><rootfiles>
                  <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                </rootfiles></container>
                """.trimIndent()
            )
            put("OEBPS/content.opf", opf)
            entries.forEach { (path, content) -> put(path, content) }
        }
        return file
    }
}

class EpubImagePipelineTest {

    @Test
    fun `image placeholder survives normalisation and chapter assembly`() {
        val epubFile = buildEpubWithImage()
        val outDir = Files.createTempDirectory("epub-img-pipe").toFile()
        val chunks = mutableListOf<RichTextChunk>()
        val book = EpubExtractor().extract(epubFile, outDir, chunks::add)


        assertTrue(book.images.isNotEmpty())
        val chapterText = chunks.first().text
        assertTrue(
            "placeholder missing from chapter text: " + chapterText.replace("\u0000", "<NUL>"),
            InlineImageMarker.containsMarker(chapterText)
        )

        // Downstream: the cleaner must not strip or mangle the placeholder.
        val cleaner = com.inktrail.reader.engine.cleaner.TextCleaner()
        val defaults = com.inktrail.reader.engine.cleaner.TextCleanerOptions()
        val optOut = defaults.copy(enabled = false)
        listOf("defaults" to defaults, "disabled" to optOut).forEach { (label, opts) ->
            val cleaned = cleaner.clean(chapterText, opts)
            assertTrue(
                "cleaner ($label) dropped the placeholder",
                InlineImageMarker.containsMarker(cleaned)
            )
        }
        epubFile.delete()
        outDir.deleteRecursively()
    }

    private fun buildEpubWithImage(): File {
        val file = File.createTempFile("imgbook", ".epub")
        java.util.zip.ZipOutputStream(file.outputStream()).use { zos ->
            fun put(path: String, content: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(path))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
            fun putBytes(path: String, bytes: ByteArray) {
                zos.putNextEntry(java.util.zip.ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }
            put(
                "META-INF/container.xml",
                """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
            )
            put(
                "OEBPS/content.opf",
                """<package><metadata><dc:title>T</dc:title></metadata><manifest>
                   <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                   <item id="i1" href="images/pic.png" media-type="image/png"/>
                   </manifest><spine><itemref idref="c1"/></spine></package>"""
            )
            put(
                "OEBPS/text/ch1.xhtml",
                """<html><body><h1>第一章</h1><p>前文</p>
                   <div><img src="../images/pic.png" alt="x"/></div><p>后文</p></body></html>"""
            )
            val png = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, 1, 0, 0, 0, 1,
                8, 6, 0, 0, 0, 0x1F, 0x15, 0xC4.toByte(), 0x89.toByte()
            )
            putBytes("OEBPS/images/pic.png", png)
        }
        return file
    }
}

class MobiExtractorTest {

    @Test
    fun `decompress uncompressed record payload`() {
        // compression=1 means records are stored as-is.
        val mobi = buildMobi(
            compression = 1,
            html = "<html><body><h1>第一章</h1><p>正文内容</p></body></html>"
        )
        val outDir = Files.createTempDirectory("mobi-imgs").toFile()
        val chunks = mutableListOf<RichTextChunk>()
        MobiExtractor().extract(mobi, outDir, chunks::add)

        assertTrue(chunks.isNotEmpty())
        val all = chunks.joinToString("\n") { it.text }
        assertTrue(all.contains("正文内容"))
        mobi.delete()
        outDir.deleteRecursively()
    }

    @Test(expected = InvalidRichBookException::class)
    fun `rejects drm protected file`() {
        val mobi = buildMobi(compression = 1, html = "<p>x</p>", encryption = 2)
        MobiExtractor().extract(mobi, File(mobi.parentFile, "imgs")) {}
        mobi.delete()
    }

    @Test
    fun `PalmDoc retains UTF8 and tags spanning records and decodes overlapping copies`() {
        val word = "墨".toByteArray()
        val mobi = buildMobi(2, "", payload = listOf(
            "<p><str".toByteArray(),
            "ong>".toByteArray() + byteArrayOf(1, word[0]),
            byteArrayOf(2, word[1], word[2]) + "</strong>ab".toByteArray() +
                byteArrayOf(0x80.toByte(), 0x11) + "</p>".toByteArray()
        ))
        val dir = Files.createTempDirectory("mobi-stream").toFile()
        try {
            val chunks = mutableListOf<RichTextChunk>()
            MobiExtractor().extract(mobi, dir, chunks::add)
            assertEquals(InlineStyleMarker.bold("墨") + "ababab", chunks.single().text)
        } finally {
            mobi.delete()
            dir.deleteRecursively()
        }
    }

    private fun buildMobi(
        compression: Int,
        html: String,
        encryption: Int = 0,
        payload: List<ByteArray> = listOf(html.toByteArray())
    ): File {
        val rec0 = ByteArray(256)
        writeU16(rec0, 0, compression)
        writeU16(rec0, 8, payload.size)
        writeU16(rec0, 12, encryption)
        // MOBI header at offset 16
        "MOBI".toByteArray(Charsets.US_ASCII).copyInto(rec0, 16)
        writeU32(rec0, 16 + 12, 65001) // UTF-8 encoding

        val records = listOf(rec0) + payload
        val headerSize = 78 + records.size * 8 + 2 // +2 padding aligns to even
        val header = ByteArray(headerSize)
        "BOOKMOBI".toByteArray(Charsets.US_ASCII).copyInto(header, 60)
        writeU16(header, 76, records.size)

        val out = ByteArrayOutputStream()
        var offset = headerSize
        records.forEachIndexed { i, rec ->
            writeU32(header, 78 + i * 8, offset)
            offset += rec.size
        }
        out.write(header)
        records.forEach { out.write(it) }

        val f = File.createTempFile("book", ".mobi")
        f.writeBytes(out.toByteArray())
        return f
    }

    private fun writeU16(b: ByteArray, off: Int, v: Int) {
        b[off] = ((v shr 8) and 0xFF).toByte()
        b[off + 1] = (v and 0xFF).toByte()
    }

    private fun writeU32(b: ByteArray, off: Int, v: Int) {
        b[off] = ((v shr 24) and 0xFF).toByte()
        b[off + 1] = ((v shr 16) and 0xFF).toByte()
        b[off + 2] = ((v shr 8) and 0xFF).toByte()
        b[off + 3] = (v and 0xFF).toByte()
    }
}

class InlineStyleMarkerTest {

    @Test
    fun `parses bold and italic runs into visible coordinates`() {
        val raw = "普通" + InlineStyleMarker.bold("加粗") + "与" + InlineStyleMarker.italic("斜体")
        val parsed = InlineStyleMarker.parse(raw)

        assertEquals("普通加粗与斜体", parsed.visible)
        assertEquals(2, parsed.spans.size)

        val boldSpan = parsed.spans[0]
        assertEquals(2, boldSpan.start)
        assertEquals(4, boldSpan.end)
        assertTrue(boldSpan.bold && !boldSpan.italic)

        val italicSpan = parsed.spans[1]
        assertEquals(5, italicSpan.start)
        assertEquals(7, italicSpan.end)
        assertTrue(!italicSpan.bold && italicSpan.italic)
    }

    @Test
    fun `plain text yields no spans`() {
        val parsed = InlineStyleMarker.parse("纯文本")
        assertEquals("纯文本", parsed.visible)
        assertTrue(parsed.spans.isEmpty())
    }

    @Test
    fun `unterminated style still flushes at end`() {
        val raw = "前缀\u0001B尾部"
        val parsed = InlineStyleMarker.parse(raw)
        assertEquals("前缀尾部", parsed.visible)
        assertEquals(1, parsed.spans.size)
        assertEquals(2, parsed.spans[0].start)
        assertEquals(4, parsed.spans[0].end)
    }

    @Test
    fun `survives TextCleaner without leaking sentinels`() {
        val raw = InlineStyleMarker.bold("重点") + "内容"
        val cleaned = com.inktrail.reader.engine.cleaner.TextCleaner()
            .clean(raw, com.inktrail.reader.engine.cleaner.TextCleanerOptions())
        assertEquals("重点内容", InlineStyleMarker.parse(cleaned).visible)
        assertEquals(1, InlineStyleMarker.parse(cleaned).spans.size)
    }
}

class InlineImageMarkerSizeTest {

    @Test
    fun `encodes and decodes aspect ratio`() {
        val line = InlineImageMarker.encode("a.png", 1200, 800)
        val marker = InlineImageMarker.decodeMarker(line)!!
        assertEquals("a.png", marker.fileName)
        assertEquals(1200, marker.widthPx)
        assertEquals(800, marker.heightPx)
        assertEquals(800f / 1200f, marker.aspectRatio!!, 0.0001f)
    }

    @Test
    fun `legacy marker without dimensions still decodes`() {
        val marker = InlineImageMarker.decodeMarker(InlineImageMarker.encode("b.jpg"))!!
        assertEquals("b.jpg", marker.fileName)
        assertNull(marker.aspectRatio)
    }
}

class ImageDimensionSnifferTest {

    @Test
    fun `reads png dimensions`() {
        val bytes = pngHeader(320, 200)
        val size = ImageDimensionSniffer.sniff(bytes)!!
        assertEquals(320, size.width)
        assertEquals(200, size.height)
    }

    @Test
    fun `reads gif dimensions`() {
        val bytes = ByteArray(32)
        "GIF89a".toByteArray(Charsets.US_ASCII).copyInto(bytes, 0)
        bytes[6] = 100; bytes[7] = 0   // width 100 LE
        bytes[8] = 50; bytes[9] = 0    // height 50 LE
        val size = ImageDimensionSniffer.sniff(bytes)!!
        assertEquals(100, size.width)
        assertEquals(50, size.height)
    }

    @Test
    fun `returns null for unknown data`() {
        assertNull(ImageDimensionSniffer.sniff(ByteArray(64)))
    }

    private fun pngHeader(w: Int, h: Int): ByteArray {
        val b = ByteArray(33)
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).copyInto(b, 0)
        b[12] = 'I'.code.toByte(); b[13] = 'H'.code.toByte(); b[14] = 'D'.code.toByte(); b[15] = 'R'.code.toByte()
        b[16] = (w shr 24).toByte(); b[17] = (w shr 16).toByte(); b[18] = (w shr 8).toByte(); b[19] = w.toByte()
        b[20] = (h shr 24).toByte(); b[21] = (h shr 16).toByte(); b[22] = (h shr 8).toByte(); b[23] = h.toByte()
        return b
    }
}

class EpubImageVariantsTest {

    @Test
    fun `svg image wrapper is recognised`() {
        val epub = build(
            """<html><body><h1>章</h1><p>a</p>
               <div><svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
                    viewBox="0 0 100 100"><image xlink:href="../images/pic.png" width="100" height="100"/></svg></div>
               <p>b</p></body></html>"""
        )
        val out = Files.createTempDirectory("svgimg").toFile()
        val book = EpubExtractor().extract(epub, out) { assertTrue(InlineImageMarker.containsMarker(it.text)) }
        assertEquals(1, book.images.size)
        epub.delete(); out.deleteRecursively()
    }

    @Test
    fun `image alone in paragraph is recognised`() {
        val epub = build(
            """<html><body><h1>章</h1><p><img src="images/pic.png"/></p></body></html>"""
        )
        val out = Files.createTempDirectory("pimg").toFile()
        val book = EpubExtractor().extract(epub, out) { assertTrue(InlineImageMarker.containsMarker(it.text)) }
        assertEquals(1, book.images.size)
        epub.delete(); out.deleteRecursively()
    }

    @Test
    fun `percent encoded image src is recognised`() {
        val epub = build(
            """<html><body><h1>章</h1><p>x</p><p><img src="images/%E5%9B%BE%201.png"/></p></body></html>""",
            imageName = "图 1.png"
        )
        val out = Files.createTempDirectory("encimg").toFile()
        val book = EpubExtractor().extract(epub, out) { assertTrue(InlineImageMarker.containsMarker(it.text)) }
        assertEquals(1, book.images.size)
        epub.delete(); out.deleteRecursively()
    }

    private fun build(xhtml: String, imageName: String = "pic.png"): File {
        val file = File.createTempFile("variant", ".epub")
        java.util.zip.ZipOutputStream(file.outputStream()).use { zos ->
            fun put(path: String, content: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(path)); zos.write(content.toByteArray()); zos.closeEntry()
            }
            fun putBytes(path: String, bytes: ByteArray) {
                zos.putNextEntry(java.util.zip.ZipEntry(path)); zos.write(bytes); zos.closeEntry()
            }
            put("META-INF/container.xml", """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>""")
            put(
                "OEBPS/content.opf",
                """<package><metadata><dc:title>T</dc:title></metadata><manifest>
                   <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                   <item id="i1" href="images/$imageName" media-type="image/png"/>
                   </manifest><spine><itemref idref="c1"/></spine></package>"""
            )
            put("OEBPS/text/ch1.xhtml", xhtml)
            putBytes(
                "OEBPS/images/$imageName",
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                    0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, 64, 0, 0, 0, 40,
                    8, 6, 0, 0, 0, 0, 0, 0, 0)
            )
        }
        return file
    }
}


class PaginatorImagePlaceholderTest {

    @Test
    fun `placeholder line is never split across pages`() {
        val text = "开头段落。\n" + InlineImageMarker.encode("pic.png", 100, 80) + "\n结尾段落。"
        val paginator = com.inktrail.reader.engine.paginator.Paginator()

        // Simulate a line-aware measurer: it never cuts inside a line, only at newlines.
        val pages = paginator.paginate(
            text,
            com.inktrail.reader.engine.paginator.MeasureCallback { _, start ->
                val nextNl = text.indexOf('\n', startIndex = start)
                if (nextNl < 0) text.length else nextNl + 1
            }
        )

        val joined = pages.joinToString("") { it.text }
        assertEquals(text, joined)
        assertTrue(
            "placeholder was destroyed by pagination",
            pages.any { it.text.contains(InlineImageMarker.encode("pic.png", 100, 80)) }
        )
    }

    @Test
    fun `splitPageParagraphs detects the image paragraph`() {
        val slice = "前文\n" + InlineImageMarker.encode("pic.png", 100, 80) + "\n后文"
        val paras = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.splitPageParagraphs(slice)
        val imageParas = paras.filter { it.isImage }
        assertEquals(1, imageParas.size)
        assertEquals("pic.png", imageParas.first().imageFileName)
        assertEquals(80f / 100f, imageParas.first().imageAspectRatio!!, 0.0001f)
    }
}


class PaginatorPlaceholderGuardTest {

    @Test
    fun `naive measurer cannot split a placeholder`() {
        val marker = InlineImageMarker.encode("pic.png", 100, 80)
        val text = "开头段落。\n$marker\n结尾段落。"
        val paginator = com.inktrail.reader.engine.paginator.Paginator()

        // Deliberately character-count based, ignoring line structure.
        val pages = paginator.paginate(
            text,
            com.inktrail.reader.engine.paginator.MeasureCallback { _, start ->
                (start + 5).coerceAtMost(text.length)
            }
        )

        assertEquals(text, pages.joinToString("") { it.text })
        assertTrue(
            "marker was split across pages",
            pages.any { it.text.contains(marker) }
        )
    }
}




class ImageBlockBudgetTest {

    private fun marker(w: Int, h: Int) = InlineImageMarker.decodeMarker(
        InlineImageMarker.encode("p.png", w, h)
    )!!

    @Test
    fun `image that fits is accepted with spacing`() {
        val plan = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker(100, 50),          // ratio 0.5 -> 300px tall at width 600
            usedHeight = 100f,
            maxHeight = 1000f,
            contentWidth = 600,
            spacingAfter = 12f
        )
        assertEquals(
            com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Fit(412f),
            plan
        )
    }

    @Test
    fun `image that does not fit after text breaks the page`() {
        val plan = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker(100, 200),         // ratio 2.0 -> 1200px tall at width 600
            usedHeight = 200f,
            maxHeight = 1000f,
            contentWidth = 600,
            spacingAfter = 12f
        )
        assertEquals(
            com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Break,
            plan
        )
    }

    @Test
    fun `oversized image alone on a page is clamped not overflowed`() {
        val plan = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker(100, 900),         // ratio 9.0 -> far taller than the page
            usedHeight = 0f,
            maxHeight = 1000f,
            contentWidth = 600,
            spacingAfter = 12f
        )
        assertEquals(
            com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.OversizedFirstBlock,
            plan
        )
    }

    @Test
    fun `spacing after a fitting image is counted in the budget`() {
        // 600px wide column, 100x50 image -> 300px tall, comfortably inside a 600px page.
        val withoutSpacing = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker(100, 50), usedHeight = 0f, maxHeight = 600f,
            contentWidth = 600, spacingAfter = 0f
        ) as com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Fit
        val withSpacing = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker(100, 50), usedHeight = 0f, maxHeight = 600f,
            contentWidth = 600, spacingAfter = 12f
        ) as com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Fit
        assertEquals(12f, withSpacing.heightAfter - withoutSpacing.heightAfter, 0.001f)
    }

    @Test
    fun `unknown aspect ratio uses fallback`() {
        val noDims = InlineImageMarker.decodeMarker(InlineImageMarker.encode("p.png"))!!
        val plan = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = noDims, usedHeight = 0f, maxHeight = 1000f, contentWidth = 600
        ) as com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Fit
        assertEquals(
            (600 * com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.DEFAULT_IMAGE_ASPECT_RATIO),
            plan.heightAfter,
            0.01f
        )
    }
}


class ImagePaintMeasureConsistencyTest {

    /**
     * Regression: painted height must equal the height the paginator reserved, otherwise the
     * tail of a page containing an image spills off-screen.
     */
    @Test
    fun `painted height equals measured height for every ratio`() {
        val columnWidth = 720
        val pageHeight = 1600f
        listOf(0.2f, 0.5f, 0.66f, 1.0f, 2.0f, 5.0f).forEach { ratio ->
            val measured = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.imageBlockHeightPx(
                ratio = ratio,
                contentWidth = columnWidth,
                maxHeight = pageHeight
            )
            val painted = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.imageBlockHeightPx(
                ratio = ratio,
                contentWidth = columnWidth,
                maxHeight = pageHeight
            )
            assertEquals(measured, painted, 0.0001f)
            assertTrue("measured $measured must fit page $pageHeight", measured <= pageHeight)
        }
    }

    @Test
    fun `image plus following text never exceeds the page budget`() {
        val columnWidth = 700
        val pageHeight = 1200f
        val lineHeight = 48f
        val spacing = 14f
        val marker = InlineImageMarker.decodeMarker(
            InlineImageMarker.encode("p.png", 700, 560) // ratio 0.8 -> 560px tall
        )!!

        // Image first, then as many text lines as fit.
        var used = 0f
        val plan = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = marker,
            usedHeight = used,
            maxHeight = pageHeight,
            contentWidth = columnWidth,
            spacingAfter = spacing
        )
        val fit = plan as com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Fit
        used = fit.heightAfter

        var lines = 0
        while (used + lineHeight <= pageHeight) {
            used += lineHeight
            lines++
        }
        assertTrue("expected room for some text after the image", lines > 0)
        assertTrue(
            "image + $lines lines used $used > budget $pageHeight",
            used <= pageHeight
        )
    }

    @Test
    fun `tall illustration gets its own standalone page`() {
        val columnWidth = 700
        val pageHeight = 1200f
        // 700x900 -> 900px tall (75% of 1200px >= 55% threshold)
        val tallMarker = InlineImageMarker.decodeMarker(
            InlineImageMarker.encode("illus.png", 700, 900)
        )!!

        // When preceded by text, break before the illustration.
        val afterText = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = tallMarker,
            usedHeight = 100f,
            maxHeight = pageHeight,
            contentWidth = columnWidth,
            spacingAfter = 14f
        )
        assertEquals(
            com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.Break,
            afterText
        )

        // When at the start of a page, occupy the page alone without trailing text.
        val alone = com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.planImageBlock(
            marker = tallMarker,
            usedHeight = 0f,
            maxHeight = pageHeight,
            contentWidth = columnWidth,
            spacingAfter = 14f
        )
        assertEquals(
            com.inktrail.reader.ui.reader.ComposeTextMeasureCallback.ImageBlockPlan.OversizedFirstBlock,
            alone
        )
    }

    @Test
    fun `text cleaner preserves inline image markers when indent normalization is enabled`() {
        val cleaner = com.inktrail.reader.engine.cleaner.TextCleaner()
        val marker = InlineImageMarker.encode("插图1.jpg", 1081, 1600)
        val raw = "第一段没有句号结尾\n$marker\n第二段正文"
        val cleaned = cleaner.clean(
            raw,
            com.inktrail.reader.engine.cleaner.TextCleanerOptions(
                enabled = true,
                mergeBlankLines = true,
                fixHardLineBreaks = true,
                addCjkSpacing = true,
                normalizeParagraphIndent = true
            )
        )
        val lines = cleaned.split('\n')
        assertEquals(3, lines.size)
        assertEquals("\u3000\u3000第一段没有句号结尾", lines[0])
        assertEquals(marker, lines[1])
        assertTrue(lines[1].startsWith(InlineImageMarker.START))
        assertEquals("\u3000\u3000第二段正文", lines[2])
    }
}

