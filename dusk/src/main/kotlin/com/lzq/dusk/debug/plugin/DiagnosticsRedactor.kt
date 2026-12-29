/**
 * @projectName com.lzq.dusk.debug.plugin
 * @author Lzq
 * @date Created by Lzq on 2026/12/27 10:00
 * @version 2.11.3
 * @description 诊断导出使用的纯文本与结构化数据遮罩策略
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.core.i18n.DuskErrorText
import java.net.URLDecoder
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object DiagnosticsRedactor {
    fun isSensitiveKey(name: String): Boolean = SENSITIVE_NAME.containsMatchIn(name)

    fun maskName(name: String): String = name

    fun maskHeaderValue(name: String, value: String): String = when {
        SENSITIVE_NAME.containsMatchIn(name) -> maskValue(value)
        name.lowercase(Locale.ROOT) in URL_HEADER_NAMES ->
            value.toHttpUrlOrNull()?.let { maskUrl(it.toString(), maskAllQuery = true) } ?: maskLooseBody(value)
        else -> maskLooseBody(value)
    }

    fun maskValue(value: String): String = DuskErrorText.resolveKey("dusk_text_diagnostics_length", value.length)

    fun maskUrl(raw: String, maskAllQuery: Boolean = false): String {
        val url = raw.toHttpUrlOrNull() ?: return DuskErrorText.resolveKey(
            "dusk_text_diagnostics_unparseable_url_length",
            raw.length,
        )
        val defaultPort = HttpUrl.defaultPort(url.scheme)
        return buildString {
            append(url.scheme).append("://")
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) append("***@")
            append(url.host)
            if (url.port != defaultPort) append(':').append(url.port)
            append(maskPath(url.encodedPath))
            if (url.querySize > 0) append('?').append(maskQuery(url, maskAllQuery))
            if (url.fragment != null || url.encodedFragment != null) append("#***")
        }
    }

    private fun maskQuery(url: HttpUrl, maskAllQuery: Boolean = false): String = buildList {
        for (index in 0 until url.querySize) {
            val name = url.queryParameterName(index)
            val value = url.queryParameterValue(index)
            when {
                maskAllQuery || isSensitiveKey(name) -> add("$name=${maskValue(value.orEmpty())}")
                value == null -> add(name)
                else -> add("$name=${maskQueryValue(value)}")
            }
        }
    }.joinToString("&")

    /** 非敏感参数的值也可能内嵌回调地址或键值文本，按同样的规则二次遮罩。 */
    private fun maskQueryValue(value: String): String {
        value.toHttpUrlOrNull()?.let { return maskUrl(it.toString()) }
        if (value.startsWith("/")) {
            val queryIndex = value.indexOf('?')
            val path = if (queryIndex < 0) value else value.substring(0, queryIndex)
            val query = if (queryIndex < 0) "" else value.substring(queryIndex)
            return maskPath(path) + maskLooseBody(query)
        }
        return maskLooseBody(value)
    }

    private fun maskPath(encodedPath: String): String {
        if (encodedPath.isEmpty() || encodedPath == "/") return "/"
        val segments = encodedPath.trimStart('/').split('/')
        val masked = segments.mapIndexed { index, segment ->
            val previous = segments.getOrNull(index - 1)?.let(::decodeUrlComponent)?.lowercase(Locale.ROOT)
            val decoded = decodeUrlComponent(segment)
            when {
                previous != null && previous in SENSITIVE_PATH_KEYWORDS -> "***"
                looksLikeTokenSegment(decoded) -> "***"
                else -> segment
            }
        }
        return "/" + masked.joinToString("/")
    }

    private fun decodeUrlComponent(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

    private fun looksLikeTokenSegment(segment: String): Boolean {
        if (segment.isEmpty()) return false
        if (segment.length >= 12) return true
        if (segment.all { it.isDigit() }) return true
        return segment.length >= 6 && segment.any { it.isDigit() } && segment.any { it.isLetter() }
    }

    fun maskBody(body: String): String {
        if (body.isBlank()) return body
        maskJsonBody(body.trim())?.let { return it }
        val formMasked = maskFormBody(body)
        val candidate = formMasked ?: body
        return maskLooseBody(maskXmlElements(candidate))
    }

    private fun maskJsonBody(text: String): String? {
        if (!text.startsWith("{") && !text.startsWith("[")) return null
        val element = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return null
        // 结构化遮罩后再走一次文本规则，覆盖普通字符串里内嵌的 `password=...` 之类片段。
        return maskLooseBody(maskJsonElement(element).toString())
    }

    private fun maskJsonElement(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (key, value) ->
                if (isSensitiveKey(key)) JsonPrimitive("***") else maskJsonElement(value)
            },
        )
        is JsonArray -> JsonArray(element.map(::maskJsonElement))
        else -> element
    }

    private fun maskFormBody(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || !body.contains('=') || trimmed.startsWith("{") ||
            trimmed.startsWith("[") || trimmed.startsWith("<")
        ) return null
        val pairs = body.split('&')
        // 单个键值对只在整段不含空白时按表单处理，避免误伤普通文本。
        if (pairs.size == 1 && trimmed.any { it.isWhitespace() }) return null
        var changed = false
        val masked = pairs.joinToString("&") { pair ->
            val separator = pair.indexOf('=')
            if (separator <= 0) {
                pair
            } else {
                val rawName = pair.substring(0, separator)
                if (isSensitiveKey(decodeUrlComponent(rawName))) {
                    changed = true
                    "$rawName=***"
                } else {
                    pair
                }
            }
        }
        return if (changed) masked else null
    }

    private fun maskXmlElements(body: String): String =
        XML_ELEMENT.replace(body) { match ->
            val tag = match.groupValues[1]
            val attributes = match.groupValues[2]
            if (isSensitiveKey(tag)) "<$tag$attributes>***</$tag>" else match.value
        }

    private fun maskLooseBody(body: String): String {
        val out = StringBuilder(body.length + 16)
        var index = 0
        while (index < body.length) {
            val match = SENSITIVE_NAME.find(body, index)
            if (match == null) {
                out.append(body, index, body.length)
                break
            }
            out.append(body, index, match.range.first)
            val key = match.value
            var cursor = match.range.last + 1
            if (cursor < body.length && (body[cursor] == '"' || body[cursor] == '\'')) cursor++
            while (cursor < body.length && (body[cursor] == ' ' || body[cursor] == '\t')) cursor++
            if (cursor >= body.length || (body[cursor] != ':' && body[cursor] != '=')) {
                out.append(key)
                index = match.range.last + 1
                continue
            }
            cursor++
            while (cursor < body.length && (body[cursor] == ' ' || body[cursor] == '\t')) cursor++
            if (cursor >= body.length) {
                out.append(body, match.range.first, cursor)
                out.append("***")
                index = cursor
                continue
            }
            val lowerKey = key.lowercase(Locale.ROOT)
            val maskToLineEnd = lowerKey == "authorization" || lowerKey == "cookie" || lowerKey == "set-cookie"
            val quote = body[cursor]
            if (quote == '"' || quote == '\'') {
                out.append(body, match.range.first, cursor + 1)
                var scan = cursor + 1
                while (scan < body.length && body[scan] != quote) {
                    if (body[scan] == '\\' && scan + 1 < body.length) scan += 2 else scan++
                }
                out.append("***")
                if (scan < body.length) {
                    out.append(quote)
                    index = scan + 1
                } else {
                    index = scan
                }
            } else {
                var end = cursor
                while (end < body.length && body[end] !in VALUE_DELIMITERS) end++
                if (maskToLineEnd || body.regionMatches(cursor, "Bearer ", 0, 7, ignoreCase = true)) {
                    while (end < body.length && body[end] != '\n' && body[end] != '\r') end++
                }
                out.append(body, match.range.first, cursor)
                out.append("***")
                index = end
            }
        }
        return out.toString()
    }

    private val SENSITIVE_NAME = Regex(
        "(?i)(?:authorization|cookie|set-cookie|token|secret|password|passwd|pwd|credential|signature" +
            "|api[_-]?key|apikey|app[_-]?key|private[_-]?key|access[_-]?key|secret[_-]?key" +
            "|session[_-]?id|sessionid|oauth" +
            "|(?<![a-z])auth(?![a-z])|(?<![a-z])sig(?![a-z])|(?<![a-z])sign(?![a-z])" +
            "|(?<![a-z])key(?![a-z])|(?<![a-z])jwt(?![a-z])|(?<![a-z])sid(?![a-z]))",
    )

    /** 值为完整地址的响应头，查询串整体遮罩，避免授权码等随跳转地址导出。 */
    private val URL_HEADER_NAMES = setOf("location", "referer", "refresh")

    private val SENSITIVE_PATH_KEYWORDS = setOf(
        "token", "tokens", "secret", "secrets", "password", "passwd", "pwd", "key", "keys",
        "reset", "verify", "verification", "activate", "activation", "invite", "invitation",
        "session", "sessions", "otp", "code", "codes", "magic", "confirm", "recovery", "signup", "auth",
    )

    private const val VALUE_DELIMITERS = " \t\r\n&,;<>{}[]()"

    private val XML_ELEMENT = Regex(
        "(?is)<([A-Za-z_][A-Za-z0-9_.:-]*)(\\s[^>]*)?>([^<]*)</\\1\\s*>",
    )
}
