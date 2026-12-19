package com.inktrail.reader.engine.importer

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Flattens an EPUB (2 or 3) archive into ordered chapters of plain text.
 *
 * Pipeline mirrors Kindle's ingest behaviour: the original CSS/layout is discarded and only the
 * reading order (OPF spine), the text content and block-level images are preserved. Text is
 * normalized to the same '\n'-separated paragraph shape the TXT cleaner expects.
 *
 * Pure Kotlin: operates on a [File] so it can be unit-tested on the JVM.
 */
class EpubExtractor {

    fun extract(epubFile: File, imageOutputDir: File, emit: (RichTextChunk) -> Unit): ExtractedBook {
        imageOutputDir.mkdirs()

        ZipFile(epubFile).use { zip ->
            val entriesByName = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .associateBy { normalizePath(it.name) }

            val containerPath = findContainerEntry(entriesByName)
                ?: throw InvalidRichBookException("EPUB 缺少 META-INF/container.xml，可能不是有效文件")

            val opfPath = readEntry(zip, containerPath)
                .let { String(it, Charsets.UTF_8) }
                .let { parseOpfPathFromContainer(it) }
                ?: throw InvalidRichBookException("EPUB container.xml 中未找到 OPF 包文件")

            val opfEntry = entriesByName[normalizePath(opfPath)]
                ?: throw InvalidRichBookException("EPUB 中缺少 OPF 包文件：$opfPath")
            val opfContent = String(readEntry(zip, opfEntry), Charsets.UTF_8)
            val opfDir = opfPath.substringBeforeLast('/', "")

            val manifest = parseManifest(opfContent)
            val spineIds = parseSpineIds(opfContent)
            val title = parseBookTitle(opfContent)

            val images = LinkedHashMap<String, File>()
            var hasText = false

            spineIds.forEachIndexed { order, idref ->
                val href = manifest[idref] ?: return@forEachIndexed
                val entryPath = resolveRelative(opfDir, href)
                val entry = entriesByName[normalizePath(entryPath)] ?: return@forEachIndexed
                val xhtmlDir = entryPath.substringBeforeLast('/', "")
                val parser = RichTextStream(
                    fallbackTitle = chapterTitleFallback(order, title),
                    splitHeadings = false,
                    image = { tag ->
                        val src = attrOf(tag, "src") ?: attrOf(tag, "xlink:href") ?: attrOf(tag, "href")
                        val path = src?.let { resolveManifestImage(manifest, opfDir, xhtmlDir, it) }
                        val image = path?.let { entriesByName[normalizePath(it)] }
                        if (image == null || image.size == 0L) null else {
                            val name = InlineImageMarker.sanitizeFileName(image.name, images.size + 1)
                            val file = File(imageOutputDir, ensureUnique(name, images))
                            copyEntry(zip, image, file)
                            images[file.name] = file
                            ImageDimensionSniffer.markerFor(file)
                        }
                    },
                    emit = emit
                )
                zip.getInputStream(entry).reader(Charsets.UTF_8).use {
                    if (parser.read(it)) hasText = true
                }
            }

            if (!hasText) {
                throw InvalidRichBookException("EPUB 中未解析到任何正文内容")
            }

            val coverFile = extractCoverImage(
                opf = opfContent,
                manifest = manifest,
                opfDir = opfDir,
                entriesByName = entriesByName,
                zip = zip,
                imageOutputDir = imageOutputDir,
                images = images
            ) ?: images.values.firstOrNull()

            return ExtractedBook(
                images = images,
                coverImageFile = coverFile
            )
        }
    }

    // ---------------------------------------------------------------- container / OPF

    private fun findContainerEntry(entries: Map<String, ZipEntry>): ZipEntry? =
        entries[normalizePath("META-INF/container.xml")]

