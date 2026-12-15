package com.inktrail.reader.engine.ai

/**
 * OpenAI-compatible LLM endpoint configuration.
 */
data class LlmConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    fun chatCompletionsUrl(): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }
}

/**
 * Structured plot summary generated strictly from the already-read portion of a book.
 */
data class PlotSummaryResult(
    val overview: String,
    val keyEvents: List<String>,
    val currentSituation: String,
    val readChapterRange: String,
    val wasTruncated: Boolean
)

data class CharacterNode(
    val id: String,
    val name: String,
    val role: String,
    val description: String
)

data class CharacterRelation(
    val sourceId: String,
    val targetId: String,
    val relation: String,
    val detail: String
)

/**
 * Character relationship graph extracted strictly from the already-read portion of a book.
 */
data class CharacterGraphResult(
    val characters: List<CharacterNode>,
    val relations: List<CharacterRelation>,
    val readChapterRange: String,
    val wasTruncated: Boolean
)

data class TermReference(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val quote: String
)

/**
 * Spoiler-free term explanation combining earlier-text citations and AI synthesis.
 */
data class TermExplanationResult(
    val term: String,
    val sourceLabel: String,
    val explanation: String,
    val references: List<TermReference>
)

open class LlmException(message: String, cause: Throwable? = null) : Exception(message, cause)
