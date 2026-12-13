/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 06:00
 * @version 2.4.0
 * @description: Cookie 容器接入网络的回归测试
 *
 * 只有框架自建客户端才应用 `cookieJar` 配置；复用宿主客户端时保持宿主原有会话容器不变。
 */
package com.lzq.dusk.network.http

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DuskNetworkCookieJarTest {
    private class FakeCookies : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit

        override fun loadForRequest(url: HttpUrl): List<Cookie> = emptyList()
    }

    @Test
    fun builderAppliesCookieJarToOwnedClient() {
        val jar = FakeCookies()

        val network = DuskNetwork.builder().cookieJar(jar).build()

        assertSame(jar, network.client.cookieJar)
    }

    @Test
    fun defaultClientHasNoCookiePersistence() {
        val network = DuskNetwork.builder().build()

        assertSame(CookieJar.NO_COOKIES, network.client.cookieJar)
    }

    @Test
    fun hostClientKeepsItsOwnCookieJar() {
        val hostJar = FakeCookies()
        val host = OkHttpClient.Builder().cookieJar(hostJar).build()
        val configured = FakeCookies()

        val network = DuskNetwork.builder().withClient(host).cookieJar(configured).build()

        assertSame(host, network.client)
        assertSame("复用宿主客户端时不得改写其 CookieJar", hostJar, network.client.cookieJar)
    }

    @Test
    fun pluginSnapshotCarriesCookieJar() {
        val jar = FakeCookies()
        val config = NetworkPlugin.createConfig().apply { cookieJar = jar }

        val snapshot = config.snapshot()

        assertSame(jar, snapshot.cookieJar)
        assertNull(NetworkPlugin.createConfig().snapshot().cookieJar)
    }
}
