package com.inktrail.reader.data.local.db

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inktrail.reader.domain.model.TextCoordSpace
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Android SQLite migration test verifying [InkTrailDatabase.MIGRATION_2_3] end-to-end
 * including Room's generated `onValidateSchema` check against v3 entities.
 */
@RunWith(AndroidJUnit4::class)
class InkTrailDatabaseMigrationInstrumentedTest {

    private val dbName = "inktrail-migration-v2-v3-test.db"
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrate2To3_preservesLegacyData_defaultsCoordSpaceToLegacy_andValidatesRoomV3Schema() = runBlocking {
        // 1. Create a genuine v2 SQLite database and populate legacy rows
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `books` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `filePath` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `charsetName` TEXT NOT NULL, `totalChapters` INTEGER NOT NULL, `currentChapterIndex` INTEGER NOT NULL, `currentCharOffset` INTEGER NOT NULL, `lastReadAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `coverPath` TEXT, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `chapters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL, `chapterIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `startByteOffset` INTEGER NOT NULL, `endByteOffset` INTEGER NOT NULL, FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_bookId` ON `chapters` (`bookId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_chapters_bookId_chapterIndex` ON `chapters` (`bookId`, `chapterIndex`)")
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `annotations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL, `chapterIndex` INTEGER NOT NULL, `startOffset` INTEGER NOT NULL, `endOffset` INTEGER NOT NULL, `selectedText` TEXT NOT NULL, `noteContent` TEXT, `colorHex` INTEGER NOT NULL, `isBookmark` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_annotations_bookId` ON `annotations` (`bookId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_annotations_bookId_chapterIndex` ON `annotations` (`bookId`, `chapterIndex`)")

                        db.execSQL(
                            "INSERT INTO `books` (`id`, `title`, `filePath`, `fileSizeBytes`, `charsetName`, `totalChapters`, `currentChapterIndex`, `currentCharOffset`, `lastReadAt`, `createdAt`, `coverPath`) VALUES ('book-v2', '旧版测试书', '/tmp/v2.txt', 2048, 'UTF-8', 2, 1, 42, 1000, 500, '/tmp/cover.png')"
                        )
                        db.execSQL(
                            "INSERT INTO `annotations` (`id`, `bookId`, `chapterIndex`, `startOffset`, `endOffset`, `selectedText`, `noteContent`, `colorHex`, `isBookmark`, `createdAt`) VALUES (1, 'book-v2', 1, 10, 25, '旧划线摘录文本', '旧批注内容', 4294959234, 0, 1001)"
                        )
                        db.execSQL(
                            "INSERT INTO `annotations` (`id`, `bookId`, `chapterIndex`, `startOffset`, `endOffset`, `selectedText`, `noteContent`, `colorHex`, `isBookmark`, `createdAt`) VALUES (2, 'book-v2', 1, 42, 42, '旧书签预览文本', NULL, 4282280089, 1, 1002)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // 2. Open through real Room v3 with MIGRATION_2_3 -> triggers migration + Room's full onValidateSchema
        val roomDb = Room.databaseBuilder(context, InkTrailDatabase::class.java, dbName)
            .addMigrations(InkTrailDatabase.MIGRATION_1_2, InkTrailDatabase.MIGRATION_2_3)
            .build()

        try {
            val migratedBook = roomDb.bookDao().getBookById("book-v2")
            assertNotNull(migratedBook)
            assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, migratedBook!!.coordSpace)
            assertEquals(1, migratedBook.currentChapterIndex)
            assertEquals(42, migratedBook.currentCharOffset)
            assertEquals("/tmp/cover.png", migratedBook.coverPath)

            val legacyHighlights = roomDb.annotationDao().getHighlightsForChapter("book-v2", 1)
            assertEquals(1, legacyHighlights.size)
            val h = legacyHighlights.single()
            assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, h.coordSpace)
            assertEquals(10, h.startOffset)
            assertEquals(25, h.endOffset)
            assertEquals("旧划线摘录文本", h.selectedText)
            assertEquals("旧批注内容", h.noteContent)

            val legacyBookmark = roomDb.annotationDao().getBookmarkForChapter("book-v2", 1)
            assertNotNull(legacyBookmark)
            assertEquals(TextCoordSpace.LEGACY_DISPLAY.code, legacyBookmark!!.coordSpace)
            assertEquals(42, legacyBookmark.startOffset)
            assertEquals(42, legacyBookmark.endOffset)
            assertEquals("旧书签预览文本", legacyBookmark.selectedText)

            // 3. Verify coordSpace isolation on real SQLite: replacing SOURCE_TEXT highlights preserves LEGACY_DISPLAY
            roomDb.annotationDao().replaceChapterHighlightsForCoordSpace(
                bookId = "book-v2",
                chapterIndex = 1,
                coordSpace = TextCoordSpace.SOURCE_TEXT.code,
                highlights = listOf(
                    AnnotationEntity(
                        bookId = "book-v2",
                        chapterIndex = 1,
                        startOffset = 12,
                        endOffset = 30,
                        selectedText = "新原文坐标高亮",
                        noteContent = null,
                        colorHex = 0xFFA5D6A7L,
                        isBookmark = false,
                        createdAt = 2000L,
                        coordSpace = TextCoordSpace.SOURCE_TEXT.code
                    )
                )
            )

            val allAfterSourceWrite = roomDb.annotationDao().getHighlightsForChapter("book-v2", 1)
            assertEquals(2, allAfterSourceWrite.size)
            val preservedLegacy = allAfterSourceWrite.single { it.coordSpace == TextCoordSpace.LEGACY_DISPLAY.code }
            assertEquals(10, preservedLegacy.startOffset)
            assertEquals(25, preservedLegacy.endOffset)
            assertEquals("旧划线摘录文本", preservedLegacy.selectedText)
        } finally {
            roomDb.close()
        }
    }
}
