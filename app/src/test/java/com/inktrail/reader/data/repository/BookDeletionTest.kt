package com.inktrail.reader.data.repository

import com.inktrail.reader.data.local.db.BookDao
import com.inktrail.reader.data.local.db.BookEntity
import com.inktrail.reader.data.local.storage.BookFileStorage
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BookDeletionTest {
    @Test
    fun `deletion also cleans cover-only image directories without an inline image flag`() = runTest {
        val dao = mockk<BookDao>(relaxed = true)
        coEvery { dao.getBookById("b") } returns BookEntity("b", "书", "book.txt", 1, "UTF-8", 1, 0, 0, 0, 0, "cover.jpg")
        val storage = mockk<BookFileStorage>(relaxed = true)
        BookRepositoryImpl(dao, mockk(), storage, mockk(), Dispatchers.Unconfined).deleteBook("b")
        verify {
            storage.deleteBookFile("book.txt")
            storage.deleteCoverFile("cover.jpg")
            storage.deleteImagesDir("b")
        }
    }
}
