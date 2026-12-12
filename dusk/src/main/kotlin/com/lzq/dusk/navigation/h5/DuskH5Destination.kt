/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: H5 目的地承载与 JS 互跳
 *
 * 页面加载完全委托 [com.lzq.dusk.webview.core.DuskSafeWebView] 的安全策略；
 * 本包只做主机白名单交集判定、域外跳转策略与两条 JS 协议的分发，不自行创建 WebView。
 */
package com.lzq.dusk.navigation.h5

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.route.DuskRouteResult
import com.lzq.dusk.webview.bridge.DuskJsBridge
import com.lzq.dusk.webview.bridge.DuskJsMessage
import com.lzq.dusk.webview.core.DuskSafeWebView
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import java.net.URI
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** H5 地址判定结论。 */
internal enum class DuskH5Decision {
    /** 允许在当前容器内加载。 */
    ALLOW,

    /** 属于域外地址，按配置交给系统浏览器。 */
    OPEN_EXTERNAL,

    /** 拒绝加载。 */
    REJECT,
}

/**
 * H5 访问策略：把宿主白名单与 WebView 安全策略取交集。
 *
 * @param allowedHosts 宿主配置与下发规则合并后的主机白名单。
 * @param webPolicy WebView 安全策略，决定协议与地址合法性。
 * @param externalPolicy 域外跳转策略，默认拒绝。
 */
internal class DuskH5AccessPolicy(
    allowedHosts: Set<String>,
    private val webPolicy: DuskWebViewPolicy,
    private val externalPolicy: DuskH5ExternalPolicy = DuskH5ExternalPolicy.DENY,
) {
    /** 允许注册给 JSBridge 的来源集合，已按 WebView 策略过滤。 */
    val allowedOrigins: Set<String>

    private val hosts: Set<String>

    init {
        hosts = allowedHosts.mapNotNull(::normalizeHost).toSet()
        val origins = mutableSetOf<String>()
        hosts.forEach { host ->
            if ("https" in webPolicy.allowedSchemes) origins += "https://$host"
            if ("http" in webPolicy.allowedSchemes) origins += "http://$host"
        }
        allowedOrigins = origins
            .mapNotNull { origin -> DuskJsBridge.normalizeOrigin(origin) }
            .filter(webPolicy::isUrlAllowed)
            .toSet()
    }

    /** 判定一个地址能否在当前容器内加载。 */
    fun decide(url: String): DuskH5Decision {
        if (!webPolicy.isUrlAllowed(url)) return DuskH5Decision.REJECT
        val host = hostOf(url) ?: return DuskH5Decision.REJECT
        if (hosts.isNotEmpty() && host !in hosts) {
            return if (externalPolicy == DuskH5ExternalPolicy.OPEN_EXTERNAL) {
                DuskH5Decision.OPEN_EXTERNAL
            } else {
                DuskH5Decision.REJECT
            }
        }
        return DuskH5Decision.ALLOW
    }

    /** 地址是否允许加载。 */
    fun isPageAllowed(url: String): Boolean = decide(url) == DuskH5Decision.ALLOW

    private companion object {
        /** 归一化主机，允许可选的端口，拒绝路径、查询与用户信息。 */
        fun normalizeHost(raw: String): String? {
            val value = raw.trim().lowercase(Locale.ROOT)
            if (value.isEmpty() || value.contains('/') || value.contains('@')) return null
            val uri = runCatching { URI("https://$value") }.getOrNull() ?: return null
            val host = uri.host ?: return null
            if (host.isBlank()) return null
            if (!uri.path.isNullOrEmpty() || uri.rawQuery != null) return null
            return if (uri.port > 0) "$host:${uri.port}" else host
        }

        /** 提取小写主机与端口。 */
        fun hostOf(url: String): String? {
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (host.isBlank()) return null
            return if (uri.port > 0) "$host:${uri.port}" else host
        }
    }
}

/** H5 页面被拒绝或转交外部后的占位原因。 */
private data class DuskH5Blocked(val url: String, val decision: DuskH5Decision)

/**
 * H5 一等目的地。
 *
 * 初始地址与页面内跳转都按白名单判定：域外地址按配置打开系统浏览器或直接拒绝，
 * 并始终通过事件回调告知宿主；JSBridge 只对白名单来源开放两条协议。
 *
 * @param route H5 路由。
 * @param controller 当前导航控制器，用于 JS 发起的导航与结果回传。
 * @param modifier 容器修饰符。
 */
