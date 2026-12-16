package com.inktrail.reader.engine.ai

import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker

/**
 * Builds a spoiler-free plain-text excerpt strictly from chapters/offsets already read by the user.
 */
object ReadContentBuilder {

    const val DEFAULT_MAX_CHARS = 32_000

    data class ReadChapterSlice(
        val chapterIndex: Int,
        val title: String,
        val cleanedText: String
    )

    /**
     * Strips inline image markers and emphasis sentinels so the LLM receives clean prose.
     */
    fun sanitizeForLlm(cleanedText: String): String {
        if (cleanedText.isEmpty()) return ""
        val lines = cleanedText.split('\n').mapNotNull { line ->
            if (InlineImageMarker.isMarker(line)) return@mapNotNull null
            InlineStyleMarker.parse(line).visible
        }
        return lines.joinToString("\n").trim()
    }

    /**
     * Combines already-read chapter slices into a single [ReadContentExcerpt] capped at [maxChars].
     * When total read text exceeds [maxChars], recent chapters are preserved in full and earlier
     * chapters are sampled from their openings so the model still knows early-story context.
     */
    fun buildExcerpt(
        readSlices: List<ReadChapterSlice>,
        maxChars: Int = DEFAULT_MAX_CHARS
    ): ReadContentExcerpt {
        val nonEmpty = readSlices.filter { it.cleanedText.isNotBlank() }
        if (nonEmpty.isEmpty()) {
            return ReadContentExcerpt(
                text = "",
                chapterRangeLabel = "暂无已读内容",
                wasTruncated = false
            )
        }

        val firstIdx = nonEmpty.first().chapterIndex + 1
        val lastIdx = nonEmpty.last().chapterIndex + 1
        val rangeLabel = if (firstIdx == lastIdx) {
            "第 $lastIdx 章（截至当前页）"
        } else {
            "第 $firstIdx–$lastIdx 章（截至当前页）"
        }

        val sections = nonEmpty.map { slice ->
            "【${slice.title}】\n${slice.cleanedText}"
        }
        val totalLen = sections.sumOf { it.length + 2 }
        if (totalLen <= maxChars) {
            return ReadContentExcerpt(
                text = sections.joinToString("\n\n"),
                chapterRangeLabel = rangeLabel,
                wasTruncated = false
            )
        }

        // Keep as many recent chapters as possible within 80% of budget, and reserve 20% for
        // brief openings of earlier chapters so early characters/settings are not forgotten.
        val recentBudget = (maxChars * 0.80).toInt().coerceAtLeast(1000)
        val recentParts = ArrayList<String>()
        var usedRecent = 0
        var firstRecentIdx = sections.size

        for (i in sections.lastIndex downTo 0) {
            val sec = sections[i]
            val cost = sec.length + 2
            if (usedRecent + cost <= recentBudget || recentParts.isEmpty()) {
                val bounded = if (sec.length > recentBudget) sec.takeLast(recentBudget) else sec
                recentParts.add(0, bounded)
                usedRecent += bounded.length + 2
                firstRecentIdx = i
            } else {
                break
            }
        }

        val earlierBudget = (maxChars - usedRecent).coerceAtLeast(0)
        val earlierParts = ArrayList<String>()
        if (firstRecentIdx > 0 && earlierBudget > 200) {
            val perChapter = (earlierBudget / firstRecentIdx).coerceAtLeast(160)
            var usedEarlier = 0
            for (i in 0 until firstRecentIdx) {
                if (usedEarlier >= earlierBudget) break
                val sec = sections[i]
                val snippet = if (sec.length <= perChapter) sec else sec.take(perChapter) + "…"
                if (usedEarlier + snippet.length + 2 <= earlierBudget) {
                    earlierParts += snippet
                    usedEarlier += snippet.length + 2
                }
            }
        }

        val combined = buildString {
            if (earlierParts.isNotEmpty()) {
                append(earlierParts.joinToString("\n\n"))
                append("\n\n……（早期章节部分略去）……\n\n")
            }
            append(recentParts.joinToString("\n\n"))
        }

        return ReadContentExcerpt(
            text = combined,
            chapterRangeLabel = rangeLabel,
            wasTruncated = true
        )
    }
}
