/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 19:00
 * @version 2.11.5
 * @description: Cookie 会话并发读写、水合、登出与落盘顺序压力测试
 */
package com.lzq.dusk.session

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.support.daemonThreadFactory
import com.lzq.dusk.support.runConcurrently
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskCookieJarConcurrencyTest {
    @Test
    fun concurrentSaveReadAndHydratePreserveAllCookiesAndDiskOrder() {
        val store = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val jar = DuskCookieJar(store, scope)
        val workers = 4
        val perWorker = 40
        try {
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.hydrate() } }
            val failures = CopyOnWriteArrayList<Throwable>()

            runConcurrently(workers + 3, timeoutSeconds = 20) { thread ->
                try {
                    when {
                        thread < workers -> {
                            val domain = "w$thread.example"
                            repeat(perWorker) { index ->
                                jar.saveFromResponse(
                                    url(domain),
                                    listOf(cookie("c%02d".format(index), "v$thread-$index", domain)),
                                )
                            }
                        }

                        thread < workers + 2 -> {
                            repeat(80) { index ->
                                val domain = "w${(thread + index) % workers}.example"
                                jar.loadForRequest(url(domain)).forEach { item ->
                                    assertTrue("读取到非法 Cookie 名: ${item.name}", item.name.length == 3 && item.name.startsWith("c"))
                                    assertTrue("读取到非法 Cookie 值: ${item.value}", item.value.startsWith("v"))
                                }
                            }
                        }

                        else -> {
                            runBlocking(Dispatchers.IO) {
                                repeat(20) { jar.hydrate() }
                            }
                        }
                    }
                } catch (error: Throwable) {
                    failures += error
                }
            }

            assertTrue("并发读写与水合不得抛异常: $failures", failures.isEmpty())
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }

            for (thread in 0 until workers) {
                val domain = "w$thread.example"
                val loaded = jar.loadForRequest(url(domain))
                assertEquals((0 until perWorker).map { "c%02d".format(it) }, loaded.map { it.name })
                assertEquals((0 until perWorker).map { "v$thread-$it" }, loaded.map { it.value })
            }

            val restored = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { restored.hydrate() } }
            for (thread in 0 until workers) {
                val domain = "w$thread.example"
                val restoredValues = restored.loadForRequest(url(domain)).map { it.name to it.value }
                val expected = (0 until perWorker).map { "c%02d".format(it) to "v$thread-$it" }
                assertEquals("重启恢复必须保留写入顺序与内容", expected, restoredValues)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentLogoutAndWritesKeepMemoryAndDiskConsistent() {
        val store = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val jar = DuskCookieJar(store, scope)
        val workers = 4
        try {
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.hydrate() } }
            for (worker in 0 until workers) {
                val domain = "w$worker.example"
                jar.saveFromResponse(url(domain), (0 until 10).map { cookie("old$it", "old", domain) })
            }
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }

            val failures = CopyOnWriteArrayList<Throwable>()
            runConcurrently(workers + 3, timeoutSeconds = 20) { thread ->
                try {
                    when {
                        thread < workers -> {
                            val domain = "w$thread.example"
                            repeat(30) { index ->
                                jar.saveFromResponse(
                                    url(domain),
                                    listOf(cookie("fresh${index % 5}", "v$thread-$index", domain)),
                                )
                            }
                        }

                        thread == workers -> {
                            repeat(10) {
                                jar.clear()
                                jar.clear("w1.example")
                            }
                        }

                        else -> {
                            repeat(200) { index ->
                                jar.loadForRequest(url("w${index % workers}.example"))
                            }
                        }
                    }
                } catch (error: Throwable) {
                    failures += error
                }
            }

            assertTrue("并发登出与读写不得抛异常: $failures", failures.isEmpty())
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }

            val memory = (0 until workers).associateWith { worker ->
                jar.loadForRequest(url("w$worker.example")).map { it.name to it.value }.toSet()
            }
            val restored = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { restored.hydrate() } }
            val disk = (0 until workers).associateWith { worker ->
                restored.loadForRequest(url("w$worker.example")).map { it.name to it.value }.toSet()
            }
            assertEquals("落盘结果必须与最终内存快照一致", memory, disk)

            jar.clear()
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }
            assertTrue(jar.loadForRequest(url("w0.example")).isEmpty())
            assertTrue(
                "登出后存储不得残留会话键",
                store.values.value.keys.none { it.startsWith("session.cookies.") },
            )

            jar.saveFromResponse(url("w0.example"), listOf(cookie("after", "logout", "w0.example")))
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }
            val afterLogout = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { afterLogout.hydrate() } }
            assertEquals(
                mapOf("after" to "logout"),
                afterLogout.loadForRequest(url("w0.example")).associate { it.name to it.value },
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentAccessDuringInitialHydrationDoesNotHangOrLoseWrites() {
        val base = FakeKeyValueStore()
        val setupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val readerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val writer = DuskCookieJar(base, setupScope)
        val releaseRead = CompletableDeferred<Unit>()
        try {
            writer.saveFromResponse(url("disk.example"), listOf(cookie("disk", "old", "disk.example")))
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { writer.flush() } }

            val readStarted = CompletableDeferred<Unit>()
            val blockOnce = AtomicBoolean(true)
            val gated = object : KeyValueStore by base {
                override suspend fun read(key: String): String? {
                    if (key == "session.cookies.index" && blockOnce.compareAndSet(true, false)) {
                        readStarted.complete(Unit)
                        releaseRead.await()
                    }
                    return base.read(key)
                }
            }
            val jar = DuskCookieJar(gated, readerScope)
            runBlocking { withTimeout(5_000) { readStarted.await() } }

            val workers = 8
            val started = CountDownLatch(workers)
            val failures = CopyOnWriteArrayList<Throwable>()
            val executor = Executors.newFixedThreadPool(workers, daemonThreadFactory("dusk-cookie-hydrate"))
            try {
                val futures = (0 until workers).map { thread ->
                    executor.submit {
                        started.countDown()
                        try {
                            if (thread % 2 == 0) {
                                jar.saveFromResponse(
                                    url("w$thread.example"),
                                    listOf(cookie("fresh$thread", "v$thread", "w$thread.example")),
                                )
                            } else {
                                jar.loadForRequest(url("disk.example"))
                            }
                        } catch (error: Throwable) {
                            failures += error
                        }
                    }
                }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                releaseRead.complete(Unit)
                futures.forEach { it.get(15, TimeUnit.SECONDS) }
            } finally {
                releaseRead.complete(Unit)
                executor.shutdownNow()
                assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
            }

            assertTrue("初始水合期间并发读写不得抛异常: $failures", failures.isEmpty())
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { jar.flush() } }
            assertEquals("disk" to "old", jar.loadForRequest(url("disk.example")).single().let { it.name to it.value })
            for (thread in 0 until workers step 2) {
                val loaded = jar.loadForRequest(url("w$thread.example")).single()
                assertEquals("fresh$thread", loaded.name)
                assertEquals("v$thread", loaded.value)
            }

            val restored = DuskCookieJar(base, readerScope)
            runBlocking(Dispatchers.IO) { withTimeout(15_000) { restored.hydrate() } }
            assertEquals("disk", restored.loadForRequest(url("disk.example")).single().name)
            for (thread in 0 until workers step 2) {
                assertEquals("fresh$thread", restored.loadForRequest(url("w$thread.example")).single().name)
            }
        } finally {
            releaseRead.complete(Unit)
            readerScope.cancel()
            setupScope.cancel()
        }
    }

    private fun cookie(name: String, value: String, domain: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain(domain)
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()

    private fun url(domain: String): HttpUrl = "https://$domain/".toHttpUrl()
}
