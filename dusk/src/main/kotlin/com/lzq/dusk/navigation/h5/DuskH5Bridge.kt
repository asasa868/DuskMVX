/**
 * @projectName com.lzq.dusk.navigation.h5
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description H5 JSBridge 协议与结果回传
 *
 * 只接受白名单来源，分发页面内导航与结束页面两条消息，并保持结果载荷的 JSON 文本契约。
 */
package com.lzq.dusk.navigation.h5

import androidx.annotation.MainThread
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.route.DuskRouteResult
import com.lzq.dusk.webview.bridge.DuskJsBridge
import com.lzq.dusk.webview.bridge.DuskJsMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** JS 主动导航消息类型。 */
internal const val H5_MESSAGE_NAVIGATE: String = "dusk.navigate"

/** JS 结束页面并回传结果的消息类型。 */
internal const val H5_MESSAGE_FINISH: String = "dusk.finish"

/**
 * 构造 H5 页面的 JSBridge。
 *
 * 只接受白名单来源；`dusk.navigate` 走页面指令解析与守卫链，`dusk.finish` 走结果回传。
 * 必须在主线程构造；返回桥的处理器随 [DuskJsBridge.onMessage] 在主线程执行导航与事件通知。
 */
@MainThread
internal fun createDuskH5Bridge(
    controller: DuskNavController,
    policy: DuskH5AccessPolicy,
    onEvent: ((DuskNavEvent) -> Unit)? = null,
): DuskJsBridge = DuskJsBridge(
    allowedOrigins = policy.allowedOrigins,
    handlers = mapOf(
        H5_MESSAGE_NAVIGATE to { message: DuskJsMessage ->
            val raw = message.payload
            val navigated = raw != null && DuskNavigation.navigateByPayload(raw, controller)
            if (!navigated) onEvent?.invoke(DuskNavEvent.H5MessageIgnored(H5_MESSAGE_NAVIGATE, raw))
            if (navigated) """{"ok":true}""" else """{"ok":false}"""
        },
        H5_MESSAGE_FINISH to { message: DuskJsMessage ->
            val result = message.payload?.let { raw ->
                runCatching { h5Json.decodeFromString(DuskH5FinishPayload.serializer(), raw) }.getOrNull()
            }
            if (result == null) {
                onEvent?.invoke(DuskNavEvent.H5MessageIgnored(H5_MESSAGE_FINISH, message.payload))
                """{"ok":false}"""
            } else {
                controller.finish(DuskRouteResult(result.key, result.payload?.toResultPayload()))
                """{"ok":true}"""
            }
        },
    ),
)

/** JS 结束消息负载。 */
@Serializable
private data class DuskH5FinishPayload(
    val key: String,
    val payload: JsonElement? = null,
)

/**
 * 把 H5 消息里的 JSON 载荷转成与原生一致的结果载荷文本。
 *
 * 载荷契约是「合法 JSON 文本」：字符串必须保留 JSON 引号，才能与
 * `Json.encodeToString(String.serializer(), ...)` 以及 `results(String.serializer())` 对齐；
 * 对象、数组、数字、布尔值原样保留其 JSON 序列化文本。
 */
private fun JsonElement.toResultPayload(): String = toString()

private val h5Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
