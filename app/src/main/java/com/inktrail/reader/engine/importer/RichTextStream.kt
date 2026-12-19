package com.inktrail.reader.engine.importer

import java.io.File
import java.io.Reader

/** A null title continues the preceding block without a new heading or separator. */
data class RichTextChunk(val title: String?, val text: String)

data class ExtractedBook(val images: Map<String, File>, val coverImageFile: File?)

/**
 * Read legacy HTML and XHTML incrementally. Keep one tag and a bounded run of prose, even
 * for a single enormous spine item/paragraph. Reader owns byte decoding across record boundaries.
 */
internal class RichTextStream(
    private val fallbackTitle: String,
    private val splitHeadings: Boolean,
    private val image: (String) -> String?,
    private val emit: (RichTextChunk) -> Unit
) {
    private val text = StringBuilder()
    private val title = StringBuilder()
    private var heading: String? = null
    private var documentTitle: String? = null
    private var collecting: String? = null
    private var ignored: String? = null
    private var inHead = false
    private var pendingBreaks = 0
    private var started = false
    private var emitted = false

    fun read(reader: Reader): Boolean {
        val buffer = CharArray(8192)
        val tag = StringBuilder()
        var inTag = false
        var comment = false
        var quote: Char? = null
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val c = buffer[i]
                if (inTag) {
                    tag.append(c)
                    // Script/style text may contain comparisons and quotes, not markup.
                    if (ignored != null) {
                        if (c == '<') tag.setLength(1)
                        if (c == '>') {
                            handleTag(tag.toString())
                            inTag = false
                        } else if (tag.length > 32) inTag = false
                        continue
                    }
                    if (tag.length == 4 && tag.startsWith("<!--")) comment = true
                    if (comment) {
                        if (tag.endsWith("-->")) {
                            inTag = false
                            comment = false
                        } else if (tag.length > 4096) tag.delete(0, tag.length - 3)
                    } else if (quote != null) {
                        if (c == quote) quote = null
                    } else if (c == '\'' || c == '"') {
                        quote = c
                    } else if (c == '>') {
                        handleTag(tag.toString())
                        inTag = false
                    }
                    if (tag.length > MAX_RUN) throw InvalidRichBookException("HTML 标签过长")
                } else if (c == '<') {
                    tag.setLength(0)
                    tag.append(c)
                    inTag = true
                } else if (ignored == null) {
                    if (collecting != null && title.length < 256) title.append(c)
                    if (!inHead && collecting != "title") appendText(c)
                }
            }
        }
        flush()
        return emitted
    }

    private fun appendText(c: Char) {
        if (c == '\n' || c == '\r') {
            lineBreak(1)
            return
        }
        if (c.isWhitespace() && text.isEmpty() && (!started || pendingBreaks > 0)) return
        writeBreaks()
        text.append(c)
        // Leave room for an entity or a surrogate pair at the chunk boundary.
        if (text.length >= MAX_RUN && !c.isHighSurrogate() &&
            (text.length >= MAX_RUN + 12 || c == ';' || text.lastIndexOf("&") < text.length - 10)
        ) flush()
    }

    private fun handleTag(tag: String) {
        val name = tag.substring(1).takeWhile { it != '>' && !it.isWhitespace() }.removeSuffix("/").lowercase()
        if (ignored != null) {
            if (name == "/$ignored") ignored = null
            return
        }
        when (name) {
            "script", "style" -> if (!tag.endsWith("/>")) ignored = name
            "head" -> inHead = true
            "/head", "body" -> inHead = false
            "title", "h1", "h2", "h3", "h4" -> {
                if (name != "title" && splitHeadings) newSection()
                collecting = name
                title.setLength(0)
            }
            "/title", "/h1", "/h2", "/h3", "/h4" -> {
                if (collecting != null && !started && heading == null) {
                    val value = unescapeHtml(title.toString()).trim().ifEmpty { null }
                    if (name == "/title") documentTitle = value else heading = value
                }
                collecting = null
                if (name != "/title") lineBreak(2)
            }
            "mbp:pagebreak" -> newSection()
            "br", "hr" -> lineBreak(1)
            "/p", "/div", "/h5", "/h6", "/li", "/blockquote", "/tr", "/section", "/article" -> lineBreak(2)
            "img", "image" -> if (!inHead) {
                lineBreak(1)
                image(tag)?.let { marker ->
                    writeBreaks()
                    text.append(marker)
                    lineBreak(1)
                    if (text.length >= MAX_RUN) flush()
                }
            }
            "b", "strong" -> style('B')
            "/b", "/strong" -> style('b')
            "i", "em" -> style('I')
            "/i", "/em" -> style('i')
        }
    }

    private fun style(code: Char) {
        if (inHead) return
        writeBreaks()
        text.append(InlineStyleMarker.ESCAPE).append(code)
        if (text.length >= MAX_RUN) flush()
    }

    private fun lineBreak(count: Int) {
        while (text.isNotEmpty() && text.last().isWhitespace()) text.setLength(text.length - 1)
        if (text.isNotEmpty() || started) pendingBreaks = maxOf(count, pendingBreaks)
    }

    private fun writeBreaks() {
        repeat(pendingBreaks) { text.append('\n') }
        pendingBreaks = 0
    }

    private fun newSection() {
        flush()
        started = false
        pendingBreaks = 0
        heading = null
        documentTitle = null
    }

    private fun flush() {
        if (text.isEmpty()) return
        val prose = unescapeHtml(text.toString()).replace('\u00a0', ' ')
        text.setLength(0)
        if (!started && prose.isBlank()) return
        emit(RichTextChunk(if (started) null else heading ?: documentTitle ?: fallbackTitle, prose))
        started = true
        emitted = true
    }

    companion object {
        private const val MAX_RUN = 64 * 1024
    }
}

internal fun unescapeHtml(input: String): String {
    if (input.indexOf('&') < 0) return input
    val sb = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch != '&') {
            sb.append(ch); i++; continue
        }
        val semi = (i + 1 until minOf(input.length, i + 11)).firstOrNull { input[it] == ';' } ?: -1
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
                entity.drop(2).toIntOrNull(16)?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
            entity.startsWith("#") ->
                entity.drop(1).toIntOrNull()?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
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
