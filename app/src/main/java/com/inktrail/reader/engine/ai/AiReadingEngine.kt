package com.inktrail.reader.engine.ai

/**
 * Pure-Kotlin AI reading assistant that builds spoiler-free prompts from the already-read
 * portion of a book and parses structured plot summaries & character relationship graphs.
 */
class AiReadingEngine(
    private val client: LlmClient
) {

    fun testConnection(config: LlmConfig): String {
        return client.complete(
            config = config,
            messages = listOf(
                LlmJsonCodec.ChatMessage("user", "请仅回复：OK")
            ),
            temperature = 0.0,
            maxTokens = 16
        )
    }

    fun generatePlotSummary(
        config: LlmConfig,
        bookTitle: String,
        readContent: ReadContentExcerpt
    ): PlotSummaryResult {
        if (readContent.text.isBlank()) {
            throw LlmException("当前已读内容为空，请先阅读部分正文后再生成剧情总结")
        }

        val systemPrompt = """
            你是一位严谨的小说阅读助手。
            【严格防剧透原则】你只能依据用户提供的「已读正文片段」进行总结。
            严禁补充、推测或剧透未在片段中出现的后续剧情、人物结局或隐藏设定（即使你通过书名认出了这部作品）。
            请使用简体中文输出，且严格返回 JSON 对象（不要输出多余解释），格式如下：
            {
              "overview": "2~4句话概括目前已读剧情的整体脉络",
              "key_events": ["关键事件1", "关键事件2", "..."],
              "current_situation": "截至当前阅读位置，主角/主要角色正面临的处境与悬念"
            }
        """.trimIndent()

        val userPrompt = buildString {
            append("书名：").append(bookTitle).append('\n')
            append("已读范围：").append(readContent.chapterRangeLabel).append('\n')
            if (readContent.wasTruncated) {
                append("（注：已读文本较长，以下为截至当前阅读位置的节选）\n")
            }
            append("\n--- 已读正文开始 ---\n")
            append(readContent.text)
            append("\n--- 已读正文结束 ---")
        }

        val raw = client.complete(
            config = config,
            messages = listOf(
                LlmJsonCodec.ChatMessage("system", systemPrompt),
                LlmJsonCodec.ChatMessage("user", userPrompt)
            ),
            temperature = 0.2
        )

        return parsePlotSummary(raw, readContent)
    }

    fun generateCharacterGraph(
        config: LlmConfig,
        bookTitle: String,
        readContent: ReadContentExcerpt
    ): CharacterGraphResult {
        if (readContent.text.isBlank()) {
            throw LlmException("当前已读内容为空，请先阅读部分正文后再生成人物关系图")
        }

        val systemPrompt = """
            你是一位严谨的小说人物分析助手。
            【严格防剧透原则】你只能依据用户提供的「已读正文片段」提取已登场人物及其当前已展现的关系。
            严禁补充、推测或剧透未在片段中登场的角色或后续关系变化（即使你通过书名认出了这部作品）。
            请提取 3~10 位最核心的已登场人物，严格返回 JSON 对象（不要输出多余解释），格式如下：
            {
              "characters": [
                {
                  "id": "c1",
                  "name": "人物姓名",
                  "role": "身份定位（如：主角/同伴/反派/配角，不超过6字）",
                  "description": "基于已读内容的一句话人物简介"
                }
              ],
              "relations": [
                {
                  "source": "c1",
                  "target": "c2",
                  "relation": "简短关系标签（2~6字，如：同伴、师徒、敌对）",
                  "detail": "基于已读内容的关系说明"
                }
              ]
            }
        """.trimIndent()

        val userPrompt = buildString {
            append("书名：").append(bookTitle).append('\n')
            append("已读范围：").append(readContent.chapterRangeLabel).append('\n')
            if (readContent.wasTruncated) {
                append("（注：已读文本较长，以下为截至当前阅读位置的节选）\n")
            }
            append("\n--- 已读正文开始 ---\n")
            append(readContent.text)
            append("\n--- 已读正文结束 ---")
        }

        val raw = client.complete(
            config = config,
            messages = listOf(
                LlmJsonCodec.ChatMessage("system", systemPrompt),
                LlmJsonCodec.ChatMessage("user", userPrompt)
            ),
            temperature = 0.2
        )

        return parseCharacterGraph(raw, readContent)
    }

    fun explainTerm(
        config: LlmConfig,
        bookTitle: String,
        term: String,
        surroundingContext: String,
        earlierReferences: List<TermReference>
    ): TermExplanationResult {
        val cleanTerm = term.trim()
        if (cleanTerm.isEmpty()) {
            throw LlmException("请先选择需要解释的词句")
        }

        val systemPrompt = """
            你是一位严谨的小说阅读词条助手。
            【严格防剧透原则】你只能依据用户提供的「当前语境」与「前文出现片段」来解释该词条或专有名词。
            如果前文中已有设定说明或人物/物品背景，请优先依据前文进行解释；如果前文中未直接解释（例如通用成语、文化典故、外来词或游戏术语），可结合常识给出简明解释，但严禁剧透未在已读内容中出现的后续剧情或反转（即使你认识这部作品）。
            请使用简体中文严格返回 JSON 对象（不要输出多余解释），格式如下：
            {
              "source": "基于前文" 或 "AI 释义",
              "explanation": "清晰准确的词条解释（2~5句话）"
            }
        """.trimIndent()

        val userPrompt = buildString {
            append("书名：").append(bookTitle).append('\n')
            append("待解释词条：").append(cleanTerm).append('\n')
            if (surroundingContext.isNotBlank()) {
                append("\n当前阅读语境：\n").append(surroundingContext).append('\n')
            }
            if (earlierReferences.isNotEmpty()) {
                append("\n前文检索到的相关片段：\n")
                earlierReferences.forEachIndexed { idx, ref ->
                    append("${idx + 1}. [${ref.chapterTitle}] ${ref.quote}\n")
                }
            } else {
                append("\n前文检索结果：未在前文中检索到其他出现位置。\n")
            }
        }

        val raw = client.complete(
            config = config,
            messages = listOf(
                LlmJsonCodec.ChatMessage("system", systemPrompt),
                LlmJsonCodec.ChatMessage("user", userPrompt)
            ),
            temperature = 0.2
        )

        return parseTermExplanation(raw, cleanTerm, earlierReferences)
    }

    internal fun parseTermExplanation(
        raw: String,
        term: String,
        earlierReferences: List<TermReference>
    ): TermExplanationResult {
        val obj = runCatching { LlmJsonCodec.parseJsonObject(raw) }.getOrNull()
        if (obj == null) {
            return TermExplanationResult(
                term = term,
                sourceLabel = if (earlierReferences.isNotEmpty()) "基于前文" else "AI 释义",
                explanation = raw.trim(),
                references = earlierReferences
            )
        }
        val source = obj["source"]?.toString()?.trim().orEmpty()
            .ifEmpty { if (earlierReferences.isNotEmpty()) "基于前文" else "AI 释义" }
        val explanation = obj["explanation"]?.toString()?.trim().orEmpty()
            .ifEmpty { raw.trim() }
        return TermExplanationResult(
            term = term,
            sourceLabel = source,
            explanation = explanation,
            references = earlierReferences
        )
    }

    internal fun parsePlotSummary(
        raw: String,
        readContent: ReadContentExcerpt
    ): PlotSummaryResult {
        val obj = runCatching { LlmJsonCodec.parseJsonObject(raw) }.getOrNull()
        if (obj == null) {
            // Graceful fallback if a model returns plain text instead of JSON.
            return PlotSummaryResult(
                overview = raw.trim(),
                keyEvents = emptyList(),
                currentSituation = "",
                readChapterRange = readContent.chapterRangeLabel,
                wasTruncated = readContent.wasTruncated
            )
        }
        val overview = obj["overview"]?.toString()?.trim().orEmpty()
        val events = (obj["key_events"] as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()
        val current = obj["current_situation"]?.toString()?.trim().orEmpty()
        return PlotSummaryResult(
            overview = overview.ifEmpty { raw.trim() },
            keyEvents = events,
            currentSituation = current,
            readChapterRange = readContent.chapterRangeLabel,
            wasTruncated = readContent.wasTruncated
        )
    }

    internal fun parseCharacterGraph(
        raw: String,
        readContent: ReadContentExcerpt
    ): CharacterGraphResult {
        val obj = LlmJsonCodec.parseJsonObject(raw)
        val rawChars = obj["characters"] as? List<*> ?: emptyList<Any?>()
        val characters = rawChars.mapIndexedNotNull { idx, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val name = map["name"]?.toString()?.trim().orEmpty()
            if (name.isEmpty()) return@mapIndexedNotNull null
            val id = map["id"]?.toString()?.trim().orEmpty().ifEmpty { "c${idx + 1}" }
            val role = map["role"]?.toString()?.trim().orEmpty().ifEmpty { "角色" }
            val desc = map["description"]?.toString()?.trim().orEmpty()
            CharacterNode(id = id, name = name, role = role, description = desc)
        }
        if (characters.isEmpty()) {
            throw LlmException("未能从已读内容中提取到有效人物信息")
        }
        val validIds = characters.map { it.id }.toSet()
        val nameToId = characters.associate { it.name to it.id }

        val rawRelations = obj["relations"] as? List<*> ?: emptyList<Any?>()
        val relations = rawRelations.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val rawSrc = map["source"]?.toString()?.trim().orEmpty()
            val rawDst = map["target"]?.toString()?.trim().orEmpty()
            val src = if (rawSrc in validIds) rawSrc else nameToId[rawSrc]
            val dst = if (rawDst in validIds) rawDst else nameToId[rawDst]
            if (src == null || dst == null || src == dst) return@mapNotNull null
            val relation = map["relation"]?.toString()?.trim().orEmpty().ifEmpty { "关联" }
            val detail = map["detail"]?.toString()?.trim().orEmpty()
            CharacterRelation(sourceId = src, targetId = dst, relation = relation, detail = detail)
        }

        return CharacterGraphResult(
            characters = characters,
            relations = relations,
            readChapterRange = readContent.chapterRangeLabel,
            wasTruncated = readContent.wasTruncated
        )
    }
}

data class ReadContentExcerpt(
    val text: String,
    val chapterRangeLabel: String,
    val wasTruncated: Boolean
)