@Composable
fun DuskH5Destination(
    route: DuskH5Route,
    controller: DuskNavController,
    modifier: Modifier = Modifier,
) {
    val options = DuskNavigationRuntime.options()
    val routeConfigState by DuskNavigationRuntime.routeConfigState().collectAsState()
    val policy = remember(options, routeConfigState) {
        val resolver = DuskNavigationRuntime.resolver()
        val hosts = options.h5Whitelist + DuskNavigationRuntime.routeConfig().routes
            .filter { resolver.isEnabled(it.id) }
            .flatMap { it.h5Hosts }
        DuskH5AccessPolicy(hosts, DuskWebViewRuntime.policy(), options.h5ExternalPolicy)
    }
    val context = LocalContext.current
    val events = options.onEvent
    // 首帧就确定初始地址能否加载，拒绝时绝不把地址交给 WebView。
    val initialDecision = remember(route.url, policy) { policy.decide(route.url) }
    // 白名单可能在运行期更新：拦截状态必须跟随当前策略重算，否则「拒绝→允许」会停在占位页，
    // 「允许→拒绝」会继续保留 WebView。策略收紧时 DuskSafeWebView 离开组合即被销毁。
    var blocked by remember(route.url, policy) {
        mutableStateOf(if (initialDecision == DuskH5Decision.ALLOW) null else DuskH5Blocked(route.url, initialDecision))
    }
    var webView by remember { mutableStateOf<WebView?>(null) }

    fun openExternal(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        events?.invoke(DuskNavEvent.H5ExternalOpened(url, opened))
        return opened
    }

    fun dispatchBlocked(url: String, decision: DuskH5Decision) {
        if (decision == DuskH5Decision.OPEN_EXTERNAL) {
            openExternal(url)
        } else {
            events?.invoke(DuskNavEvent.H5UrlRejected(url))
        }
    }

    LaunchedEffect(route.url, policy, initialDecision) {
        if (initialDecision != DuskH5Decision.ALLOW) dispatchBlocked(route.url, initialDecision)
    }

    // 页面内跳转后的地址不会改变 route.url，策略变化时必须主动复核当前地址并收口。
    LaunchedEffect(policy) {
        val current = webView?.url
        if (current != null && current != route.url && !current.startsWith("about:")) {
            val decision = policy.decide(current)
            if (decision != DuskH5Decision.ALLOW) {
                blocked = DuskH5Blocked(current, decision)
                dispatchBlocked(current, decision)
                webView?.stopLoading()
            } else if (blocked != null) {
                // 策略重新放行当前页：撤掉占位页，让 WebView 重新承载该地址。
                blocked = null
            }
        }
    }

    if (blocked != null) {
        DuskH5Placeholder(modifier)
        return
    }

    val bridge = remember(policy, controller, events) { createDuskH5Bridge(controller, policy, events) }
    DuskSafeWebView(
        url = route.url,
        modifier = modifier,
        policy = DuskWebViewRuntime.policy(),
        jsBridge = bridge,
        onWebViewCreated = { webView = it },
        onPageStarted = {
            val current = webView?.url
            if (current != null && !current.startsWith("about:")) {
                val decision = policy.decide(current)
                if (decision != DuskH5Decision.ALLOW) {
                    blocked = DuskH5Blocked(current, decision)
                    dispatchBlocked(current, decision)
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                }
            }
        },
    )
}

/** 被拒绝或转交外部浏览器后的占位内容。 */
@Composable
private fun DuskH5Placeholder(modifier: Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "该页面不在允许的 H5 白名单内",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** JS 主动导航消息类型。 */
internal const val H5_MESSAGE_NAVIGATE: String = "dusk.navigate"

/** JS 结束页面并回传结果的消息类型。 */
internal const val H5_MESSAGE_FINISH: String = "dusk.finish"

/**
 * 构造 H5 页面的 JSBridge。
 *
 * 只接受白名单来源；`dusk.navigate` 走页面指令解析与守卫链，`dusk.finish` 走结果回传。
 */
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

/** 字符串结果保留原文，其余 JSON 值保留序列化文本。 */
private fun JsonElement.toResultPayload(): String =
    if (this is JsonPrimitive && isString) content else toString()

private val h5Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
