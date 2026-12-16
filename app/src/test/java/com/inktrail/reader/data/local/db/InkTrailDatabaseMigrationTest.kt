package com.inktrail.reader.data.local.db

import androidx.sqlite.db.SupportSQLiteDatabase
import com.inktrail.reader.domain.model.TextCoordSpace
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class InkTrailDatabaseMigrationTest {

    @Test
    fun `MIGRATION_2_3 adds coordSpace column defaulting to LEGACY_DISPLAY without mutating legacy rows`() {
        val migration = InkTrailDatabase.MIGRATION_2_3
        assertEquals(2, migration.startVersion)
        assertEquals(3, migration.endVersion)

        val executedSql = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>()
        every { db.execSQL(capture(executedSql)) } returns Unit

        migration.migrate(db)

        assertEquals(
            listOf(
                "ALTER TABLE books ADD COLUMN coordSpace INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE annotations ADD COLUMN coordSpace INTEGER NOT NULL DEFAULT 0"
            ),
            executedSql
        )
        // Guarantee no UPDATE / DELETE / DROP statement touches legacy offsets, selectedText, or previewText
        for (sql in executedSql) {
            val upper = sql.uppercase()
            assertFalse("Unexpected UPDATE in migration: $sql", upper.contains("UPDATE"))
            assertFalse("Unexpected DELETE in migration: $sql", upper.contains("DELETE"))
            assertFalse("Unexpected DROP in migration: $sql", upper.contains("DROP"))
        }
    }

    @Test
    fun `TextCoordSpace codes and entity-domain conversions preserve LEGACY_DISPLAY and SOURCE_TEXT`() {
        assertEquals(0, TextCoordSpace.LEGACY_DISPLAY.code)
        assertEquals(1, TextCoordSpace.SOURCE_TEXT.code)
        assertEquals(TextCoordSpace.LEGACY_DISPLAY, TextCoordSpace.fromCode(0))
        assertEquals(TextCoordSpace.SOURCE_TEXT, TextCoordSpace.fromCode(1))
        assertThrows(IllegalArgumentException::class.java) { TextCoordSpace.fromCode(99) }

        val legacyBook = BookEntity(
            id = "b1",
            title = "测试书",
            filePath = "/tmp/b1.txt",
            fileSizeBytes = 1024L,
            charsetName = "UTF-8",
            totalChapters = 3,
            currentChapterIndex = 1,
            currentCharOffset = 88,
            lastReadAt = 100L,
            createdAt = 50L
        )
        assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, legacyBook.coordSpace)
        assertEquals(TextCoordSpace.LEGACY_DISPLAY, legacyBook.toDomain().coordSpace)
        assertEquals(88, legacyBook.toDomain().currentCharOffset)

        val sourceBook = legacyBook.toDomain().copy(coordSpace = TextCoordSpace.SOURCE_TEXT).toEntity()
        assertEquals(TextCoordSpace.SOURCE_TEXT.code, sourceBook.coordSpace)

        val legacyAnnotation = AnnotationEntity(
            id = 5L,
            bookId = "b1",
            chapterIndex = 1,
            startOffset = 10,
            endOffset = 20,
            selectedText = "保留旧摘录",
            noteContent = "旧批注",
            colorHex = 0xFFFFE082L,
            isBookmark = false,
            createdAt = 123L
        )
        assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, legacyAnnotation.coordSpace)
        assertEquals(TextCoordSpace.LEGACY_DISPLAY, legacyAnnotation.toDomain().coordSpace)
        assertEquals("保留旧摘录", legacyAnnotation.toDomain().selectedText)

        val sourceAnnotation = legacyAnnotation.toDomain()
            .copy(coordSpace = TextCoordSpace.SOURCE_TEXT)
            .toEntity()
        assertEquals(TextCoordSpace.SOURCE_TEXT.code, sourceAnnotation.coordSpace)
    }
}
