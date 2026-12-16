package com.inktrail.reader.engine.ai

/**
 * Pure-Kotlin JSON codec for OpenAI-compatible chat completion requests/responses and
 * structured AI outputs. Avoids `org.json` so all AI engine logic can be unit-tested on JVM.
 */
object LlmJsonCodec {

    data class ChatMessage(
        val role: String,
        val content: String
    )

    fun buildChatCompletionRequest(
        model: String,
        messages: List<ChatMessage>,
        temperature: Double = 0.3,
        maxTokens: Int? = null
    ): String = buildString {
        append('{')
        append("\"model\":\"").append(escapeString(model)).append("\",")
        append("\"temperature\":").append(temperature).append(',')
        if (maxTokens != null) {
            append("\"max_tokens\":").append(maxTokens).append(',')
        }
        append("\"messages\":[")
        messages.forEachIndexed { idx, msg ->
            if (idx > 0) append(',')
            append("{\"role\":\"").append(escapeString(msg.role)).append("\",")
            append("\"content\":\"").append(escapeString(msg.content)).append("\"}")
        }
        append("]}")
    }

    /** Extracts `choices[0].message.content` from an OpenAI-compatible chat completion response. */
    fun extractAssistantContent(responseJson: String): String {
        val root = parse(responseJson) as? Map<*, *>
            ?: throw LlmException("LLM 响应格式无效")
        val error = root["error"] as? Map<*, *>
        if (error != null) {
            val msg = error["message"]?.toString()?.takeIf { it.isNotBlank() } ?: "未知接口错误"
            throw LlmException(msg)
        }
        val choices = root["choices"] as? List<*>
            ?: throw LlmException("LLM 响应缺少 choices 字段")
        val first = choices.firstOrNull() as? Map<*, *>
            ?: throw LlmException("LLM 未返回任何候选内容")
        val message = first["message"] as? Map<*, *>
            ?: throw LlmException("LLM 响应缺少 message 字段")
        val content = message["content"]?.toString()
            ?: throw LlmException("LLM 响应内容为空")
        return content.trim()
    }

    /** Extracts error message from an HTTP error body if present. */
    fun extractErrorMessage(errorBody: String): String? {
        val root = runCatching { parse(errorBody) }.getOrNull() as? Map<*, *> ?: return null
        val error = root["error"] as? Map<*, *> ?: return root["message"]?.toString()
        return error["message"]?.toString()?.takeIf { it.isNotBlank() }
    }

    /**
     * Strips optional markdown code fences (```json ... ```) and parses a JSON object.
     */
    fun parseJsonObject(raw: String): Map<String, Any?> {
        val cleaned = stripMarkdownCodeFence(raw)
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) {
            throw LlmException("模型未返回有效的 JSON 对象")
        }
        val slice = cleaned.substring(start, end + 1)
        val parsed = parse(slice) as? Map<*, *>
            ?: throw LlmException("模型返回的 JSON 根节点不是对象")
        @Suppress("UNCHECKED_CAST")
        return parsed as Map<String, Any?>
    }

    private fun stripMarkdownCodeFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed
        val withoutOpen = trimmed.substring(firstNewline + 1)
        val closeIdx = withoutOpen.lastIndexOf("```")
        return if (closeIdx >= 0) withoutOpen.substring(0, closeIdx).trim() else withoutOpen.trim()
    }

    fun escapeString(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }

    fun parse(json: String): Any? = Parser(json).parseRoot()

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseRoot(): Any? {
            skipWhitespace()
            val v = parseValue()
            skipWhitespace()
            return v
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw LlmException("JSON 意外结束")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw LlmException("JSON 语法错误：位置 $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') throw LlmException("JSON 对象键必须是字符串")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') throw LlmException("JSON 对象缺少冒号")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == '}') {
                    pos++
                    return map
                }
                throw LlmException("JSON 对象格式错误：位置 $pos")
            }
            throw LlmException("JSON 对象未闭合")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == ']') {
                    pos++
                    return list
                }
                throw LlmException("JSON 数组格式错误：位置 $pos")
            }
            throw LlmException("JSON 数组未闭合")
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw LlmException("JSON 字符串转义未闭合")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw LlmException("JSON Unicode 转义不完整")
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw LlmException("无效 Unicode 转义: $hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw LlmException("JSON 字符串未闭合")
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!src.startsWith(expected, pos)) throw LlmException("JSON 字面量错误：位置 $pos")
            pos += expected.length
            return result
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val raw = src.substring(start, pos)
            return if (isFloat) {
                raw.toDoubleOrNull() ?: throw LlmException("无效数字: $raw")
            } else {
                raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: throw LlmException("无效数字: $raw")
            }
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos] in " \t\n\r") pos++
        }
    }
}
