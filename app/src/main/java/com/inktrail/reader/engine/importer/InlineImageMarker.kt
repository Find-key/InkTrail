package com.inktrail.reader.engine.importer

/**
 * Encodes/decodes block-level inline image placeholders embedded in normalized chapter text.
 *
 * A rich (EPUB/MOBI) book is flattened to plain text so that the existing byte-offset chapter
 * index, character-anchored pagination and highlight pipeline keep working unchanged. Images are
 * extracted to app-private storage and referenced by a placeholder *line*:
 *
 * ```
 * \u0000IMG:<fileName>\u0000            (no known aspect ratio)
 * \u0000IMG:<fileName>\u0000\u0000AR:1200x800\u0000
 * ```
 *
 * The placeholder is a normal line inside the text stream, so it occupies character offsets and
 * therefore survives re-pagination and anchor restoration. The paginator measures it as a block
 * whose height follows the stored aspect ratio, and the reader renders it as a bitmap.
 */
object InlineImageMarker {

    const val START: Char = '\u0000'
    private const val PREFIX = "IMG:"
    private const val AR_PREFIX = "AR:"

    /** Decoded description of a block image placeholder line. */
    data class Marker(
        val fileName: String,
        /** Pixel width of the source image, when known at import time. */
        val widthPx: Int = 0,
        /** Pixel height of the source image, when known at import time. */
        val heightPx: Int = 0
    ) {
        /** Height/width ratio in (0, 1+] used to size the block, or null when unknown. */
        val aspectRatio: Float?
            get() = if (widthPx > 0 && heightPx > 0) heightPx.toFloat() / widthPx.toFloat() else null
    }

    /**
     * Builds a standalone placeholder line for [fileName] (already sanitized, no path separators).
     * When [widthPx] and [heightPx] are positive they are embedded so the reader can reserve a
     * proportional block height instead of a fixed one.
     */
    fun encode(fileName: String, widthPx: Int = 0, heightPx: Int = 0): String {
        val base = "$START$PREFIX$fileName$START"
        return if (widthPx > 0 && heightPx > 0) {
            "$base$START$AR_PREFIX${widthPx}x$heightPx$START"
        } else {
            base
        }
    }

    /**
     * Returns the referenced file name when [line] is exactly one image placeholder, otherwise null.
     * Leading/trailing whitespace is tolerated because extractors may pad the line.
     */
    fun decode(line: CharSequence): String? = decodeMarker(line)?.fileName

    /** Full decode including the optional embedded aspect ratio. */
    fun decodeMarker(line: CharSequence): Marker? {
        val trimmed = line.trim()
        if (trimmed.length < 4) return null
        if (trimmed.first() != START) return null

        val parts = trimmed.split(START)
        // Expected shapes: ["", "IMG:name", ""] or ["", "IMG:name", "", "AR:WxH", ""]
        if (parts.size < 3) return null
        val body = parts[1]
        if (!body.startsWith(PREFIX)) return null
        val name = body.substring(PREFIX.length)
        if (name.isBlank()) return null

        var width = 0
        var height = 0
        val arPart = parts.getOrNull(3)
        if (arPart != null && arPart.startsWith(AR_PREFIX)) {
            val dims = arPart.substring(AR_PREFIX.length).split('x')
            if (dims.size == 2) {
                width = dims[0].toIntOrNull() ?: 0
                height = dims[1].toIntOrNull() ?: 0
            }
        }
        return Marker(fileName = name, widthPx = width, heightPx = height)
    }

    /** True when [line] is an image placeholder line. */
    fun isMarker(line: CharSequence): Boolean = decodeMarker(line) != null

    /** True when [text] contains at least one image placeholder line. */
    fun containsMarker(text: CharSequence): Boolean = text.indexOf(START) >= 0

    /** Sanitizes a raw image path from an EPUB/MOBI container into a flat, filesystem-safe name. */
    fun sanitizeFileName(rawPath: String, fallbackIndex: Int): String {
        val base = rawPath.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_') ch else '_'
        }.joinToString("")
        val safe = cleaned.trimStart('.')
        return if (safe.isBlank()) "img_$fallbackIndex.png" else safe
    }
}
