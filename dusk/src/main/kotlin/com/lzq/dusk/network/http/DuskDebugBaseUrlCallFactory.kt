/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试 Base URL 覆盖调用工厂
 *
 * 覆盖值在每次 `newCall` 时读取，因此可在运行期随时切换与清除。
 * 覆盖优先于容灾：命中主域名时直接改写并交给原始客户端，不再进入备用域名重放。
 */
package com.lzq.dusk.network.http

import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * @param primary 未覆盖时的调用工厂（通常已包装容灾）。
 * @param direct 覆盖时使用的原始客户端，避免再走容灾重放。
 * @param baseUrl 插件配置的主基础地址，只改写与它同主机的请求。
 */
internal class DuskDebugBaseUrlCallFactory(
    private val primary: Call.Factory,
    private val direct: Call.Factory,
    baseUrl: String,
) : Call.Factory {
    private val mainUrl = runCatching { baseUrl.toHttpUrl() }.getOrNull()

    override fun newCall(request: Request): Call {
        val override = DuskNetworkDebugHooks.baseUrlOverride
        val main = mainUrl
        if (override == null || main == null || main.host.isBlank()) {
            return primary.newCall(request)
        }
        val sameMain = request.url.host.equals(main.host, ignoreCase = true) && request.url.port == main.port
        if (!sameMain) {
            return primary.newCall(request)
        }
        return direct.newCall(rewriteRequestBaseUrl(request, override))
    }
}

/**
 * WebSocket 握手请求的调试 Base URL 覆盖与容灾重放拦截器。
 *
 * OkHttp 的 `newWebSocket` 不经过 `Call.Factory` 且内部直接创建调用，只能在应用拦截器链上补齐：
 * 命中主域名的调试覆盖先改写地址并跳过容灾；其余情况交给容灾拦截器按同一熔断状态重放。
 */
internal class DuskWebSocketRequestInterceptor(
    baseUrl: String,
    private val failover: Interceptor?,
) : Interceptor {
    private val mainUrl = runCatching { baseUrl.toHttpUrl() }.getOrNull()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val override = DuskNetworkDebugHooks.baseUrlOverride
        val main = mainUrl
        if (override != null && main != null && main.host.isNotBlank()) {
            val sameMain = request.url.host.equals(main.host, ignoreCase = true) && request.url.port == main.port
            if (sameMain) return chain.proceed(rewriteRequestBaseUrl(request, override))
        }
        return failover?.intercept(chain) ?: chain.proceed(request)
    }
}
