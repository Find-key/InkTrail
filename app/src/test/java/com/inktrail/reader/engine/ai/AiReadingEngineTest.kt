package com.inktrail.reader.engine.ai

import com.inktrail.reader.engine.importer.InlineImageMarker
import com.inktrail.reader.engine.importer.InlineStyleMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiReadingEngineTest {

    @Test
    fun `json codec builds valid request and extracts assistant content`() {
        val req = LlmJsonCodec.buildChatCompletionRequest(
            model = "gpt-4o-mini",
            messages = listOf(
                LlmJsonCodec.ChatMessage("system", "Line1\n\"Quoted\""),
                LlmJsonCodec.ChatMessage("user", "你好")
            ),
            temperature = 0.2,
            maxTokens = 128
        )
        val parsedReq = LlmJsonCodec.parse(req) as Map<*, *>
        assertEquals("gpt-4o-mini", parsedReq["model"])
        assertEquals(128L, parsedReq["max_tokens"])

        val response = """
            {
              "id": "chatcmpl-1",
              "choices": [
                {
                  "index": 0,
                  "message": {
                    "role": "assistant",
                    "content": "  OK  "
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("OK", LlmJsonCodec.extractAssistantContent(response))
    }

    @Test
    fun `read content builder strips markers and enforces budget`() {
        val marker = InlineImageMarker.encode("69475.jpg", 1081, 1600)
        val styled = "${InlineStyleMarker.ESCAPE}B重点${InlineStyleMarker.ESCAPE}b正文"
        val sanitized = ReadContentBuilder.sanitizeForLlm("第一段\n$marker\n$styled")
        assertEquals("第一段\n重点正文", sanitized)

        val slices = (0 until 5).map { idx ->
            ReadContentBuilder.ReadChapterSlice(
                chapterIndex = idx,
                title = "第 ${idx + 1} 章",
                cleanedText = "内容".repeat(300)
            )
        }
        val excerpt = ReadContentBuilder.buildExcerpt(slices, maxChars = 1500)
        assertTrue(excerpt.wasTruncated)
        assertEquals("第 1–5 章（截至当前页）", excerpt.chapterRangeLabel)
        assertTrue(excerpt.text.length <= 1600)
        assertTrue(excerpt.text.contains("第 5 章"))
    }

    @Test
    fun `ai reading engine parses plot summary and character graph with markdown fences`() {
        val fakeClient = object : LlmClient {
            override fun complete(
                config: LlmConfig,
                messages: List<LlmJsonCodec.ChatMessage>,
                temperature: Double,
                maxTokens: Int?
            ): String {
                val userPrompt = messages.last().content
                return if (messages.first().content.contains("剧情")) {
                    """
                    ```json
                    {
                      "overview": "和真意外转生并与女神阿克娅来到异世界。",
                      "key_events": ["和真在车祸中丧生", "选择带走阿克娅"],
                      "current_situation": "两人刚抵达新手城镇准备注册冒险者。"
                    }
                    ```
                    """.trimIndent()
                } else {
                    assertTrue(userPrompt.contains("第 1–2 章"))
                    """
                    {
                      "characters": [
                        {"id": "c1", "name": "佐藤和真", "role": "主角", "description": "转生到异世界的少年"},
                        {"id": "c2", "name": "阿克娅", "role": "同伴", "description": "水之女神"}
                      ],
                      "relations": [
                        {"source": "c1", "target": "c2", "relation": "同伴", "detail": "被迫一起前往异世界"},
                        {"source": "c1", "target": "c99", "relation": "无效", "detail": "应被过滤"}
                      ]
                    }
                    """.trimIndent()
                }
            }
        }

        val engine = AiReadingEngine(fakeClient)
        val config = LlmConfig("https://api.example.com/v1", "sk-test", "test-model")
        val excerpt = ReadContentExcerpt("正文片段", "第 1–2 章（截至当前页）", false)

        val summary = engine.generatePlotSummary(config, "素晴", excerpt)
        assertFalse(summary.wasTruncated)
        assertEquals(2, summary.keyEvents.size)
        assertTrue(summary.overview.contains("和真"))

        val graph = engine.generateCharacterGraph(config, "素晴", excerpt)
        assertEquals(2, graph.characters.size)
        assertEquals(1, graph.relations.size)
        assertEquals("同伴", graph.relations[0].relation)
    }

    @Test
    fun `ai reading engine explains term with earlier references`() {
        val fakeClient = object : LlmClient {
            override fun complete(
                config: LlmConfig,
                messages: List<LlmJsonCodec.ChatMessage>,
                temperature: Double,
                maxTokens: Int?
            ): String {
                val userPrompt = messages.last().content
                assertTrue(userPrompt.contains("冒险者公会"))
                assertTrue(userPrompt.contains("第一章"))
                return """
                    {
                      "source": "基于前文",
                      "explanation": "阿克塞尔城内供冒险者注册、接取讨伐任务与领取报酬的机构。"
                    }
                """.trimIndent()
            }
        }

        val engine = AiReadingEngine(fakeClient)
        val config = LlmConfig("https://api.example.com/v1", "sk-test", "test-model")
        val refs = listOf(
            TermReference(
                chapterIndex = 1,
                chapterTitle = "第一章",
                charOffset = 420,
                quote = "我们一起前往冒险者公会办理了注册手续。"
            )
        )
        val result = engine.explainTerm(
            config = config,
            bookTitle = "素晴",
            term = "冒险者公会",
            surroundingContext = "……于是再次来到了冒险者公会。",
            earlierReferences = refs
        )
        assertEquals("冒险者公会", result.term)
        assertEquals("基于前文", result.sourceLabel)
        assertTrue(result.explanation.contains("冒险者"))
        assertEquals(1, result.references.size)
        assertEquals(420, result.references[0].charOffset)
    }

    @Test
    fun `http client retries transient 503 and succeeds on retry`() {
        val server = java.net.ServerSocket(0)
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val thread = Thread {
            while (attempts.get() < 2 && !server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                sock.use {
                    val idx = attempts.incrementAndGet()
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val (status, body) = if (idx == 1) {
                        "503 Service Unavailable" to """{"error":{"message":"busy"}}"""
                    } else {
                        "200 OK" to """{"choices":[{"message":{"content":"OK"}}]}"""
                    }
                    val resp = "HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                    sock.getOutputStream().write(resp.toByteArray())
                    sock.getOutputStream().flush()
                }
            }
        }
        thread.start()

        try {
            val client = OpenAiCompatibleClient(maxRetries = 2, retryDelayMs = { 0L })
            val config = LlmConfig("http://127.0.0.1:${server.localPort}/v1", "sk-test", "test-model")
            val reply = client.complete(config, listOf(LlmJsonCodec.ChatMessage("user", "hi")))
            assertEquals("OK", reply)
            assertEquals(2, attempts.get())
        } finally {
            server.close()
            thread.join(2000)
        }
    }
}
