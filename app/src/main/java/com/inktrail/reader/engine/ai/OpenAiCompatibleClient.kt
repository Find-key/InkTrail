package com.inktrail.reader.engine.ai

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

interface LlmClient {
    fun complete(
        config: LlmConfig,
        messages: List<LlmJsonCodec.ChatMessage>,
        temperature: Double = 0.3,
        maxTokens: Int? = null
    ): String
}

/**
 * Pure-Kotlin HTTP client for any OpenAI-compatible `/chat/completions` endpoint,
 * with automatic exponential-backoff retries on transient network / 429 / 5xx errors.
 */
class OpenAiCompatibleClient(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 90_000,
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val retryDelayMs: (Int) -> Long = { attempt -> 600L * (1L shl attempt) }
) : LlmClient {

    override fun complete(
        config: LlmConfig,
        messages: List<LlmJsonCodec.ChatMessage>,
        temperature: Double,
        maxTokens: Int?
    ): String {
        if (!config.isConfigured) {
            throw LlmException("请先在「设置 -> AI 助手配置」中填写 API 地址、密钥和模型名称")
        }
        val endpoint = config.chatCompletionsUrl()
        val url = runCatching { URL(endpoint) }
            .getOrElse { throw LlmException("API 地址格式无效：$endpoint", it) }

        val payload = LlmJsonCodec.buildChatCompletionRequest(
            model = config.model.trim(),
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens
        )

        var lastError: LlmException? = null
        val totalAttempts = maxRetries.coerceAtLeast(0) + 1
        for (attempt in 0 until totalAttempts) {
            if (Thread.currentThread().isInterrupted) {
                throw LlmException("请求已取消")
            }
            try {
                return executeOnce(url, config.apiKey.trim(), payload)
            } catch (e: RetryableLlmException) {
                lastError = e
                if (attempt + 1 >= totalAttempts) break
                val waitMs = retryDelayMs(attempt).coerceAtLeast(0L)
                if (waitMs > 0L) {
                    try {
                        Thread.sleep(waitMs)
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw LlmException("请求已取消", ie)
                    }
                }
            }
        }
        throw lastError ?: LlmException("网络请求失败")
    }

    private fun executeOnce(url: URL, apiKey: String, payload: String): String {
        val conn = (url.openConnection() as? HttpURLConnection)
            ?: throw LlmException("无法建立 HTTP 连接")

        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")

            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }

            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()

            if (status !in 200..299) {
                val detail = LlmJsonCodec.extractErrorMessage(body)
                    ?: body.take(240).ifBlank { "HTTP $status" }
                val message = "请求失败 ($status)：$detail"
                if (status == 429 || status in 500..599) {
                    throw RetryableLlmException(message)
                }
                throw LlmException(message)
            }

            LlmJsonCodec.extractAssistantContent(body)
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            throw RetryableLlmException("网络请求失败：${e.message ?: e::class.simpleName}", e)
        } finally {
            conn.disconnect()
        }
    }

    private class RetryableLlmException(message: String, cause: Throwable? = null) :
        LlmException(message, cause)

    companion object {
        const val DEFAULT_MAX_RETRIES = 2
    }
}
