/**
 * @projectName com.lzq.dusk.navigation.h5
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description H5 访问策略
 *
 * 将宿主配置与下发规则合并后的主机白名单同 WebView 安全策略取交集，
 * 统一判定页面是否允许加载、转交外部或拒绝。
 */
package com.lzq.dusk.navigation.h5

import androidx.annotation.AnyThread
import com.lzq.dusk.webview.bridge.DuskJsBridge
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import java.net.URI
import java.util.Locale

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
 * 构造后只保留不可变集合，判定不修改状态，可跨线程复用。
 *
 * @param allowedHosts 宿主配置与下发规则合并后的主机白名单。
 * @param webPolicy WebView 安全策略，决定协议与地址合法性。
 * @param externalPolicy 域外跳转策略，默认拒绝。
 */
@AnyThread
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
