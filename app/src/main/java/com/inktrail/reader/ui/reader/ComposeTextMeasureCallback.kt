package com.inktrail.reader.ui.reader

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker
import com.inktrail.reader.engine.paginator.MeasureCallback
import kotlin.math.roundToInt

/**
 * A single paragraph slice inside a rendered [com.inktrail.reader.domain.model.PageSlice],
 * preserving exact character offsets relative to the page slice text.
 */
data class PageParagraph(
    val startOffsetInSlice: Int,
    val endOffsetInSlice: Int,
    val text: String,
    val isBlankLine: Boolean,
    /** Non-null when this paragraph is a block-level inline image placeholder. */
    val imageFileName: String? = null,
    /** Height/width ratio of the referenced image, when known at import time. */
    val imageAspectRatio: Float? = null
) {
    val isImage: Boolean get() = imageFileName != null

    /**
     * True when [text] carries inline emphasis sentinels that are stripped before rendering.
     * Layout offsets are therefore in *visible* coordinates and must be mapped back to raw ones
     * before they can be used as chapter character offsets.
     */
    val hasInlineStyles: Boolean
        get() = !isImage && !isBlankLine && text.indexOf(InlineStyleMarker.ESCAPE) >= 0

    private val visibleTextCache: String by lazy { InlineStyleMarker.parse(text).visible }

    /** Marker-free text actually rendered for this paragraph. */
    val visibleText: String get() = if (hasInlineStyles) visibleTextCache else text

    /** Raw-text index -> visible index map (identity when unstyled). */
    private val rawToVisible: IntArray by lazy {
        if (!hasInlineStyles) return@lazy IntArray(0)
        val map = IntArray(text.length + 1)
        var visible = 0
        var i = 0
        while (i < text.length) {
            map[i] = visible
            if (text[i] == InlineStyleMarker.ESCAPE && i + 1 < text.length) {
                map[i + 1] = visible
                i += 2
                continue
            }
            visible++
            i++
        }
        map[text.length] = visible
        map
    }

    private val visibleToRaw: IntArray by lazy {
        if (!hasInlineStyles) return@lazy IntArray(0)
        val dup = IntArray(visibleText.length + 1) { -1 }
        for (rawIdx in rawToVisible.indices) {
            val visIdx = rawToVisible[rawIdx]
            if (visIdx >= 0 && visIdx < dup.size && dup[visIdx] < 0) dup[visIdx] = rawIdx
        }
        dup
    }

    fun rawToVisibleOffset(rawOffset: Int): Int {
        if (!hasInlineStyles) return rawOffset.coerceIn(0, text.length)
        return rawToVisible[rawOffset.coerceIn(0, text.length)]
    }

    fun visibleToRawOffset(visibleOffset: Int): Int {
        if (!hasInlineStyles) return visibleOffset.coerceIn(0, text.length)
        return visibleToRaw[visibleOffset.coerceIn(0, visibleText.length)]
            .let { if (it < 0) text.length else it }
    }
}

/**
 * Jetpack Compose [TextMeasurer] implementation of [MeasureCallback] that calculates
 * paragraph-aware page boundaries matching [splitPageParagraphs] pixel-for-pixel.
 */
