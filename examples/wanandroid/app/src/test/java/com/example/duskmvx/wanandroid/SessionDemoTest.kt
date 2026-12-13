/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 加密会话演示逻辑测试
 *
 * 用内存键值存储构造真实的 `DuskCookieJar`，验证示例 Cookie 的写入、读取与清除；
 * 不依赖 Android 框架，也不触碰真实密钥集。
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionDemoTest {
    @Test
    fun seedReadAndClearSessionCookie() {
        val jar = DuskCookieJar(MemoryStore(), CoroutineScope(Dispatchers.Unconfined))

        assertEquals(0, SessionDemo.count(jar))

        SessionDemo.seed(jar)

        assertEquals(1, SessionDemo.count(jar))
        val cookie = jar.loadForRequest(SessionDemo.demoUrl()).single()
        assertEquals(SessionDemo.COOKIE_NAME, cookie.name)
        assertEquals("wanandroid.com", cookie.domain)

        SessionDemo.clear(jar)

        assertEquals(0, SessionDemo.count(jar))
        assertEquals(emptyList<Any>(), jar.loadForRequest(SessionDemo.demoUrl()))
    }

    /** 内存键值存储：只保存文本，满足会话容器的持久化契约。 */
    private class MemoryStore : KeyValueStore {
        private val values = mutableMapOf<String, String>()

        override suspend fun read(key: String): String? = values[key]

        override suspend fun write(key: String, value: String) {
            values[key] = value
        }

        override suspend fun remove(key: String) {
            values.remove(key)
        }

        override suspend fun clear() {
            values.clear()
        }
    }
}
