package com.inktrail.reader.engine.cleaner

/**
 * Half-open UTF-16 character range `[start, endExclusive)`.
 */
data class TextRange(
    val start: Int,
    val endExclusive: Int
) {
    init {
        require(start >= 0) { "start must be non-negative, got $start" }
        require(endExclusive >= start) { "endExclusive ($endExclusive) must be >= start ($start)" }
    }

    val length: Int
        get() = endExclusive - start

    val isEmpty: Boolean
        get() = start == endExclusive
}

/**
 * Directional bias for resolving boundary ambiguities in point-offset mappings.
 */
enum class MappingBias {
    /**
     * Resolves to the start of the first real character at or after the boundary.
     * Used for reading progress anchors, bookmark anchors, pagination lookup, and selection starts.
     */
    START,

    /**
     * Resolves to the exclusive end of the last real character strictly before the boundary.
     * Used for anti-spoiler boundaries and selection exclusive ends.
     */
    END
}

/**
 * Result of cleaning chapter text while preserving bidirectional character offset mapping.
 */
data class CleanedTextResult(
    val text: String,
    val mapping: TextOffsetMapping
)

/**
 * Exact bidirectional UTF-16 character offset mapping between `SourceText` (`rawText`)
 * and `DisplayText` (`cleanedText`).
 *
 * Each display character `d` in `0 until displayLength` maps to a half-open source span
 * `[srcStart[d], srcEnd[d])`:
 * - Real character (kept, replaced, or merged): `srcStart[d] < srcEnd[d]`
 * - Synthetic character (pure insertion): `srcStart[d] == srcEnd[d]` (anchor offset)
 *
 * Invariants & Invalid-Offset Contract:
 * - `0 <= srcStart[d] <= srcEnd[d] <= sourceLength`
 * - `srcStart` and `srcEnd` are each monotonically non-decreasing.
 * - **Unified Fail-Fast Contract**: All public constructors, factories, index accessors,
 *   point mappings, and range mappings strictly reject out-of-bounds, negative, or reversed
 *   offsets with [IllegalArgumentException] instead of silently clamping. Upper layers that
 *   handle untrusted or stale coordinates must explicitly validate/migrate before calling
 *   this engine.
 * - When `sourceText` / `displayText` are present, all public point and range APIs normalize
 *   valid in-bounds inputs and outputs so no offset ever lands inside a UTF-16 surrogate pair.
 */
