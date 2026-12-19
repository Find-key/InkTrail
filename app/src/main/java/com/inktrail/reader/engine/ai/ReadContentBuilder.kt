package com.inktrail.reader.engine.ai

import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker

/**
 * Builds a spoiler-free plain-text excerpt strictly from chapters/offsets already read by the user.
 */
object ReadContentBuilder {

    const val DEFAULT_MAX_CHARS = 32_000

    /**
     * Strips inline image markers and emphasis sentinels so the LLM receives clean prose.
     */
    fun sanitizeForLlm(cleanedText: String): String {
        if (cleanedText.isEmpty()) return ""
        if (!InlineImageMarker.containsMarker(cleanedText) && InlineStyleMarker.ESCAPE !in cleanedText) {
            return cleanedText.trim()
        }
        val lines = cleanedText.lineSequence().mapNotNull { line ->
            if (InlineImageMarker.isMarker(line)) return@mapNotNull null
            InlineStyleMarker.parse(line).visible
        }
        return lines.joinToString("\n").trim()
    }

    /** Feed chapters newest first. Only retained text, including headings and separators,
     * counts towards the budget. The caller can stop reading as soon as [full] is true. */
    class RecentExcerpt(maxChars: Int = DEFAULT_MAX_CHARS) {
        private val parts = ArrayDeque<String>()
        private var remaining = maxChars
        private var first = 0
        private var last = 0
        private var truncated = false
        val full: Boolean get() = remaining <= 2

        fun prepend(chapterIndex: Int, title: String, prose: String) {
            if (prose.isBlank()) return
            val available = remaining - if (parts.isEmpty()) 0 else 2
            if (available <= 0) {
                truncated = true
                return
            }
            val heading = "【$title】\n"
            val part = if (heading.length + prose.length <= available) {
                heading + prose
            } else {
                truncated = true
                val prefix = if (heading.length < available) heading else ""
                var start = (prose.length - (available - prefix.length)).coerceAtLeast(0)
                if (start > 0 && prose[start].isLowSurrogate()) start++
                prefix + prose.substring(start)
            }
            if (parts.isEmpty()) last = chapterIndex + 1
            first = chapterIndex + 1
            parts.addFirst(part)
            remaining = if (truncated) 0 else available - part.length
        }

        fun build(skippedEarlier: Boolean = false): ReadContentExcerpt {
            val label = when {
                parts.isEmpty() -> "暂无已读内容"
                first == last -> "第 $last 章（截至当前页）"
                else -> "第 $first–$last 章（截至当前页）"
            }
            return ReadContentExcerpt(parts.joinToString("\n\n"), label, truncated || skippedEarlier)
        }
    }
}
