/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 仅调试使用的网络抓包拦截器
 *
 * 通过 `peekBody` 读取响应预览，不消费真实响应体，也不改变状态码与头信息；
 * 二进制、事件流、压缩响应与超过预览上限的内容只记录头信息。
 */
package com.lzq.dusk.network.http

import java.util.concurrent.TimeUnit
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response

/** 抓包拦截器；观察者在请求发出时读取一次，清空后不再产生新事件。 */
internal class DuskNetworkDebugInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val observer = DuskNetworkDebugHooks.observer ?: return chain.proceed(chain.request())
        val request = chain.request()
        val atMillis = System.currentTimeMillis()
        val startedNanos = System.nanoTime()
        val requestHeaders = request.headers.toFlatMap()
        notify(observer, request, DuskNetworkDebugPhase.STARTED, null, 0L, atMillis, requestHeaders, emptyMap(), null)

        return try {
            val response = chain.proceed(request)
            val durationMillis = elapsedMillis(startedNanos)
            val preview = response.body.let { body ->
                val mediaType = body.contentType()?.toString()?.lowercase().orEmpty()
                val textual = mediaType.startsWith("text/") ||
                    "json" in mediaType ||
                    "xml" in mediaType ||
                    "x-www-form-urlencoded" in mediaType
                val streamed = "event-stream" in mediaType
                val encoded = response.header("Content-Encoding") != null
                val length = body.contentLength()
                val tooLarge = length > DuskNetworkDebugHooks.bodyPreviewSourceLimitBytes
                if (!textual || streamed || encoded || tooLarge) {
                    null
                } else {
                    runCatching { response.peekBody(DuskNetworkDebugHooks.bodyPreviewBytes.toLong()).string() }.getOrNull()
                }
            }
            notify(
                observer,
                request,
                DuskNetworkDebugPhase.FINISHED,
                response.code,
                durationMillis,
                atMillis,
                requestHeaders,
                response.headers.toFlatMap(),
                preview,
            )
            response
        } catch (error: Throwable) {
            notify(
                observer,
                request,
                DuskNetworkDebugPhase.FAILED,
                null,
                elapsedMillis(startedNanos),
                atMillis,
                requestHeaders,
                emptyMap(),
                null,
            )
            throw error
        }
    }

    private fun notify(
        observer: DuskNetworkDebugObserver,
        request: okhttp3.Request,
        phase: DuskNetworkDebugPhase,
        statusCode: Int?,
        durationMillis: Long,
        atMillis: Long,
        requestHeaders: Map<String, String>,
        responseHeaders: Map<String, String>,
        bodyPreview: String?,
    ) {
        val _ = runCatching {
            observer.onEvent(
                DuskNetworkDebugEvent(
                    phase = phase,
                    method = request.method,
                    url = request.url.toString(),
                    statusCode = statusCode,
                    durationMillis = durationMillis,
                    atMillis = atMillis,
                    requestHeaders = requestHeaders,
                    responseHeaders = responseHeaders,
                    bodyPreview = bodyPreview,
                ),
            )
        }
    }

    private fun elapsedMillis(startedNanos: Long): Long =
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)

    /**
     * 保留头名原始大小写：OkHttp 的 `toMultimap` 会把名称统一转成小写，
     * 调试面板需要展示与线上一致的头名；同名不同大小写按首个出现的名称合并。
     */
    private fun Headers.toFlatMap(): Map<String, String> {
        val displayNames = LinkedHashMap<String, String>()
        val values = LinkedHashMap<String, MutableList<String>>()
        for (index in 0 until size) {
            val key = name(index).lowercase()
            val _ = displayNames.getOrPut(key) { name(index) }
            values.getOrPut(key) { mutableListOf() }.add(value(index))
        }
        return values.mapKeys { displayNames.getValue(it.key) }
            .mapValues { (_, items) -> items.joinToString(", ") }
    }
}