class ComposeTextMeasureCallback(
    private val textMeasurer: TextMeasurer,
    private val bodyTextStyle: TextStyle,
    private val contentWidthPx: Int,
    private val contentHeightPx: Int,
    private val paragraphSpacingPx: Float,
    private val blankLineHeightPx: Float,
    /** Fallback height/width ratio when the container did not record image dimensions. */
    private val defaultImageAspectRatio: Float = DEFAULT_IMAGE_ASPECT_RATIO
) : MeasureCallback {

    override fun measurePageEnd(text: String, startOffset: Int): Int {
        if (startOffset >= text.length) return text.length
        if (contentWidthPx <= 0 || contentHeightPx <= 0) {
            return minOf(text.length, startOffset + FALLBACK_CHARS)
        }

        val maxHeight = contentHeightPx.toFloat()
        var usedHeight = 0f
        var pos = startOffset

        while (pos < text.length) {
            val newlineIdx = text.indexOf('\n', startIndex = pos)
            val paraEnd = if (newlineIdx >= 0) newlineIdx else text.length
            val nextPosAfterNewline = if (newlineIdx >= 0) newlineIdx + 1 else text.length

            // Block image placeholder occupies one line whose height follows the image ratio.
            val markerStartIdx = if (pos < paraEnd) text.indexOf(InlineImageMarker.START, startIndex = pos) else -1
            if (markerStartIdx in pos until paraEnd) {
                val line = text.substring(pos, paraEnd)
                val marker = InlineImageMarker.decodeMarker(line)
                if (marker != null) {
                    val spacingAfter =
                        if (nextPosAfterNewline < text.length) paragraphSpacingPx else 0f
                    val plan = planImageBlock(
                        marker = marker,
                        usedHeight = usedHeight,
                        maxHeight = maxHeight,
                        contentWidth = contentWidthPx,
                        fallbackRatio = defaultImageAspectRatio,
                        minHeight = blankLineHeightPx,
                        spacingAfter = spacingAfter
                    )
                    when (plan) {
                        is ImageBlockPlan.Break -> return pos
                        is ImageBlockPlan.OversizedFirstBlock ->
                            return nextPosAfterNewline.coerceAtMost(text.length)
                        is ImageBlockPlan.Fit -> {
                            // Compose Column lays out children at integer pixel boundaries; ceiling
                            // prevents sub-pixel drift across multiple blocks from clipping the tail.
                            usedHeight = kotlin.math.ceil(plan.heightAfter)
                            pos = nextPosAfterNewline
                            continue
                        }
                    }
                }
            }

            if (pos == paraEnd) {
                // Empty line at current offset: skip top-of-page blank gap without losing offsets.
                if (usedHeight > 0f) {
                    val step = blankLineHeightPx.roundToInt().toFloat()
                    if (usedHeight + step > maxHeight) {
                        return pos
                    }
                    usedHeight += step
                }
                pos = nextPosAfterNewline
                continue
            }

            val windowEnd = minOf(paraEnd, pos + MAX_PARAGRAPH_WINDOW_CHARS)
            val segment = text.substring(pos, windowEnd)
            val layout = textMeasurer.measure(
                text = segment,
                style = bodyTextStyle,
                constraints = Constraints(maxWidth = contentWidthPx)
            )

            for (lineIdx in 0 until layout.lineCount) {
                val lineHeight = layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)
                if (usedHeight > 0f && usedHeight + lineHeight > maxHeight) {
                    val fittedLocalEnd = if (lineIdx == 0) 0 else layout.getLineEnd(lineIdx - 1, visibleEnd = false)
                    val candidateEnd = pos + fittedLocalEnd
                    return if (candidateEnd > startOffset) {
                        candidateEnd
                    } else {
                        (pos + layout.getLineEnd(0, visibleEnd = false))
                            .coerceAtLeast(startOffset + 1)
                            .coerceAtMost(text.length)
                    }
                }
                usedHeight += lineHeight
            }

            if (windowEnd < paraEnd) {
                pos = windowEnd
                continue
            }

            usedHeight = kotlin.math.ceil(usedHeight)
            pos = nextPosAfterNewline
            if (pos < text.length) {
                usedHeight += paragraphSpacingPx.roundToInt().toFloat()
            }
        }

        return pos.coerceAtLeast(startOffset + 1).coerceAtMost(text.length)
    }

    /** Outcome of fitting one image block onto the current page. */
    sealed interface ImageBlockPlan {
        /** Block fits; continue measuring from [heightAfter]. */
        data class Fit(val heightAfter: Float) : ImageBlockPlan

        /** Block does not fit and the page already has content: start a new page here. */
        data object Break : ImageBlockPlan

        /** Block is alone on the page and taller than the viewport: clamp it and end the page. */
        data object OversizedFirstBlock : ImageBlockPlan
    }

    companion object {
        /** Height/width ratio used when a placeholder carries no dimensions (~3:2 portrait). */
        const val DEFAULT_IMAGE_ASPECT_RATIO = 0.66f

        /**
         * Images taller than this fraction of the viewport height are placed on their own
         * standalone page instead of being squeezed between lines of body text.
         */
        const val STANDALONE_IMAGE_HEIGHT_FRACTION = 0.55f

        /**
         * Pure height accounting for a block image so the page never overflows. Extracted from
         * [measurePageEnd] so the budget logic is unit-testable without a real [TextMeasurer].
         */
        /**
         * Painted height of one image block for a given column width. The renderer MUST use this
         * same function so pagination and painting can never disagree.
         */
        fun imageBlockHeightPx(
            ratio: Float?,
            contentWidth: Int,
            maxHeight: Float,
            fallbackRatio: Float = DEFAULT_IMAGE_ASPECT_RATIO,
            minHeight: Float = 0f
        ): Float {
            val effectiveRatio = ratio ?: fallbackRatio
            return (contentWidth * effectiveRatio)
                .coerceAtLeast(minHeight)
                .coerceAtMost(maxHeight)
        }

        fun planImageBlock(
            marker: InlineImageMarker.Marker,
            usedHeight: Float,
            maxHeight: Float,
            contentWidth: Int,
            fallbackRatio: Float = DEFAULT_IMAGE_ASPECT_RATIO,
            minHeight: Float = 0f,
            spacingAfter: Float = 0f
        ): ImageBlockPlan {
            val naturalHeight = imageBlockHeightPx(
                ratio = marker.aspectRatio,
                contentWidth = contentWidth,
                maxHeight = maxHeight,
                fallbackRatio = fallbackRatio,
                minHeight = minHeight
            )
            if (naturalHeight >= maxHeight * STANDALONE_IMAGE_HEIGHT_FRACTION) {
                return if (usedHeight > 0f) ImageBlockPlan.Break else ImageBlockPlan.OversizedFirstBlock
            }
            val remaining = maxHeight - usedHeight

            if (naturalHeight + spacingAfter <= remaining) {
                return ImageBlockPlan.Fit(usedHeight + naturalHeight + spacingAfter)
            }
            if (usedHeight > 0f) return ImageBlockPlan.Break

            // Alone on an empty page: clamp to the viewport instead of overflowing.
            return ImageBlockPlan.OversizedFirstBlock
        }

        private const val MAX_PARAGRAPH_WINDOW_CHARS = 3500
        private const val FALLBACK_CHARS = 400

        fun computeBlankLineHeightPx(fontSizePx: Float, lineHeightMultiplier: Float, paragraphSpacingPx: Float): Float {
            val singleLinePx = fontSizePx * lineHeightMultiplier
            return maxOf(paragraphSpacingPx * 0.65f, singleLinePx * 0.45f).roundToInt().toFloat()
        }

        /**
         * Splits a [PageSlice.text] along '\n' boundaries into display paragraphs while
         * tracking exact slice-relative character offsets and skipping leading empty gaps.
         */
        fun splitPageParagraphs(sliceText: String): List<PageParagraph> {
            if (sliceText.isEmpty()) return emptyList()

            val result = ArrayList<PageParagraph>()
            var pos = 0
            var hasSeenContent = false

            while (pos < sliceText.length) {
                val newlineIdx = sliceText.indexOf('\n', startIndex = pos)
                val paraEnd = if (newlineIdx >= 0) newlineIdx else sliceText.length
                val nextPos = if (newlineIdx >= 0) newlineIdx + 1 else sliceText.length

                if (pos == paraEnd) {
                    if (hasSeenContent && nextPos < sliceText.length) {
                        result += PageParagraph(
                            startOffsetInSlice = pos,
                            endOffsetInSlice = pos,
                            text = "",
                            isBlankLine = true
                        )
                    }
                } else {
                    hasSeenContent = true
                    val raw = sliceText.substring(pos, paraEnd)
                    val marker = InlineImageMarker.decodeMarker(raw)
                    result += PageParagraph(
                        startOffsetInSlice = pos,
                        endOffsetInSlice = paraEnd,
                        text = raw,
                        isBlankLine = false,
                        imageFileName = marker?.fileName,
                        imageAspectRatio = marker?.aspectRatio
                    )
                }
                pos = nextPos
            }
            return result
        }
    }
}
