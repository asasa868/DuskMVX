/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:00
 * @version 2.0.0
 * @description: 类型化安全 JSBridge
 *
 * 每条消息先校验当前页 origin，命中白名单后才用 `kotlinx.serialization` 解码并分发；
 * origin 校验失败绝不进入反序列化，避免恶意页面触发解析器攻击面。
 */
package com.lzq.dusk.webview.bridge

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.util.Locale

/** JS 侧消息信封。 */
@Serializable
data class DuskJsMessage(
    /** 消息类型，对应宿主注册的处理器键。 */
    val type: String,
    /** 消息负载，由宿主自行约定格式。 */
    val payload: String? = null,
)

/** JSBridge 处理结论。 */
sealed interface DuskJsBridgeResult {
    /** 已处理，可选返回文本响应。 */
    data class Handled(val response: String?) : DuskJsBridgeResult

    /** origin 不在白名单，消息被拒绝。 */
    data class RejectedOrigin(val origin: String?) : DuskJsBridgeResult

    /** 消息格式非法或处理器抛出异常。 */
    data class Malformed(val cause: Throwable) : DuskJsBridgeResult
}

/**
 * 类型化 JSBridge。
 *
 * @param allowedOrigins 允许的页面来源，例如 `https://example.com`。
 * @param handlers 消息类型到处理器的映射，处理器返回可选的文本响应。
 */
class DuskJsBridge(
    allowedOrigins: Set<String>,
    private val handlers: Map<String, (DuskJsMessage) -> String?>,
) {
    private val origins: Set<String> = allowedOrigins.mapNotNull { normalizeOrigin(it) }.toSet()

    /**
     * 交给 `WebMessageListener` 的来源规则。
     *
     * 白名单为空时桥本身拒绝一切来源，这里用通配规则保证桥对象能注入主页面，
     * 每条消息仍由 [onMessage] 按真实来源逐条拒绝。
     */
    internal val webMessageOriginRules: Set<String>
        get() = origins.ifEmpty { setOf("*") }

    /**
     * 处理一条 JS 消息。
     *
     * @param origin 当前页来源，通常取 `WebView.url` 的规范化结果。
     * @param raw 原始 JSON 文本。
     */
    @MainThread
    fun onMessage(origin: String?, raw: String): DuskJsBridgeResult {
        val normalized = origin?.let { normalizeOrigin(it) }
        if (normalized == null || normalized !in origins) {
            return DuskJsBridgeResult.RejectedOrigin(origin)
        }
        val message = try {
            json.decodeFromString(DuskJsMessage.serializer(), raw)
        } catch (error: IllegalArgumentException) {
            return DuskJsBridgeResult.Malformed(error)
        }
        val handler = handlers[message.type]
            ?: return DuskJsBridgeResult.Malformed(
                IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_webview_message_type_unregistered", message.type),
                ),
            )
        return try {
            DuskJsBridgeResult.Handled(handler(message))
        } catch (error: Throwable) {
            DuskJsBridgeResult.Malformed(error)
        }
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        /**
         * 规范化来源地址，只保留协议、主机与端口。
         *
         * @return 合法网络地址的规范化结果；非法地址返回空值。
         */
        @AnyThread
        fun normalizeOrigin(origin: String): String? {
            if (origin.isBlank() || origin != origin.trim()) return null
            val uri = try {
                URI(origin)
            } catch (_: java.net.URISyntaxException) {
                return null
            }
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (host.isBlank() || uri.rawUserInfo != null) return null
            val port = if (uri.port > 0) ":${uri.port}" else ""
            return "$scheme://$host$port"
        }
    }
}
