package com.inktrail.reader.engine.importer

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * A single logical chapter extracted from a rich (EPUB) container.
 * [text] contains plain text plus [InlineImageMarker] placeholder lines.
 */
data class ExtractedChapter(
    val title: String,
    val text: String
)

/**
 * Result of flattening a rich book format into the reader's plain-text pipeline.
 */
data class ExtractedBook(
    val chapters: List<ExtractedChapter>,
    /** Extracted image files keyed by the sanitized file name referenced from text. */
    val images: Map<String, File>,
    /** Optional cover image file extracted from container metadata or first illustration. */
    val coverImageFile: File? = null
)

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

    fun extract(epubFile: File, imageOutputDir: File): ExtractedBook {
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
            val chapters = ArrayList<ExtractedChapter>()

            spineIds.forEachIndexed { order, idref ->
                val href = manifest[idref] ?: return@forEachIndexed
                val entryPath = resolveRelative(opfDir, href)
                val entry = entriesByName[normalizePath(entryPath)] ?: return@forEachIndexed
                val rawHtml = String(readEntry(zip, entry), Charsets.UTF_8)

                val chapterTitle = extractHtmlTitle(rawHtml)
                    ?: chapterTitleFallback(order, title)

                val xhtmlDir = entryPath.substringBeforeLast('/', "")
                val text = parseXhtmlToText(
                    html = rawHtml,
                    baseDir = xhtmlDir,
                    lookupEntry = { ref -> resolveManifestImage(manifest, opfDir, xhtmlDir, ref) },
                    readImageBytes = { p -> entriesByName[normalizePath(p)]?.let { readEntry(zip, it) } },
                    imageOutputDir = imageOutputDir,
                    images = images
                )

                if (text.isNotBlank()) {
                    chapters += ExtractedChapter(title = chapterTitle, text = text)
                }
            }

            if (chapters.isEmpty()) {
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
                chapters = chapters,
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
        val bytes = readEntry(zip, entry)
        if (bytes.isEmpty()) return null

        val fileName = InlineImageMarker.sanitizeFileName(coverHref, fallbackIndex = 0)
        images[fileName]?.takeIf { it.exists() }?.let { return it }

        val target = File(imageOutputDir, "cover_$fileName")
        runCatching { target.writeBytes(bytes) }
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

    // ---------------------------------------------------------------- XHTML → text

    private fun parseXhtmlToText(
        html: String,
        baseDir: String,
        lookupEntry: (String) -> String?,
        readImageBytes: (String) -> ByteArray?,
        imageOutputDir: File,
        images: MutableMap<String, File>
    ): String {
        var body = html
        // Drop non-visible sections outright.
        body = body.replace(Regex("""<head\b.*?</head>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        body = body.replace(Regex("""<style\b.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        body = body.replace(Regex("""<script\b.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        body = body.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")

        val sb = StringBuilder()
        var imageSeq = 0

        // Convert img tags to placeholder lines.
        // Both `<img src>` and the EPUB3 `<svg><image xlink:href>` wrapper must be recognised;
        // modern EPUBs frequently use the SVG form for cover art and full-width figures.
        val imgRegex = Regex("""<(img|image)\b[^>]*>""", RegexOption.IGNORE_CASE)
        body = imgRegex.replace(body) { match ->
            val src = attrOf(match.value, "src")
                ?: attrOf(match.value, "xlink:href")
                ?: attrOf(match.value, "href")
            val entryPath = if (src != null) lookupEntry(src) else null
            val bytes = if (entryPath != null) readImageBytes(entryPath) else null
            if (src == null || bytes == null || bytes.isEmpty()) {
                "\n"
            } else {
                imageSeq++
                val decodedName = runCatching {
                    java.net.URLDecoder.decode(src.substringBefore('?').substringBefore('#'), "UTF-8")
                }.getOrDefault(src)
                val fileName = InlineImageMarker.sanitizeFileName(
                    rawPath = decodedName,
                    fallbackIndex = images.size + 1
                )
                val uniqueName = ensureUnique(fileName, images)
                val target = File(imageOutputDir, uniqueName)
                runCatching { target.writeBytes(bytes) }
                if (target.exists()) {
                    images[uniqueName] = target
                    val dims = ImageDimensionSniffer.sniff(bytes)
                    val marker = InlineImageMarker.encode(
                        fileName = uniqueName,
                        widthPx = dims?.width ?: 0,
                        heightPx = dims?.height ?: 0
                    )
                    "\n$marker\n"
                } else {
                    "\n"
                }
            }
        }

        // Structural breaks become paragraph boundaries.
        body = body.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        body = body.replace(Regex("""</(p|div|h[1-6]|li|blockquote|tr|section|article)>""", RegexOption.IGNORE_CASE), "\n\n")
        body = body.replace(Regex("""<hr\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")

        // Preserve basic emphasis semantics as inline markers before dropping remaining tags.
        body = body.replace(Regex("""<(b|strong)\b[^>]*>""", RegexOption.IGNORE_CASE), "\u0001B")
        body = body.replace(Regex("""</(b|strong)\s*>""", RegexOption.IGNORE_CASE), "\u0001b")
        body = body.replace(Regex("""<(i|em)\b[^>]*>""", RegexOption.IGNORE_CASE), "\u0001I")
        body = body.replace(Regex("""</(i|em)\s*>""", RegexOption.IGNORE_CASE), "\u0001i")

        body = body.replace(Regex("""<[^>]+>"""), "")

        sb.append(unescapeHtml(body))
        return normalizeText(sb.toString())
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

    private fun extractHtmlTitle(html: String): String? {
        val h = Regex("""<h[1-3][^>]*>(.*?)</h[1-3]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)
        if (h != null) {
            val cleaned = unescapeHtml(h.replace(Regex("<[^>]+>"), "")).trim()
            if (cleaned.isNotEmpty()) return cleaned
        }
        val t = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)
        if (t != null) {
            val cleaned = unescapeHtml(t.trim())
            if (cleaned.isNotEmpty()) return cleaned
        }
        return null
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

    private fun readEntry(zip: ZipFile, entry: ZipEntry): ByteArray =
        zip.getInputStream(entry).use { it.readBytes() }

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

    private fun normalizeText(raw: String): String {
        val unified = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lines = unified.split('\n').map { it.replace('\u00A0', ' ').trimEnd() }
        // Collapse runs of blank lines to a single blank line (paragraph separator).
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

    private fun unescapeHtml(input: String): String {
        if (input.indexOf('&') < 0) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch != '&') {
                sb.append(ch); i++; continue
            }
            val semi = input.indexOf(';', i + 1)
            if (semi < 0 || semi - i > 10) { sb.append(ch); i++; continue }
            val entity = input.substring(i + 1, semi)
            val replacement = when {
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "quot" -> "\""
                entity == "apos" -> "'"
                entity == "nbsp" -> " "
                entity.startsWith("#x") || entity.startsWith("#X") ->
                    entity.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                entity.startsWith("#") ->
                    entity.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                else -> null
            }
            if (replacement != null) {
                sb.append(replacement); i = semi + 1
            } else {
                sb.append(ch); i++
            }
        }
        return sb.toString()
    }
}

class InvalidRichBookException(message: String) : Exception(message)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
