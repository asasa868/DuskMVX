/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.7.0
 * @description: 2.4 加密 Cookie 会话的外部消费示例
 *
 * 会话容器实现 OkHttp 的 `CookieJar`：请求时按真实地址匹配 Cookie，
 * 响应回写后立即更新内存快照并异步加密落盘，密钥集由 Android Keystore 托管。
 */
package com.example.dusk.consumer27

import android.content.Context
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.session.DuskSession
import kotlinx.coroutines.CoroutineScope
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** 加密会话的消费示例。 */
object SessionSample {
    private val demoUrl: HttpUrl = "https://wanandroid.com/".toHttpUrl()

    // region snippet:session.create
    /** 创建加密会话容器；名称同时决定 DataStore 文件名与 Tink 密钥集名称。 */
    fun createSession(context: Context, scope: CoroutineScope): DuskCookieJar =
        DuskSession.encrypted(context, scope, name = "consumer27.cookies")
    // endregion

    // region snippet:session.cookie-ops
    /** 读取匹配当前请求的 Cookie；OkHttp 每次请求都会调用同一入口。 */
    fun cookiesForRequest(jar: DuskCookieJar): List<Cookie> = jar.loadForRequest(demoUrl)

    /** 模拟服务端下发 Cookie：内存快照立即更新，密文异步落盘。 */
    fun saveFromResponse(jar: DuskCookieJar, cookie: Cookie) = jar.saveFromResponse(demoUrl, listOf(cookie))

    /** 登出：清空全部域的会话，并异步清空持久化内容。 */
    fun logout(jar: DuskCookieJar) = jar.clear()
    // endregion
}
