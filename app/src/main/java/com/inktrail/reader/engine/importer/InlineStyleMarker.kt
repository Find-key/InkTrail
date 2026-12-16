package com.inktrail.reader.engine.importer

/**
 * Reversible inline emphasis markers embedded in normalized chapter text.
 *
 * EPUB/MOBI lose their CSS during flattening, but basic semantics (`<b>`/`<strong>`,
 * `<i>`/`<em>`) are still meaningful to a reader. They are preserved as zero-width sentinel
 * characters directly inside the text:
 *
 * ```
 * \u0001B ... \u0001b    bold run
 * \u0001I ... \u0001i    italic run
 * ```
 *
 * Because they are single non-whitespace code points, they survive `TextCleaner` (line joining,
 * blank-line collapsing and CJK spacing all inspect characters, and sentinels are neither CJK nor
 * Latin), and they occupy character offsets so anchors and highlights stay stable.
 *
 * The renderer converts them into [androidx.compose.ui.text.SpanStyle] runs and strips them from
 * the visible string.
 */
object InlineStyleMarker {

    const val ESCAPE: Char = '\u0001'

    private const val TAG = '\u0001'
    private const val BOLD_ON = 'B'
    private const val BOLD_OFF = 'b'
    private const val ITALIC_ON = 'I'
    private const val ITALIC_OFF = 'i'

    /** A contiguous styled span in the *visible* (marker-free) string. */
    data class StyleSpan(val start: Int, val end: Int, val bold: Boolean, val italic: Boolean)

    /**
     * A run of visible text plus the emphasis ranges that apply to it.
     * [visible] is the marker-free string that should actually be rendered.
     */
    data class ParsedText(val visible: String, val spans: List<StyleSpan>) {
        fun hasStyles(): Boolean = spans.isNotEmpty()
    }

    fun bold(inner: String): String = "$TAG$BOLD_ON$inner$TAG$BOLD_OFF"
    fun italic(inner: String): String = "$TAG$ITALIC_ON$inner$TAG$ITALIC_OFF"

    /**
     * Strips all emphasis markers and returns the visible text together with the style runs
     * expressed in visible-string coordinates.
     */
    fun parse(raw: String): ParsedText {
        if (raw.indexOf(TAG) < 0) return ParsedText(raw, emptyList())

        val sb = StringBuilder(raw.length)
        val spans = ArrayList<StyleSpan>()

        var boldStart = -1
        var italicStart = -1
        var bold = false
        var italic = false

        fun emitIfStyled() {
            if (bold || italic) {
                val start = minOf(
                    if (bold) boldStart else Int.MAX_VALUE,
                    if (italic) italicStart else Int.MAX_VALUE
                )
                if (start >= 0 && sb.length > start) {
                    spans += StyleSpan(start = start, end = sb.length, bold = bold, italic = italic)
                }
            }
        }

        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == TAG && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    BOLD_ON -> { emitIfStyled(); bold = true; boldStart = sb.length; i += 2; continue }
                    BOLD_OFF -> { emitIfStyled(); bold = false; boldStart = -1; i += 2; continue }
                    ITALIC_ON -> { emitIfStyled(); italic = true; italicStart = sb.length; i += 2; continue }
                    ITALIC_OFF -> { emitIfStyled(); italic = false; italicStart = -1; i += 2; continue }
                    else -> Unit
                }
            }
            sb.append(ch)
            i++
        }
        emitIfStyled()
        return ParsedText(sb.toString(), spans)
    }

    /** Normalizes overlapping runs so the renderer can apply one SpanStyle per range. */
    fun coalesce(spans: List<StyleSpan>): List<StyleSpan> {
        if (spans.size <= 1) return spans
        return spans
            .filter { it.end > it.start }
            .sortedWith(compareBy({ it.start }, { it.end }))
    }
}
