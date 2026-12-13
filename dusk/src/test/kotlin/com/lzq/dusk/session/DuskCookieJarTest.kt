/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 05:50
 * @version 2.4.0
 * @description: 加密 Cookie 会话回归测试
 *
 * 覆盖密文落盘、多域隔离、过期剔除、登出清除与同名不同路径合并；
 * 使用内存密钥集，不依赖 Android Keystore，可在纯 JVM 单测中稳定运行。
 */
package com.lzq.dusk.session

import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskCookieJarTest {
    private fun jar(store: KeyValueStore, now: () -> Long = System::currentTimeMillis): DuskCookieJar =
        DuskCookieJar(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), now)

    private fun encrypted(raw: MemoryKeyValueStore): KeyValueStore =
        EncryptedKeyValueStore(raw, DuskTink.generateTestKeysetHandle())

    private fun cookie(
        name: String,
        value: String,
        domain: String = "a.com",
        path: String = "/",
        expiresAt: Long = Long.MAX_VALUE,
    ): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain(domain)
        .path(path)
        .expiresAt(expiresAt)
        .build()

    private fun url(host: String, path: String = "/"): HttpUrl = "https://$host$path".toHttpUrl()

    @Test
    fun writesCiphertextWithoutCookiePlaintext() = runBlocking {
        val raw = MemoryKeyValueStore()
        val jar = jar(encrypted(raw))
        jar.saveFromResponse(url("a.com"), listOf(cookie("token_personal", "fixture")))
        jar.flush()

        val persisted = raw.snapshot.value.values.joinToString("\n")
        assertTrue("会话必须真实落盘", raw.snapshot.value.isNotEmpty())
        assertFalse("密文不得包含 Cookie 名", persisted.contains("token_personal"))
        assertFalse("密文不得包含 Cookie 值", persisted.contains("fixture"))
    }

    @Test
    fun isolatesCookiesBetweenDomains() = runBlocking {
        val store = encrypted(MemoryKeyValueStore())
        val jar = jar(store)
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "a-value", domain = "a.com")))
        jar.saveFromResponse(url("b.com"), listOf(cookie("sid", "b-value", domain = "b.com")))
        jar.flush()

        assertEquals(listOf("a-value"), jar.loadForRequest(url("a.com")).map { it.value })
        assertEquals(listOf("b-value"), jar.loadForRequest(url("b.com")).map { it.value })
        assertTrue("a.com 的会话不得出现在子域之外的无关域", jar.loadForRequest(url("c.com")).isEmpty())
    }

    @Test
    fun dropsExpiredCookiesAndNeverRestoresThem() = runBlocking {
        var clock = 1_000L
        val store = encrypted(MemoryKeyValueStore())
        val first = jar(store) { clock }
        first.saveFromResponse(url("a.com"), listOf(cookie("sid", "alive", expiresAt = 9_000L)))
        first.flush()

        clock = 5_000L
        assertEquals("过期前重启仍可恢复", listOf("alive"), jar(store) { clock }.loadForRequest(url("a.com")).map { it.value })

        clock = 10_000L
        val expired = jar(store) { clock }
        assertTrue("过期项不加载", expired.loadForRequest(url("a.com")).isEmpty())
        expired.flush()

        clock = 5_000L
        assertTrue("过期项读取后被剔除，重启不恢复", jar(store) { clock }.loadForRequest(url("a.com")).isEmpty())
    }

    @Test
    fun clearRemovesMemoryAndPersistence() = runBlocking {
        val raw = MemoryKeyValueStore()
        val store = encrypted(raw)
        val jar = jar(store)
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "a-value", domain = "a.com")))
        jar.saveFromResponse(url("b.com"), listOf(cookie("sid", "b-value", domain = "b.com")))
        jar.flush()
        assertTrue(raw.snapshot.value.isNotEmpty())

        jar.clear()
        jar.flush()

        assertTrue("clear 后内存快照为空", jar.loadForRequest(url("a.com")).isEmpty())
        assertTrue("登出后持久化层不残留任何键", raw.snapshot.value.isEmpty())
        assertTrue(jar(store).loadForRequest(url("b.com")).isEmpty())
    }

    @Test
    fun clearDomainOnlyRemovesThatDomain() = runBlocking {
        val raw = MemoryKeyValueStore()
        val store = encrypted(raw)
        val jar = jar(store)
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "a-value", domain = "a.com")))
        jar.saveFromResponse(url("b.com"), listOf(cookie("sid", "b-value", domain = "b.com")))
        jar.flush()

        jar.clear("A.com")
        jar.flush()

        assertTrue(jar.loadForRequest(url("a.com")).isEmpty())
        assertEquals(listOf("b-value"), jar.loadForRequest(url("b.com")).map { it.value })
        assertTrue("只删除指定域的命名空间键", raw.snapshot.value.keys.none { it.endsWith(".a.com") })
    }

    @Test
    fun keepsSameNameOnDifferentPathsAndOverwritesSameKey() = runBlocking {
        val store = encrypted(MemoryKeyValueStore())
        val jar = jar(store)
        val target = url("a.com", "/api/items")
        jar.saveFromResponse(target, listOf(cookie("sid", "root-value", path = "/")))
        jar.saveFromResponse(target, listOf(cookie("sid", "api-value", path = "/api")))
        jar.flush()

        val both = jar.loadForRequest(target).associate { it.path to it.value }
        assertEquals("同名不同路径必须并存", mapOf("/" to "root-value", "/api" to "api-value"), both)

        jar.saveFromResponse(target, listOf(cookie("sid", "second-value", path = "/")))
        jar.flush()
        val overwritten = jar.loadForRequest(target).associate { it.path to it.value }
        assertEquals("同域同名同路径后写覆盖", "second-value", overwritten["/"])
        assertEquals("api-value", overwritten["/api"])
    }
}
