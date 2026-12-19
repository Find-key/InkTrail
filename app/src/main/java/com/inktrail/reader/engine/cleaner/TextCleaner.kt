package com.inktrail.reader.engine.cleaner

import com.inktrail.reader.engine.converter.ChineseConversionMode
import com.inktrail.reader.engine.converter.ChineseScriptConverter
import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker

/**
 * Configuration options for text layout cleaning.
 * Script conversion is independent of the [enabled] layout switch.
 */
data class TextCleanerOptions(
    val enabled: Boolean = true,
    val mergeBlankLines: Boolean = true,
    val fixHardLineBreaks: Boolean = true,
    val addCjkSpacing: Boolean = true,
    val normalizeParagraphIndent: Boolean = false,
    val chineseConversionMode: ChineseConversionMode = ChineseConversionMode.NONE
)

/**
 * Pure Kotlin typography and layout cleaner for raw TXT chapter text.
 */
class TextCleaner {

    private val mappingSteps = TextCleanerMappingSteps(this)

    fun clean(rawText: String, options: TextCleanerOptions = TextCleanerOptions()): String {
        if (rawText.isEmpty()) return rawText
        if (!options.enabled) {
            return ChineseScriptConverter.convert(rawText, options.chineseConversionMode)
        }

        val normalizedNewlines = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        var lines = normalizedNewlines.split('\n').map { it.trimEnd() }

        if (options.fixHardLineBreaks) {
            lines = mergeHardWrappedLines(lines)
        }

        if (options.mergeBlankLines) {
            lines = collapseBlankLines(lines)
        }

        var result = lines.joinToString("\n")

        if (options.addCjkSpacing) {
            result = insertCjkLatinSpacing(result)
        }

        if (options.normalizeParagraphIndent) {
            result = applyParagraphIndent(result)
        }

        return ChineseScriptConverter.convert(result, options.chineseConversionMode)
    }

    fun cleanWithMapping(
        rawText: String,
        options: TextCleanerOptions = TextCleanerOptions()
    ): CleanedTextResult {
        val result = mappingSteps.cleanWithMapping(rawText, options)
        val converted = ChineseScriptConverter.convert(result.text, options.chineseConversionMode)
        if (converted === result.text) return result
        // Conversion substitutes BMP characters one-for-one; keep the existing source spans.
        return CleanedTextResult(converted, result.mapping.withConvertedText(converted))
    }

