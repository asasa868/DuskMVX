/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 加密 Cookie 会话演示
 *
 * 只对演示域名读写一条 Cookie，用来在设置页展示 2.4 加密会话的写入与清除；
 * 真实登录 Cookie 由 OkHttp 经同一个 `DuskCookieJar` 自动保存。
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.session.DuskCookieJar
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** 加密会话的示例操作。 */
object SessionDemo {
    /** 示例 Cookie 名。 */
    const val COOKIE_NAME: String = "dusk_demo_session"

    private const val DEMO_HOST = "wanandroid.com"

    /** 示例请求地址，与 Cookie 域一致。 */
    fun demoUrl(): HttpUrl = "https://$DEMO_HOST/".toHttpUrl()

    /** 当前对该域生效的 Cookie 数量。 */
    fun count(jar: DuskCookieJar): Int = jar.loadForRequest(demoUrl()).size

    /** 写入一条示例会话 Cookie，由会话容器异步加密落盘。 */
    fun seed(jar: DuskCookieJar) {
        val cookie = Cookie.Builder()
            .name(COOKIE_NAME)
            .value("encrypted-session-demo")
            .hostOnlyDomain(DEMO_HOST)
            .path("/")
            .httpOnly()
            .build()
        jar.saveFromResponse(demoUrl(), listOf(cookie))
    }

    /** 清除全部会话 Cookie。 */
    fun clear(jar: DuskCookieJar) = jar.clear()
}
