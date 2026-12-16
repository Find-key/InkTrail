package com.inktrail.reader.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.BookFormat
import com.inktrail.reader.domain.model.TextCoordSpace

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey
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
    val format: String = "TXT",
    val hasInlineImages: Boolean = false,
    val readingTimeSeconds: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val coordSpace: Int = TextCoordSpace.LEGACY_DISPLAY.code
)

fun BookEntity.toDomain(): Book = Book(
    id = id,
    title = title,
    filePath = filePath,
    fileSizeBytes = fileSizeBytes,
    charsetName = charsetName,
    totalChapters = totalChapters,
    currentChapterIndex = currentChapterIndex,
    currentCharOffset = currentCharOffset,
    lastReadAt = lastReadAt,
    createdAt = createdAt,
    coverPath = coverPath,
    format = runCatching { BookFormat.valueOf(format) }.getOrDefault(BookFormat.TXT),
    hasInlineImages = hasInlineImages,
    readingTimeSeconds = readingTimeSeconds,
    coordSpace = TextCoordSpace.fromCode(coordSpace)
)

fun Book.toEntity(): BookEntity = BookEntity(
    id = id,
    title = title,
    filePath = filePath,
    fileSizeBytes = fileSizeBytes,
    charsetName = charsetName,
    totalChapters = totalChapters,
    currentChapterIndex = currentChapterIndex,
    currentCharOffset = currentCharOffset,
    lastReadAt = lastReadAt,
    createdAt = createdAt,
    coverPath = coverPath,
    format = format.name,
    hasInlineImages = hasInlineImages,
    readingTimeSeconds = readingTimeSeconds,
    coordSpace = coordSpace.code
)