class TextOffsetMapping private constructor(
    val sourceLength: Int,
    val displayLength: Int,
    private val srcStart: IntArray?,
    private val srcEnd: IntArray?,
    private val sourceText: String?,
    private val displayText: String?
) {
    internal fun withConvertedText(text: String): TextOffsetMapping {
        require(text.length == displayLength)
        return TextOffsetMapping(sourceLength, displayLength, srcStart, srcEnd, sourceText, text)
    }

    val isIdentity: Boolean
        get() = srcStart == null

    fun isSyntheticDisplayChar(displayIndex: Int): Boolean {
        require(displayIndex in 0 until displayLength) {
            "displayIndex $displayIndex out of bounds for displayLength $displayLength"
        }
        val starts = srcStart ?: return false
        val ends = srcEnd!!
        return starts[displayIndex] == ends[displayIndex]
    }

    fun sourceSpanOfDisplayChar(displayIndex: Int): TextRange {
        require(displayIndex in 0 until displayLength) {
            "displayIndex $displayIndex out of bounds for displayLength $displayLength"
        }
        val starts = srcStart ?: return TextRange(displayIndex, displayIndex + 1)
        val ends = srcEnd!!
        return TextRange(starts[displayIndex], ends[displayIndex])
    }

    /**
     * Maps a display point offset in `0..displayLength` to a source point offset in `0..sourceLength`.
     * @throws IllegalArgumentException if [displayOffset] is outside `0..displayLength`.
     */
    fun displayOffsetToSource(displayOffset: Int, bias: MappingBias): Int {
        require(displayOffset in 0..displayLength) {
            "displayOffset $displayOffset out of bounds for [0, $displayLength]"
        }
        val normalized = normalizeInputOffset(displayOffset, displayText, bias)
        val rawResult = if (srcStart == null) {
            normalized
        } else {
            when (bias) {
                MappingBias.START -> rawDisplayOffsetToSourceStart(normalized)
                MappingBias.END -> rawDisplayOffsetToSourceEnd(normalized)
            }
        }
        return normalizeOutputOffset(rawResult.coerceIn(0, sourceLength), sourceText, bias)
    }

    /**
     * Maps a source point offset in `0..sourceLength` to a display point offset in `0..displayLength`.
     * @throws IllegalArgumentException if [sourceOffset] is outside `0..sourceLength`.
     */
    fun sourceOffsetToDisplay(sourceOffset: Int, bias: MappingBias): Int {
        require(sourceOffset in 0..sourceLength) {
            "sourceOffset $sourceOffset out of bounds for [0, $sourceLength]"
        }
        val normalized = normalizeInputOffset(sourceOffset, sourceText, bias)
        val rawResult = if (srcStart == null) {
            normalized
        } else {
            when (bias) {
                MappingBias.START -> rawSourceOffsetToDisplayStart(normalized)
                MappingBias.END -> rawSourceOffsetToDisplayEnd(normalized)
            }
        }
        return normalizeOutputOffset(rawResult.coerceIn(0, displayLength), displayText, bias)
    }

    /**
     * Maps a half-open display range `[displayStart, displayEndExclusive)` to a source [TextRange].
     * @throws IllegalArgumentException if [displayStart] is outside `0..displayLength` or
     * [displayEndExclusive] is outside `displayStart..displayLength`.
     */
    fun displayRangeToSource(
        displayStart: Int,
        displayEndExclusive: Int
    ): TextRange {
        require(displayStart in 0..displayLength) {
            "displayStart $displayStart out of bounds for [0, $displayLength]"
        }
        require(displayEndExclusive in displayStart..displayLength) {
            "displayEndExclusive $displayEndExclusive out of bounds for [$displayStart, $displayLength]"
        }
        if (displayStart == displayEndExclusive) {
            val pos = displayOffsetToSource(displayStart, MappingBias.START)
            return TextRange(pos, pos)
        }

        val normStart = normalizeInputOffset(displayStart, displayText, MappingBias.START)
        val normEnd = normalizeInputOffset(displayEndExclusive, displayText, MappingBias.END)
            .coerceAtLeast(normStart)

        val starts = srcStart
        val ends = srcEnd
        if (starts == null || ends == null) {
            val outStart = normalizeOutputOffset(normStart, sourceText, MappingBias.START)
            val outEnd = normalizeOutputOffset(normEnd, sourceText, MappingBias.END)
                .coerceAtLeast(outStart)
            return TextRange(outStart, outEnd)
        }

        var firstReal = -1
        for (d in normStart until normEnd) {
            if (starts[d] < ends[d]) {
                firstReal = d
                break
            }
        }
        if (firstReal == -1) {
            val anchor = normalizeOutputOffset(
                rawDisplayOffsetToSourceStart(normStart).coerceIn(0, sourceLength),
                sourceText,
                MappingBias.START
            )
            return TextRange(anchor, anchor)
        }

        var lastReal = firstReal
        for (d in (normEnd - 1) downTo firstReal) {
            if (starts[d] < ends[d]) {
                lastReal = d
                break
            }
        }

        val outStart = normalizeOutputOffset(starts[firstReal], sourceText, MappingBias.START)
        val outEnd = normalizeOutputOffset(ends[lastReal], sourceText, MappingBias.END)
            .coerceAtLeast(outStart)
        return TextRange(outStart, outEnd)
    }

    /**
     * Maps a half-open source range `[sourceStart, sourceEndExclusive)` to a display [TextRange].
     * @throws IllegalArgumentException if [sourceStart] is outside `0..sourceLength` or
     * [sourceEndExclusive] is outside `sourceStart..sourceLength`.
     */
    fun sourceRangeToDisplay(
        sourceStart: Int,
        sourceEndExclusive: Int
    ): TextRange {
        require(sourceStart in 0..sourceLength) {
            "sourceStart $sourceStart out of bounds for [0, $sourceLength]"
        }
        require(sourceEndExclusive in sourceStart..sourceLength) {
            "sourceEndExclusive $sourceEndExclusive out of bounds for [$sourceStart, $sourceLength]"
        }
        if (sourceStart == sourceEndExclusive || displayLength == 0) {
            val pos = sourceOffsetToDisplay(sourceStart, MappingBias.START)
            return TextRange(pos, pos)
        }

        val normStart = normalizeInputOffset(sourceStart, sourceText, MappingBias.START)
        val normEnd = normalizeInputOffset(sourceEndExclusive, sourceText, MappingBias.END)
            .coerceAtLeast(normStart)

        val starts = srcStart
        val ends = srcEnd
        if (starts == null || ends == null) {
            val outStart = normalizeOutputOffset(normStart, displayText, MappingBias.START)
            val outEnd = normalizeOutputOffset(normEnd, displayText, MappingBias.END)
                .coerceAtLeast(outStart)
            return TextRange(outStart, outEnd)
        }

        var dFirst = firstDisplayWithSrcEndGreaterThan(ends, normStart)
        var dLastExclusive = firstDisplayWithSrcStartAtLeast(starts, normEnd)

        while (dFirst < dLastExclusive && starts[dFirst] == ends[dFirst]) {
            dFirst++
        }
        while (dLastExclusive > dFirst && starts[dLastExclusive - 1] == ends[dLastExclusive - 1]) {
            dLastExclusive--
        }

        if (dFirst >= dLastExclusive) {
            val pos = normalizeOutputOffset(
                rawSourceOffsetToDisplayStart(normStart).coerceIn(0, displayLength),
                displayText,
                MappingBias.START
            )
            return TextRange(pos, pos)
        }

        val outStart = normalizeOutputOffset(dFirst, displayText, MappingBias.START)
        val outEnd = normalizeOutputOffset(dLastExclusive, displayText, MappingBias.END)
            .coerceAtLeast(outStart)
        return TextRange(outStart, outEnd)
    }

    /**
     * Composes `this` (`A -> B`) with `next` (`B -> C`) into `A -> C`.
     *
     * Uses the uniform RIGHT anchor strategy (`M1.rawDisplayOffsetToSourceStart(b)`)
     * for synthetic insertions so monotonicity and equivalence with direct mapping hold.
     *
     * **Non-associativity contract**:
     * - `compose()` does **NOT** guarantee general associativity:
     *   `(m1.compose(m2)).compose(m3)` can differ from `m1.compose(m2.compose(m3))` when a
     *   later stage merges a synthetic character from `m1` across a real character deleted by `m2`
     *   (right-association would resurrect the deleted character inside the convex hull).
     * - Callers **MUST NOT** reorder composition brackets or right-associate stages.
     * - Multi-step pipelines (including [TextCleaner]) must strictly left-fold in execution
     *   order: `(((m1.compose(m2)).compose(m3))...)`.
     */
    fun compose(next: TextOffsetMapping): TextOffsetMapping {
        require(this.displayLength == next.sourceLength) {
            "Cannot compose mappings: this.displayLength (${this.displayLength}) != next.sourceLength (${next.sourceLength})"
        }
        if (this.displayText != null && next.sourceText != null) {
            require(this.displayText == next.sourceText) {
                "Cannot compose mappings: intermediate text mismatch (this.displayText != next.sourceText)"
            }
        }
        if (this.isIdentity) {
            return TextOffsetMapping(
                sourceLength = this.sourceLength,
                displayLength = next.displayLength,
                srcStart = next.srcStart,
                srcEnd = next.srcEnd,
                sourceText = this.sourceText,
                displayText = next.displayText
            )
        }
        if (next.isIdentity) {
            return TextOffsetMapping(
                sourceLength = this.sourceLength,
                displayLength = this.displayLength,
                srcStart = this.srcStart,
                srcEnd = this.srcEnd,
                sourceText = this.sourceText,
                displayText = next.displayText ?: this.displayText
            )
        }

        val starts1 = this.srcStart!!
        val ends1 = this.srcEnd!!
        val starts2 = next.srcStart!!
        val ends2 = next.srcEnd!!

        val outLen = next.displayLength
        val outStart = IntArray(outLen)
        val outEnd = IntArray(outLen)

        for (c in 0 until outLen) {
            val bStart = starts2[c]
            val bEnd = ends2[c]
            if (bStart == bEnd) {
                val anchor = rawDisplayOffsetToSourceStart(bStart)
                outStart[c] = anchor
                outEnd[c] = anchor
            } else {
                var firstReal = -1
                for (k in bStart until bEnd) {
                    if (starts1[k] < ends1[k]) {
                        firstReal = k
                        break
                    }
                }
                if (firstReal == -1) {
                    val anchor = rawDisplayOffsetToSourceStart(bStart)
                    outStart[c] = anchor
                    outEnd[c] = anchor
                } else {
                    var lastReal = firstReal
                    for (k in (bEnd - 1) downTo firstReal) {
                        if (starts1[k] < ends1[k]) {
                            lastReal = k
                            break
                        }
                    }
                    outStart[c] = starts1[firstReal]
                    outEnd[c] = ends1[lastReal]
                }
            }
        }

        return TextOffsetMapping(
            sourceLength = this.sourceLength,
            displayLength = outLen,
            srcStart = outStart,
            srcEnd = outEnd,
            sourceText = this.sourceText,
            displayText = next.displayText
        )
    }

    internal fun rawDisplayOffsetToSourceStart(displayOffset: Int): Int {
        val starts = srcStart ?: return displayOffset
        val ends = srcEnd!!
        for (k in displayOffset until displayLength) {
            if (starts[k] < ends[k]) {
                return starts[k]
            }
        }
        return sourceLength
    }

    private fun rawDisplayOffsetToSourceEnd(displayOffset: Int): Int {
        val starts = srcStart ?: return displayOffset
        val ends = srcEnd!!
        for (k in (displayOffset - 1) downTo 0) {
            if (starts[k] < ends[k]) {
                return ends[k]
            }
        }
        return 0
    }

    private fun rawSourceOffsetToDisplayStart(sourceOffset: Int): Int {
        val starts = srcStart ?: return sourceOffset
        val ends = srcEnd!!
        if (displayLength == 0 || sourceOffset >= sourceLength) return displayLength
        var d = firstDisplayWithSrcEndGreaterThan(ends, sourceOffset)
        while (d < displayLength && starts[d] == ends[d]) {
            d++
        }
        return d
    }

    private fun rawSourceOffsetToDisplayEnd(sourceOffset: Int): Int {
        val starts = srcStart ?: return sourceOffset
        val ends = srcEnd!!
        if (displayLength == 0 || sourceOffset <= 0) return 0
        var d = firstDisplayWithSrcStartAtLeast(starts, sourceOffset)
        while (d > 0 && starts[d - 1] == ends[d - 1]) {
            d--
        }
        return d
    }

    companion object {
        fun identity(length: Int): TextOffsetMapping {
            require(length >= 0) { "length must be non-negative, got $length" }
            return TextOffsetMapping(
                sourceLength = length,
                displayLength = length,
                srcStart = null,
                srcEnd = null,
                sourceText = null,
                displayText = null
            )
        }

        fun identity(text: String): TextOffsetMapping = TextOffsetMapping(
            sourceLength = text.length,
            displayLength = text.length,
            srcStart = null,
            srcEnd = null,
            sourceText = text,
            displayText = text
        )

        fun fromSpans(
            sourceLength: Int,
            srcStart: IntArray,
            srcEnd: IntArray,
            sourceText: String? = null,
            displayText: String? = null
        ): TextOffsetMapping {
            val startsCopy = srcStart.copyOf()
            val endsCopy = srcEnd.copyOf()
            validateSpans(sourceLength, startsCopy, endsCopy, sourceText, displayText)
            return TextOffsetMapping(
                sourceLength = sourceLength,
                displayLength = startsCopy.size,
                srcStart = startsCopy,
                srcEnd = endsCopy,
                sourceText = sourceText,
                displayText = displayText
            )
        }

        internal fun fromTrustedSpans(
            sourceLength: Int,
            srcStart: IntArray,
            srcEnd: IntArray,
            sourceText: String? = null,
            displayText: String? = null
        ): TextOffsetMapping {
            validateSpans(sourceLength, srcStart, srcEnd, sourceText, displayText)
            return TextOffsetMapping(
                sourceLength = sourceLength,
                displayLength = srcStart.size,
                srcStart = srcStart,
                srcEnd = srcEnd,
                sourceText = sourceText,
                displayText = displayText
            )
        }

        private fun validateSpans(
            sourceLength: Int,
            srcStart: IntArray,
            srcEnd: IntArray,
            sourceText: String?,
            displayText: String?
        ) {
            require(sourceLength >= 0) { "sourceLength must be non-negative, got $sourceLength" }
            require(srcStart.size == srcEnd.size) {
                "srcStart.size (${srcStart.size}) must equal srcEnd.size (${srcEnd.size})"
            }
            if (sourceText != null) {
                require(sourceText.length == sourceLength) {
                    "sourceText.length (${sourceText.length}) must equal sourceLength ($sourceLength)"
                }
            }
            if (displayText != null) {
                require(displayText.length == srcStart.size) {
                    "displayText.length (${displayText.length}) must equal srcStart.size (${srcStart.size})"
                }
            }
            for (d in srcStart.indices) {
                val s = srcStart[d]
                val e = srcEnd[d]
                require(s in 0..sourceLength && e in 0..sourceLength) {
                    "Source span [$s, $e) at display index $d out of bounds [0, $sourceLength]"
                }
                require(s <= e) {
                    "srcStart[$d] ($s) must be <= srcEnd[$d] ($e)"
                }
                if (d > 0) {
                    require(srcStart[d - 1] <= s) {
                        "srcStart must be monotonically non-decreasing at $d: ${srcStart[d - 1]} > $s"
                    }
                    require(srcEnd[d - 1] <= e) {
                        "srcEnd must be monotonically non-decreasing at $d: ${srcEnd[d - 1]} > $e"
                    }
                }
            }
        }

        internal fun isInsideSurrogatePair(text: String, offset: Int): Boolean {
            if (offset <= 0 || offset >= text.length) return false
            return Character.isHighSurrogate(text[offset - 1]) && Character.isLowSurrogate(text[offset])
        }

        private fun normalizeInputOffset(offset: Int, text: String?, bias: MappingBias): Int {
            if (text == null || !isInsideSurrogatePair(text, offset)) return offset
            return when (bias) {
                MappingBias.START -> offset - 1
                MappingBias.END -> offset + 1
            }
        }

        private fun normalizeOutputOffset(offset: Int, text: String?, bias: MappingBias): Int {
            if (text == null || !isInsideSurrogatePair(text, offset)) return offset
            return when (bias) {
                MappingBias.START -> offset - 1
                MappingBias.END -> offset + 1
            }
        }

        /** First index `d` in `0..ends.size` where `ends[d] > target`. */
        private fun firstDisplayWithSrcEndGreaterThan(ends: IntArray, target: Int): Int {
            var low = 0
            var high = ends.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (ends[mid] <= target) {
                    low = mid + 1
                } else {
                    high = mid
                }
            }
            return low
        }

        /** First index `d` in `0..starts.size` where `starts[d] >= target`. */
        private fun firstDisplayWithSrcStartAtLeast(starts: IntArray, target: Int): Int {
            var low = 0
            var high = starts.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (starts[mid] < target) {
                    low = mid + 1
                } else {
                    high = mid
                }
            }
            return low
        }
    }
}
