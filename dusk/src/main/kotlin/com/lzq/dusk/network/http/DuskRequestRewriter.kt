/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 请求基础地址改写
 *
 * 容灾切换与调试 Base URL 覆盖共用同一套改写规则：保留原路径与查询串，
 * 重新拼到目标基础地址下，并移除旧 Host 头避免虚拟主机路由与 TLS SNI 错乱。
 */
package com.lzq.dusk.network.http

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * 把请求改写到目标基础地址。
 *
 * @param original 原始请求。
 * @param baseUrl 目标基础地址，可带路径前缀。
 * @throws IllegalArgumentException 目标地址不是合法 HTTP(S) URL 时抛出。
 */
internal fun rewriteRequestBaseUrl(original: Request, baseUrl: String): Request {
    val base = baseUrl.toHttpUrl()
    val prefix = base.encodedPath.trimEnd('/')
    val url = base.newBuilder()
        .encodedPath(prefix + original.url.encodedPath)
        .query(original.url.query)
        .build()
    return original.newBuilder()
        .url(url)
        .removeHeader("Host")
        .header("Cache-Control", "no-store")
        .build()
}
