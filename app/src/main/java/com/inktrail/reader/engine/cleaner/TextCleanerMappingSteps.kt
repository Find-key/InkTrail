package com.inktrail.reader.engine.cleaner

/**
 * Per-step offset-mapping transformations backing [TextCleaner.cleanWithMapping].
 * Each step produces a local [TextOffsetMapping] only when it actually modifies the text,
 * avoiding unnecessary array allocations and compositions on no-op steps.
 */
internal class TextCleanerMappingSteps(
    private val cleaner: TextCleaner
) {
    private data class LineSpan(
        val start: Int,
        val end: Int
    )

    fun cleanWithMapping(rawText: String, options: TextCleanerOptions): CleanedTextResult {
        if (!options.enabled || rawText.isEmpty()) {
            return CleanedTextResult(rawText, TextOffsetMapping.identity(rawText))
        }

        var current = normalizeNewlinesAndTrimEnd(rawText)

        if (options.fixHardLineBreaks) {
            current = mergeHardWrappedLines(current)
        }

        if (options.mergeBlankLines) {
            current = collapseBlankLines(current)
        }

        if (options.addCjkSpacing) {
            current = insertCjkLatinSpacing(current)
        }

        if (options.normalizeParagraphIndent) {
            current = applyParagraphIndent(current)
        }

        return current
    }

    /**
     * Step 1: Strip leading BOM (`\uFEFF`), normalize `\r\n` (2->1 merge) and `\r` (1->1 replace)
     * to `\n`, and trim trailing whitespace on each line.
     * Pre-scans for BOM / CR / trailing whitespace so clean LF-only text returns `identity`
     * with zero `IntArray` or `StringBuilder` allocations.
     */
    private fun normalizeNewlinesAndTrimEnd(rawText: String): CleanedTextResult {
        if (!needsNormalization(rawText)) {
            return CleanedTextResult(rawText, TextOffsetMapping.identity(rawText))
        }

        val len = rawText.length
        val startIdx = if (rawText[0] == '\uFEFF') 1 else 0

        val sb = StringBuilder(len)
        val starts = IntArray(len)
        val ends = IntArray(len)
        var outLen = 0

        var i = startIdx
        while (true) {
            val lineStart = i
            var sepStart = -1
            var sepEnd = -1

            while (i < len) {
                val c = rawText[i]
                if (c == '\r') {
                    sepStart = i
                    if (i + 1 < len && rawText[i + 1] == '\n') {
                        sepEnd = i + 2
                        i += 2
                    } else {
                        sepEnd = i + 1
                        i += 1
                    }
                    break
                } else if (c == '\n') {
                    sepStart = i
                    sepEnd = i + 1
                    i += 1
                    break
                }
                i++
            }

            val lineRawEnd = if (sepStart >= 0) sepStart else len
            var trimmedEnd = lineRawEnd
            while (trimmedEnd > lineStart && rawText[trimmedEnd - 1].isWhitespace()) {
                trimmedEnd--
            }

            for (pos in lineStart until trimmedEnd) {
                sb.append(rawText[pos])
                starts[outLen] = pos
                ends[outLen] = pos + 1
                outLen++
            }

            if (sepStart >= 0) {
                sb.append('\n')
                starts[outLen] = sepStart
                ends[outLen] = sepEnd
                outLen++
            } else {
                break
            }
        }

        val outText = sb.toString()
        val finalStarts = if (outLen == starts.size) starts else starts.copyOf(outLen)
        val finalEnds = if (outLen == ends.size) ends else ends.copyOf(outLen)
        val mapping = TextOffsetMapping.fromTrustedSpans(
            sourceLength = rawText.length,
            srcStart = finalStarts,
            srcEnd = finalEnds,
            sourceText = rawText,
            displayText = outText
        )
        return CleanedTextResult(outText, mapping)
    }

    private fun needsNormalization(rawText: String): Boolean {
        val len = rawText.length
        if (len == 0) return false
        if (rawText[0] == '\uFEFF') return true
        for (i in 0 until len) {
            val c = rawText[i]
            if (c == '\r') return true
            if (c == '\n' && i > 0) {
                val prev = rawText[i - 1]
                if (prev != '\n' && prev.isWhitespace()) return true
            }
        }
        val last = rawText[len - 1]
        return last != '\n' && last.isWhitespace()
    }

    /**
     * Step 2: Merge abnormal hard-wrapped lines.
     * - Chinese/CJK joins delete the `\n` + leading whitespace of the next line.
     * - ASCII-to-ASCII joins replace the `\n` + leading whitespace with a single `' '`
     *   whose source span covers `[prevLineEnd, nextTrimmedStart)`.
     */
    internal fun mergeHardWrappedLines(input: CleanedTextResult): CleanedTextResult {
        val text = input.text
        val spans = splitLineSpans(text)
        if (spans.size <= 1) return input

        // Track merged groups first so no-op inputs allocate zero IntArrays.
        val groupStarts = IntArray(spans.size)
        val groupEnds = IntArray(spans.size)
        var groupCount = 0
        var anyMerged = false

        var i = 0
        while (i < spans.size) {
            val gStart = i
            var currentText = text.substring(spans[i].start, spans[i].end)
            while (i + 1 < spans.size) {
                val nextLineText = text.substring(spans[i + 1].start, spans[i + 1].end)
                if (!cleaner.shouldJoinLines(currentText, nextLineText)) break
                val nextTrimmed = nextLineText.trimStart()
                currentText = cleaner.joinLines(currentText, nextTrimmed)
                anyMerged = true
                i++
            }
            groupStarts[groupCount] = gStart
            groupEnds[groupCount] = i
            groupCount++
            i++
        }

        if (!anyMerged) return input

        val sb = StringBuilder(text.length)
        val outStarts = IntArray(text.length)
        val outEnds = IntArray(text.length)
        var outLen = 0

        for (g in 0 until groupCount) {
            val firstLineIdx = groupStarts[g]
            val lastLineIdx = groupEnds[g]

            val firstSpan = spans[firstLineIdx]
            for (pos in firstSpan.start until firstSpan.end) {
                sb.append(text[pos])
                outStarts[outLen] = pos
                outEnds[outLen] = pos + 1
                outLen++
            }

            var prevLineEnd = firstSpan.end
            for (lineIdx in (firstLineIdx + 1)..lastLineIdx) {
                val nextSpan = spans[lineIdx]
                var nextTrimStart = nextSpan.start
                while (nextTrimStart < nextSpan.end && text[nextTrimStart].isWhitespace()) {
                    nextTrimStart++
                }

                // Match joinLines(left.trimEnd(), rightTrimmedStart) semantics exactly.
                // In the standard cleanWithMapping() pipeline Step 1 already trims trailing
                // whitespace on every line; this rollback handles standalone invocation on
                // untrimmed input and keeps prevLineEnd aligned so the replacement space covers
                // the trimmed left-side whitespace + '\n' + right-side leading whitespace.
                var trimmedLeft = false
                while (outLen > 0 && sb[outLen - 1] != '\n' && sb[outLen - 1].isWhitespace()) {
                    outLen--
                    sb.setLength(outLen)
                    trimmedLeft = true
                }
                if (trimmedLeft) {
                    prevLineEnd = if (outLen > 0 && sb[outLen - 1] != '\n') outEnds[outLen - 1] else firstSpan.start
                }

                if (outLen > 0 && nextTrimStart < nextSpan.end) {
                    val lastChar = sb[outLen - 1]
                    val firstChar = text[nextTrimStart]
                    if (cleaner.isAsciiWordOrPunct(lastChar) && cleaner.isAsciiWordOrPunct(firstChar)) {
                        sb.append(' ')
                        outStarts[outLen] = prevLineEnd
                        outEnds[outLen] = nextTrimStart
                        outLen++
                    }
                }

                for (pos in nextTrimStart until nextSpan.end) {
                    sb.append(text[pos])
                    outStarts[outLen] = pos
                    outEnds[outLen] = pos + 1
                    outLen++
                }
                prevLineEnd = nextSpan.end
            }

            if (g + 1 < groupCount) {
                val sepIdx = spans[lastLineIdx].end
                sb.append('\n')
                outStarts[outLen] = sepIdx
                outEnds[outLen] = sepIdx + 1
                outLen++
            }
        }

        val outText = sb.toString()
        val stepMap = TextOffsetMapping.fromTrustedSpans(
            sourceLength = text.length,
            srcStart = if (outLen == outStarts.size) outStarts else outStarts.copyOf(outLen),
            srcEnd = if (outLen == outEnds.size) outEnds else outEnds.copyOf(outLen),
            sourceText = text,
            displayText = outText
        )
        return CleanedTextResult(outText, input.mapping.compose(stepMap))
    }

    /**
     * Step 3: Collapse leading, trailing, and consecutive blank lines to at most one blank line.
     */
    private fun collapseBlankLines(input: CleanedTextResult): CleanedTextResult {
        val text = input.text
        val spans = splitLineSpans(text)
        val kept = ArrayList<LineSpan>(spans.size)
        var consecutiveBlank = 0

        for (span in spans) {
            if (isSpanBlank(text, span.start, span.end)) {
                if (kept.isNotEmpty() && consecutiveBlank == 0) {
                    kept += LineSpan(span.end, span.end)
                }
                consecutiveBlank++
            } else {
                consecutiveBlank = 0
                kept += span
            }
        }
        while (kept.isNotEmpty() && isSpanBlank(text, kept.last().start, kept.last().end)) {
            kept.removeAt(kept.lastIndex)
        }

        if (kept.size == spans.size && kept.indices.all { kept[it] == spans[it] }) {
            return input
        }

        if (kept.isEmpty()) {
            val emptyMap = TextOffsetMapping.fromTrustedSpans(
                sourceLength = text.length,
                srcStart = IntArray(0),
                srcEnd = IntArray(0),
                sourceText = text,
                displayText = ""
            )
            return CleanedTextResult("", input.mapping.compose(emptyMap))
        }

        val sb = StringBuilder(text.length)
        val outStarts = IntArray(text.length)
        val outEnds = IntArray(text.length)
        var outLen = 0

        for (k in kept.indices) {
            val span = kept[k]
            for (pos in span.start until span.end) {
                sb.append(text[pos])
                outStarts[outLen] = pos
                outEnds[outLen] = pos + 1
                outLen++
            }
            if (k + 1 < kept.size) {
                val sepIdx = span.end
                sb.append('\n')
                outStarts[outLen] = sepIdx
                outEnds[outLen] = sepIdx + 1
                outLen++
            }
        }

        val outText = sb.toString()
        val stepMap = TextOffsetMapping.fromTrustedSpans(
            sourceLength = text.length,
            srcStart = if (outLen == outStarts.size) outStarts else outStarts.copyOf(outLen),
            srcEnd = if (outLen == outEnds.size) outEnds else outEnds.copyOf(outLen),
            sourceText = text,
            displayText = outText
        )
        return CleanedTextResult(outText, input.mapping.compose(stepMap))
    }

    /**
     * Step 4: Insert synthetic `' '` between CJK ideograph/kana and ASCII letter/digit
     * using RIGHT anchor `[i, i)`.
     */
    private fun insertCjkLatinSpacing(input: CleanedTextResult): CleanedTextResult {
        val text = input.text
        if (text.length < 2) return input

        var insertCount = 0
        for (i in 1 until text.length) {
            if (needsCjkLatinSpace(text[i - 1], text[i])) {
                insertCount++
            }
        }
        if (insertCount == 0) return input

        val outLen = text.length + insertCount
        val sb = StringBuilder(outLen)
        val outStarts = IntArray(outLen)
        val outEnds = IntArray(outLen)
        var outIdx = 0

        for (i in text.indices) {
            val curr = text[i]
            if (i > 0 && needsCjkLatinSpace(text[i - 1], curr)) {
                sb.append(' ')
                outStarts[outIdx] = i
                outEnds[outIdx] = i
                outIdx++
            }
            sb.append(curr)
            outStarts[outIdx] = i
            outEnds[outIdx] = i + 1
            outIdx++
        }

        val outText = sb.toString()
        val stepMap = TextOffsetMapping.fromTrustedSpans(
            sourceLength = text.length,
            srcStart = outStarts,
            srcEnd = outEnds,
            sourceText = text,
            displayText = outText
        )
        return CleanedTextResult(outText, input.mapping.compose(stepMap))
    }

    /**
     * Step 5: Normalize non-heading paragraph indentation to `\u3000\u3000`.
     * Existing exact `\u3000\u3000` indentation is kept as real characters; otherwise leading
     * indent characters are deleted and two synthetic `\u3000` characters are inserted with
     * RIGHT anchor `[stripStart, stripStart)`.
     */
    private fun applyParagraphIndent(input: CleanedTextResult): CleanedTextResult {
        val text = input.text
        val spans = splitLineSpans(text)
        var changed = false
        var estimatedLen = text.length

        val stripStarts = IntArray(spans.size)
        val lineModes = IntArray(spans.size) // 0 = keep verbatim, 1 = blank, 2 = heading/divider, 3 = synthetic indent

        for (idx in spans.indices) {
            val span = spans[idx]
            if (isSpanBlank(text, span.start, span.end)) {
                lineModes[idx] = 1
                stripStarts[idx] = span.end
                if (span.end > span.start) changed = true
            } else {
                var stripStart = span.start
                while (stripStart < span.end && isIndentChar(text[stripStart])) {
                    stripStart++
                }
                stripStarts[idx] = stripStart
                val stripped = text.substring(stripStart, span.end)
                if (cleaner.isHeadingOrDivider(stripped)) {
                    lineModes[idx] = 2
                    if (stripStart > span.start) changed = true
                } else {
                    val alreadyExactIndent =
                        (stripStart - span.start == 2) &&
                            text[span.start] == '\u3000' &&
                            text[span.start + 1] == '\u3000'
                    if (alreadyExactIndent) {
                        lineModes[idx] = 0
                    } else {
                        lineModes[idx] = 3
                        changed = true
                        estimatedLen += 2
                    }
                }
            }
        }

        if (!changed) return input

        val sb = StringBuilder(estimatedLen)
        val outStarts = IntArray(estimatedLen)
        val outEnds = IntArray(estimatedLen)
        var outLen = 0

        for (idx in spans.indices) {
            val span = spans[idx]
            when (lineModes[idx]) {
                0 -> {
                    for (pos in span.start until span.end) {
                        sb.append(text[pos])
                        outStarts[outLen] = pos
                        outEnds[outLen] = pos + 1
                        outLen++
                    }
                }
                1 -> {
                    // Blank line emits empty string
                }
                2 -> {
                    val stripStart = stripStarts[idx]
                    for (pos in stripStart until span.end) {
                        sb.append(text[pos])
                        outStarts[outLen] = pos
                        outEnds[outLen] = pos + 1
                        outLen++
                    }
                }
                3 -> {
                    val stripStart = stripStarts[idx]
                    sb.append('\u3000')
                    outStarts[outLen] = stripStart
                    outEnds[outLen] = stripStart
                    outLen++

                    sb.append('\u3000')
                    outStarts[outLen] = stripStart
                    outEnds[outLen] = stripStart
                    outLen++

                    for (pos in stripStart until span.end) {
                        sb.append(text[pos])
                        outStarts[outLen] = pos
                        outEnds[outLen] = pos + 1
                        outLen++
                    }
                }
            }

            if (idx + 1 < spans.size) {
                val sepIdx = span.end
                sb.append('\n')
                outStarts[outLen] = sepIdx
                outEnds[outLen] = sepIdx + 1
                outLen++
            }
        }

        val outText = sb.toString()
        val stepMap = TextOffsetMapping.fromTrustedSpans(
            sourceLength = text.length,
            srcStart = if (outLen == outStarts.size) outStarts else outStarts.copyOf(outLen),
            srcEnd = if (outLen == outEnds.size) outEnds else outEnds.copyOf(outLen),
            sourceText = text,
            displayText = outText
        )
        return CleanedTextResult(outText, input.mapping.compose(stepMap))
    }

    private fun needsCjkLatinSpace(prev: Char, curr: Char): Boolean {
        return (cleaner.isCjkIdeographOrKana(prev) && cleaner.isLatinOrDigit(curr)) ||
            (cleaner.isLatinOrDigit(prev) && cleaner.isCjkIdeographOrKana(curr))
    }

    private fun isIndentChar(c: Char): Boolean = c == ' ' || c == '\t' || c == '\u3000'

    private fun isSpanBlank(text: String, start: Int, end: Int): Boolean {
        for (i in start until end) {
            if (!text[i].isWhitespace()) return false
        }
        return true
    }

    private fun splitLineSpans(text: String): List<LineSpan> {
        val result = ArrayList<LineSpan>()
        var lineStart = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                result += LineSpan(lineStart, i)
                lineStart = i + 1
            }
        }
        result += LineSpan(lineStart, text.length)
        return result
    }
}
