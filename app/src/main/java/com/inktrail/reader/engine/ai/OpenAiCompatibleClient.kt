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
 * Pure-Kotlin HTTP client for any OpenAI-compatible `/chat/completions` endpoint.
 */
class OpenAiCompatibleClient(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 90_000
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

        val conn = (url.openConnection() as? HttpURLConnection)
            ?: throw LlmException("无法建立 HTTP 连接")

        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")

            val payload = LlmJsonCodec.buildChatCompletionRequest(
                model = config.model.trim(),
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens
            )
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
                throw LlmException("请求失败 ($status)：$detail")
            }

            LlmJsonCodec.extractAssistantContent(body)
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            throw LlmException("网络请求失败：${e.message ?: e::class.simpleName}", e)
        } finally {
            conn.disconnect()
        }
    }
}
