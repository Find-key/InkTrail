package com.inktrail.reader.domain.model

/**
 * Domain entity representing an imported local book and its persistent reading anchor.
 */
data class Book(
    val id: String,
    val title: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val charsetName: String,
    val totalChapters: Int,
    val currentChapterIndex: Int,
    val currentCharOffset: Int,
    val lastReadAt: Long,
    val createdAt: Long,
    val coverPath: String? = null,
    val format: BookFormat = BookFormat.TXT,
    val hasInlineImages: Boolean = false,
    val readingTimeSeconds: Long = 0L,
    val coordSpace: TextCoordSpace = TextCoordSpace.LEGACY_DISPLAY
) {
    /**
     * Approximate chapter-based completion ratio in [0f, 1f] for bookshelf display.
     */
    val progressFraction: Float
        get() {
            if (totalChapters <= 0) return 0f
            if (currentChapterIndex == 0 && currentCharOffset == 0) return 0f
            return ((currentChapterIndex + 1).toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
        }
}

fun formatReadingDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    if (safe < 60L) {
        return if (safe == 0L) "0 分钟" else "不足 1 分钟"
    }
    val totalMinutes = safe / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours <= 0L -> "${minutes} 分钟"
        minutes == 0L -> "${hours} 小时"
        else -> "${hours} 小时 ${minutes} 分钟"
    }
}