    private fun mergeHardWrappedLines(lines: List<String>): List<String> {
        if (lines.size <= 1) return lines
        val merged = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            var current = lines[i]
            while (i + 1 < lines.size && shouldJoinLines(current, lines[i + 1])) {
                val next = lines[i + 1].trimStart()
                current = joinLines(current, next)
                i++
            }
            merged += current
            i++
        }
        return merged
    }

    internal fun shouldJoinLines(currentLine: String, nextLine: String): Boolean {
        val currentTrimmed = InlineStyleMarker.parse(currentLine).visible.trim()
        if (currentTrimmed.isEmpty() || nextLine.isBlank()) return false

        // Do not join into a line that explicitly begins with paragraph indentation.
        if (hasLeadingIndent(nextLine)) return false

        val nextTrimmed = InlineStyleMarker.parse(nextLine).visible.trimStart()
        if (nextTrimmed.isEmpty()) return false
        // Do not merge headings, dividers, image markers, dialogue openings, or list bullets.
        if (InlineImageMarker.isMarker(currentTrimmed) || InlineImageMarker.isMarker(nextTrimmed)) return false
        if (isHeadingOrDivider(currentTrimmed) || isHeadingOrDivider(nextTrimmed)) return false
        if (startsNewParagraphConstruct(nextTrimmed)) return false

        val lastChar = currentTrimmed.last()
        if (lastChar in SENTENCE_END_CHARS) return false

        // Join when current line ends mid-sentence (CJK, ASCII letter/digit, continuation punctuation).
        return isContinuationEnding(lastChar)
    }

    internal fun joinLines(left: String, rightTrimmedStart: String): String {
        val leftTrimmedEnd = left.trimEnd()
        if (leftTrimmedEnd.isEmpty()) return rightTrimmedStart
        if (rightTrimmedStart.isEmpty()) return leftTrimmedEnd

        return if (needsJoinSpace(leftTrimmedEnd, leftTrimmedEnd.length, rightTrimmedStart, 0)) {
            "$leftTrimmedEnd $rightTrimmedStart"
        } else {
            "$leftTrimmedEnd$rightTrimmedStart"
        }
    }

    internal fun needsJoinSpace(left: CharSequence, end: Int, right: String, start: Int): Boolean {
        var l = end
        var r = start
        while (l >= 2 && left[l - 2] == InlineStyleMarker.ESCAPE) l -= 2
        while (r + 1 < right.length && right[r] == InlineStyleMarker.ESCAPE) r += 2
        return l > 0 && r < right.length && isAsciiWordOrPunct(left[l - 1]) && isAsciiWordOrPunct(right[r])
    }

    private fun collapseBlankLines(lines: List<String>): List<String> {
        val out = ArrayList<String>(lines.size)
        var consecutiveBlank = 0
        for (line in lines) {
            if (line.isBlank()) {
                if (out.isNotEmpty() && consecutiveBlank == 0) {
                    out += ""
                }
                consecutiveBlank++
            } else {
                consecutiveBlank = 0
                out += line
            }
        }
        while (out.isNotEmpty() && out.last().isBlank()) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun insertCjkLatinSpacing(text: String): String {
        var start = 0
        val out = StringBuilder()
        forEachSpaceInsertion(text) { at ->
            out.append(text, start, at).append(' ')
            start = at
        }
        return if (start == 0) text else out.append(text, start, text.length).toString()
    }

    // Share the exact insertion boundaries with mapped cleaning, without allocating spans
    // on the search pre-filter path. Never insert inside image names or two-char style tags.
    internal inline fun forEachSpaceInsertion(text: String, insert: (Int) -> Unit) {
        val hasImages = InlineImageMarker.containsMarker(text)
        var i = 0
        var previous = -1
        var boundary = 0
        while (i < text.length) {
            if (hasImages && (i == 0 || text[i - 1] == '\n')) {
                val end = text.indexOf('\n', i).let { if (it < 0) text.length else it }
                if (InlineImageMarker.isMarker(text.substring(i, end))) {
                    previous = -1
                    i = end + 1
                    continue
                }
            }
            val ch = text[i]
            if (ch == InlineStyleMarker.ESCAPE && i + 1 < text.length && text[i + 1] in "BbIi") {
                if (text[i + 1] in "bi") boundary = i + 2
                i += 2
                continue
            }
            if (previous >= 0) {
                val prev = text[previous]
                if ((isCjkIdeographOrKana(prev) && isLatinOrDigit(ch)) ||
                    (isLatinOrDigit(prev) && isCjkIdeographOrKana(ch))
                ) insert(boundary)
            }
            previous = i
            i++
            boundary = i
        }
    }

    private fun applyParagraphIndent(text: String): String {
        val lines = text.split('\n')
        return lines.joinToString("\n") { line ->
            if (line.isBlank()) {
                ""
            } else {
                val stripped = line.trimStart { it == ' ' || it == '\t' || it == '\u3000' }
                if (keepUnindented(stripped)) {
                    stripped
                } else {
                    "\u3000\u3000$stripped"
                }
            }
        }
    }

    internal fun keepUnindented(line: String): Boolean =
        InlineImageMarker.isMarker(line) || isHeadingOrDivider(InlineStyleMarker.parse(line).visible)

    private fun hasLeadingIndent(line: String): Boolean {
        if (line.isEmpty()) return false
        return line.startsWith('\u3000') ||
            line.startsWith('\t') ||
            line.startsWith("  ")
    }

    private fun startsNewParagraphConstruct(trimmed: String): Boolean {
        if (trimmed.isEmpty()) return false
        val first = trimmed.first()
        if (first in OPENING_DIALOGUE_OR_LIST_CHARS) return true
        return NUMBERED_LIST_REGEX.containsMatchIn(trimmed)
    }

    internal fun isHeadingOrDivider(trimmed: String): Boolean {
        if (trimmed.length <= 80 && CHAPTER_HEADING_REGEX.matches(trimmed)) return true
        return DIVIDER_REGEX.matches(trimmed)
    }

    private fun isContinuationEnding(c: Char): Boolean {
        return isCjkIdeographOrKana(c) ||
            isLatinOrDigit(c) ||
            c in CONTINUATION_PUNCT_CHARS
    }

    internal fun isCjkIdeographOrKana(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) || // CJK Unified Ideographs
            (code in 0x3400..0x4DBF) ||    // CJK Extension A
            (code in 0xF900..0xFAFF) ||    // CJK Compatibility Ideographs
            (code in 0x3040..0x309F) ||    // Hiragana
            (code in 0x30A0..0x30FF)       // Katakana
    }

    internal fun isLatinOrDigit(c: Char): Boolean =
        (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9')

    internal fun isAsciiWordOrPunct(c: Char): Boolean =
        c.code in 0x21..0x7E

    companion object {
        private val SENTENCE_END_CHARS = setOf(
            '。', '！', '？', '…', '．', '”', '’', '」', '』', '】', '）',
            '.', '!', '?', '"', '\'', ')', ':', '：', ';', '；', '~', '～'
        )
        private val CONTINUATION_PUNCT_CHARS = setOf(
            '，', '、', '—', '－', ',', '-', '（', '(', '“', '「', '『', '《'
        )
        private val OPENING_DIALOGUE_OR_LIST_CHARS = setOf(
            '“', '「', '『', '•', '·', '※'
        )
        private val NUMBERED_LIST_REGEX = Regex("""^(?:\d+[.、)]|[-*]\s+)""")
        private val DIVIDER_REGEX = Regex("""^[-=*_~—·\s]{3,}$""")
        private val CHAPTER_HEADING_REGEX = Regex(
            """^(?:第[零一二三四五六七八九十百千万两0-9]+[章节回卷集部篇].*|Chapter\s+\d+.*|(?:序[章言]?|楔子|尾声|引子|后记)(?:\s+.*|[：:].*)?|番外.*)$""",
            RegexOption.IGNORE_CASE
        )
    }
}