    private fun parseOpfPathFromContainer(containerXml: String): String? {
        val m = Regex("""full-path\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(containerXml) ?: return null
        return m.groupValues[1].ifBlank { null }
    }

    private fun parseManifest(opf: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val itemRegex = Regex("""<item\b[^>]*>""", RegexOption.IGNORE_CASE)
        itemRegex.findAll(opf).forEach { match ->
            val tag = match.value
            val id = attrOf(tag, "id") ?: return@forEach
            val href = attrOf(tag, "href") ?: return@forEach
            result[id] = href
        }
        return result
    }

    private fun parseSpineIds(opf: String): List<String> {
        val itemrefRegex = Regex("""<itemref\b[^>]*>""", RegexOption.IGNORE_CASE)
        return itemrefRegex.findAll(opf)
            .mapNotNull { attrOf(it.value, "idref") }
            .toList()
    }

    private fun parseBookTitle(opf: String): String? {
        val m = Regex("""<dc:title[^>]*>(.*?)</dc:title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(opf) ?: return null
        return unescapeHtml(m.groupValues[1]).trim().ifBlank { null }
    }

    private fun extractCoverImage(
        opf: String,
        manifest: Map<String, String>,
        opfDir: String,
        entriesByName: Map<String, ZipEntry>,
        zip: ZipFile,
        imageOutputDir: File,
        images: Map<String, File>
    ): File? {
        val coverHref = findCoverHrefInOpf(opf, manifest) ?: return null
        val entryPath = resolveRelative(opfDir, coverHref)
        val entry = entriesByName[normalizePath(entryPath)] ?: return null
        if (entry.size == 0L) return null

        val fileName = InlineImageMarker.sanitizeFileName(coverHref, fallbackIndex = 0)
        images[fileName]?.takeIf { it.exists() }?.let { return it }

        val target = File(imageOutputDir, "cover_$fileName")
        copyEntry(zip, entry, target)
        return target.takeIf { it.exists() }
    }

    private fun findCoverHrefInOpf(opf: String, manifest: Map<String, String>): String? {
        val itemRegex = Regex("""<item\b[^>]*>""", RegexOption.IGNORE_CASE)
        // 1. EPUB 3: <item ... properties="cover-image" href="..." />
        itemRegex.findAll(opf).forEach { match ->
            val props = attrOf(match.value, "properties") ?: return@forEach
            if (props.split(Regex("""\s+""")).any { it.equals("cover-image", ignoreCase = true) }) {
                attrOf(match.value, "href")?.let { return it }
            }
        }
        // 2. EPUB 2: <meta name="cover" content="cover-id" />
        val metaRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        metaRegex.findAll(opf).forEach { match ->
            if (attrOf(match.value, "name").equals("cover", ignoreCase = true)) {
                val coverId = attrOf(match.value, "content")
                if (coverId != null) {
                    manifest[coverId]?.let { return it }
                }
            }
        }
        // 3. Fallback: manifest image item with "cover" in id or href
        return manifest.entries.firstOrNull { (id, href) ->
            val isImage = href.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS
            isImage && (id.contains("cover", ignoreCase = true) || href.contains("cover", ignoreCase = true))
        }?.value
    }

    private fun attrOf(tag: String, name: String): String? {
        val m = Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(tag) ?: return null
        return m.groupValues[1].ifBlank { null }
    }

    private fun copyEntry(zip: ZipFile, entry: ZipEntry, file: File) {
        zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
    }

    private fun ensureUnique(name: String, images: Map<String, File>): String {
        if (!images.containsKey(name)) return name
        val stem = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var i = 2
        while (true) {
            val candidate = if (ext.isEmpty()) "${stem}_$i" else "${stem}_$i.$ext"
            if (!images.containsKey(candidate)) return candidate
            i++
        }
    }

    private fun chapterTitleFallback(order: Int, bookTitle: String?): String =
        if (order == 0 && !bookTitle.isNullOrBlank()) bookTitle else "第 ${order + 1} 节"

    // ---------------------------------------------------------------- helpers

    private fun resolveManifestImage(
        manifest: Map<String, String>,
        opfDir: String,
        xhtmlDir: String,
        src: String
    ): String? {
        val decoded = src.substringBefore('#').let { java.net.URLDecoder.decode(it, "UTF-8") }
        if (decoded.startsWith("http://") || decoded.startsWith("https://") || decoded.startsWith("data:")) {
            return null
        }
        val fromXhtml = resolveRelative(xhtmlDir, decoded)
        // Prefer the manifest href when the raw src resolves differently (common with ../ paths).
        val manifestMatch = manifest.values.firstOrNull { href ->
            resolveRelative(opfDir, href).equals(fromXhtml, ignoreCase = true) ||
                href.substringAfterLast('/').equals(decoded.substringAfterLast('/'), ignoreCase = true)
        }
        return if (manifestMatch != null) resolveRelative(opfDir, manifestMatch) else fromXhtml
    }

    // Only container.xml and the OPF manifest are materialized. Never buffer spine or image entries.
    private fun readEntry(zip: ZipFile, entry: ZipEntry): ByteArray {
        if (entry.size !in 0L..8_388_608L) throw InvalidRichBookException("EPUB 元数据过大")
        val bytes = ByteArray(entry.size.toInt())
        java.io.DataInputStream(zip.getInputStream(entry)).use { it.readFully(bytes) }
        return bytes
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trimStart('/').lowercase()

    private fun resolveRelative(baseDir: String, href: String): String {
        val parts = ArrayList<String>()
        if (baseDir.isNotBlank()) {
            parts.addAll(baseDir.split('/').filter { it.isNotEmpty() })
        }
        href.split('/').filter { it.isNotEmpty() }.forEach { seg ->
            when (seg) {
                "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }
}

class InvalidRichBookException(message: String) : Exception(message)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
