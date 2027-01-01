/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date Created by Lzq on 2026/12/31 17:53
 * @version 2.12.0
 * @description 冷读会话并发与加密存储损坏验证
 *
 * 验证每个后台首请求的结果，区分内容损坏可修剪与密文损坏不得部分回写。
 */
package com.lzq.dusk.session

import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.support.daemonThreadFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wp2ColdCookieTest {
    private val raw = MemoryKeyValueStore()
    private val store = EncryptedKeyValueStore(raw, DuskTink.generateTestKeysetHandle())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val index = "session.cookies.index"
    private val last = "session.cookies.b.com"
    private val urls = listOf("https://a.com/", "https://b.com/").map { it.toHttpUrl() }
    private val cookies = urls.map {
        Cookie.Builder().name("sid").value(it.host.take(1)).hostOnlyDomain(it.host)
            .path("/").expiresAt(Long.MAX_VALUE).build()
    }

    private fun seeded(check: suspend () -> Unit) {
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(30_000) {
                    val writer = DuskCookieJar(store, scope)
                    urls.forEachIndexed { i, url -> writer.saveFromResponse(url, listOf(cookies[i])) }
                    writer.flush()
                    assertEquals(3, raw.snapshot.value.size)
                    check()
                }
            }
        } finally {
            scope.cancel()
        }
    }

    @Test(timeout = 45_000)
    fun fourFirstRequestsShareOneSlowReadAndEachCarryItsCookie() = seeded {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        val slow = object : KeyValueStore by store {
            override suspend fun read(key: String): String? {
                if (key == index) {
                    reads.incrementAndGet()
                    started.complete(Unit)
                    release.await()
                }
                return store.read(key)
            }
        }
        val executor = Executors.newFixedThreadPool(4, daemonThreadFactory("wp2-first"))
        val entered = CountDownLatch(4)
        val finished = CountDownLatch(1)
        try {
            val jar = DuskCookieJar(slow, scope)
            withTimeout(5_000) { started.await() }
            val requests = List(4) { i ->
                executor.submit<List<Cookie>> {
                    entered.countDown()
                    try {
                        jar.loadForRequest(urls[i % 2])
                    } finally {
                        finished.countDown()
                    }
                }
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertFalse(finished.await(300, TimeUnit.MILLISECONDS))
            requests.forEach { assertFalse(it.isDone) }
            release.complete(Unit)
            requests.forEachIndexed { i, request ->
                assertEquals(listOf(cookies[i % 2]), request.get(5, TimeUnit.SECONDS))
            }
            assertEquals(1, reads.get())
        } finally {
            release.complete(Unit)
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    private suspend fun verifyRepair(key: String, corrupt: suspend () -> Unit) {
        val saved = checkNotNull(raw.read(key))
        corrupt()
        val broken = raw.snapshot.value.toMap()
        val cold = DuskCookieJar(store, scope)
        urls.forEach { assertTrue(cold.loadForRequest(it).isEmpty()) }
        cold.flush()
        assertEquals(broken, raw.snapshot.value)
        raw.write(key, saved)
        cold.hydrate()
        urls.forEachIndexed { i, url -> assertEquals(listOf(cookies[i]), cold.loadForRequest(url)) }
    }

    @Test(timeout = 45_000)
    fun brokenIndexStaysIntactUntilRepaired() = seeded {
        verifyRepair(index) { store.write(index, "{") }
    }

    @Test(timeout = 45_000)
    fun unreadableLastCiphertextCannotApplyOrOverwritePartialState() = seeded {
        verifyRepair(last) { raw.write(last, "%%%not-base64%%%") }
    }

    @Test(timeout = 45_000)
    fun malformedLastDomainIsPrunedAndGoodDomainSurvivesReload() = seeded {
        store.write(last, "{")
        repeat(2) {
            val cold = DuskCookieJar(store, scope)
            assertEquals(listOf(cookies.first()), cold.loadForRequest(urls.first()))
            assertTrue(cold.loadForRequest(urls.last()).isEmpty())
            cold.flush()
            assertNull(raw.read(last))
            assertFalse(checkNotNull(store.read(index)).contains("b.com"))
        }
    }
}
