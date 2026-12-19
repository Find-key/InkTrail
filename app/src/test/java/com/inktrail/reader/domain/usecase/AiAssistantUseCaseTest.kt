package com.inktrail.reader.domain.usecase

import com.inktrail.reader.domain.model.Book
import com.inktrail.reader.domain.model.Chapter
import com.inktrail.reader.domain.repository.BookRepository
import com.inktrail.reader.engine.ai.AiReadingEngine
import com.inktrail.reader.engine.ai.LlmClient
import com.inktrail.reader.engine.ai.LlmConfig
import com.inktrail.reader.engine.ai.LlmJsonCodec
import com.inktrail.reader.engine.ai.ReadContentBuilder
import com.inktrail.reader.engine.cleaner.TextCleaner
import com.inktrail.reader.engine.cleaner.TextCleanerOptions
import com.inktrail.reader.engine.search.BookSearchEngine
import com.inktrail.reader.engine.search.ReadingAnchor
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAssistantUseCaseTest {
    private val book = Book("b", "本地书", "unused", 0, "UTF-8", 3, 0, 0, 0, 0)
    private val chapters = List(3) { Chapter(it.toLong(), "b", it, "章节$it", 0, 100) }
    private val repo = mockk<BookRepository>()
    private val config = LlmConfig("unused", "unused", "unused")
    private val options = TextCleanerOptions(normalizeParagraphIndent = true)
    private var prompt = ""
    private val client = object : LlmClient {
        override fun complete(
            config: LlmConfig,
            messages: List<LlmJsonCodec.ChatMessage>,
            temperature: Double,
            maxTokens: Int?
        ): String {
            prompt = messages.last().content
            return """{"overview":"测试","explanation":"测试","characters":[{"name":"小墨"}],"relations":[]}"""
        }
    }
    private val ai = AiAssistantUseCase(repo, TextCleaner(), BookSearchEngine(), AiReadingEngine(client), Dispatchers.Unconfined)

    init {
        coEvery { repo.getChapters("b") } returns chapters
    }

    @Test
    fun `summary and graph stop at source page end after whitespace deletion`() = runTest {
        val read = "\uFEFF\r\n\r\n\r\n\r\n只见\r\n远处Kotlin。"
        coEvery { repo.readChapterRawText(book, chapters[0]) } returns read + "未读秘密"
        val anchor = ReadingAnchor(0, read.length)
        ai.generatePlotSummary(config, book, anchor, options)
        assertTrue(prompt.contains("只见远处 Kotlin。"))
        assertFalse(prompt.contains("未"))
        ai.generateCharacterGraph(config, book, anchor, options)
        assertTrue(prompt.contains("只见远处 Kotlin。"))
        assertFalse(prompt.contains("未"))
    }

    @Test
    fun `term quotes use source offsets and neither quotes nor context include the suffix`() = runTest {
        val raw = "\uFEFF\r\n\r\n前文中的墨辙，随后又提到墨辙未读秘密"
        coEvery { repo.readChapterRawText(book, chapters[0]) } returns raw
        val selected = raw.lastIndexOf("墨辙")
        val result = ai.explainTerm(config, book, "墨辙", 0, selected, selected + 2, options)
        val reference = result.references.single()
        assertEquals(raw.indexOf("墨辙"), reference.charOffset)
        assertEquals(1, Regex("墨辙").findAll(reference.quote).count())
        assertTrue(prompt.contains("又提到墨辙"))
        assertFalse(prompt.contains("未读"))
    }

    @Test
    fun `recent budget prevents earlier and future chapter reads and includes the latest sentence`() = runTest {
        val read = "甲".repeat(40_000) + "已读末尾。"
        coEvery { repo.readChapterRawText(book, chapters[1]) } returns read + "未读"
        val result = ai.generatePlotSummary(config, book, ReadingAnchor(1, read.length), options)
        assertTrue(result.wasTruncated)
        val body = prompt.substringAfter("--- 已读正文开始 ---\n").substringBefore("\n--- 已读正文结束 ---")
        assertTrue(body.endsWith("已读末尾。"))
        assertTrue(body.length <= ReadContentBuilder.DEFAULT_MAX_CHARS)
        coVerify(exactly = 1) { repo.readChapterRawText(any(), any()) }
    }
}
