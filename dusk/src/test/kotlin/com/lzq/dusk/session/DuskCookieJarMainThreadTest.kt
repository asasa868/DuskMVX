/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 15:18"
 * @version 2.11.5
 * @description: 主线程访问异步水合 Cookie 容器的非阻塞回归
 */
package com.lzq.dusk.session

import android.os.Looper
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskCookieJarMainThreadTest {
    private fun cookie(name: String, value: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain("a.com")
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()

    private fun url(): HttpUrl = "https://a.com/".toHttpUrl()

    private fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Test
    fun mainThreadReadDuringHydrationReturnsCurrentSnapshotWithoutBlocking() {
        assertSame("Robolectric 用例必须在主线程执行", Looper.getMainLooper(), Looper.myLooper())
        val store = GatedStore()
        val scope = scope()
        try {
            val writer = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) {
                writer.saveFromResponse(url(), listOf(cookie("disk", "old")))
                writer.flush()
            }
            val started = CountDownLatch(1)
            val release = CompletableDeferred<Unit>()
            store.beforeRead = { key ->
                if (key == "session.cookies.index") {
                    started.countDown()
                    withTimeoutOrNull(2_000) { release.await() }
                }
            }
            val reader = DuskCookieJar(store, scope)
            val autoRelease = scope.launch {
                delay(1_000)
                release.complete(Unit)
            }
            assertTrue("后台水合应开始读取", started.await(2, TimeUnit.SECONDS))

            val startedAt = System.nanoTime()
            val loaded = reader.loadForRequest(url())
            val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)

            assertTrue("主线程读取不得等待水合完成，实际耗时 ${elapsedMillis}ms", elapsedMillis < 500)
            assertTrue(loaded.isEmpty())
            release.complete(Unit)
            autoRelease.cancel()
            runBlocking(Dispatchers.IO) { reader.hydrate() }
            assertEquals(listOf("old"), reader.loadForRequest(url()).map { it.value })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun mainThreadSaveDuringHydrationQueuesAndPreservesPersistedCookies() {
        assertSame("Robolectric 用例必须在主线程执行", Looper.getMainLooper(), Looper.myLooper())
        val store = GatedStore()
        val scope = scope()
        try {
            val writer = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) {
                writer.saveFromResponse(url(), listOf(cookie("disk", "old")))
                writer.flush()
            }
            val started = CountDownLatch(1)
            val release = CompletableDeferred<Unit>()
            store.beforeRead = { key ->
                if (key == "session.cookies.index") {
                    started.countDown()
                    withTimeoutOrNull(2_000) { release.await() }
                }
            }
            val reader = DuskCookieJar(store, scope)
            val autoRelease = scope.launch {
                delay(1_000)
                release.complete(Unit)
            }
            assertTrue("后台水合应开始读取", started.await(2, TimeUnit.SECONDS))

            val startedAt = System.nanoTime()
            reader.saveFromResponse(url(), listOf(cookie("fresh", "new")))
            val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)

            assertTrue("主线程写入不得等待水合完成，实际耗时 ${elapsedMillis}ms", elapsedMillis < 500)
            release.complete(Unit)
            autoRelease.cancel()
            runBlocking(Dispatchers.IO) {
                reader.flush()
                val reloaded = DuskCookieJar(store, scope)
                reloaded.hydrate()
                assertEquals(
                    mapOf("disk" to "old", "fresh" to "new"),
                    reloaded.loadForRequest(url()).associate { it.name to it.value },
                )
            }
            assertEquals(
                mapOf("disk" to "old", "fresh" to "new"),
                reader.loadForRequest(url()).associate { it.name to it.value },
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun clearDominatesMainThreadSaveQueuedBeforeHydration() {
        assertSame("Robolectric 用例必须在主线程执行", Looper.getMainLooper(), Looper.myLooper())
        val store = GatedStore()
        val scope = scope()
        try {
            val writer = DuskCookieJar(store, scope)
            runBlocking(Dispatchers.IO) {
                writer.saveFromResponse(url(), listOf(cookie("disk", "old")))
                writer.flush()
            }
            val started = CountDownLatch(1)
            val release = CompletableDeferred<Unit>()
            store.beforeRead = { key ->
                if (key == "session.cookies.index") {
                    started.countDown()
                    withTimeoutOrNull(2_000) { release.await() }
                }
            }
            val reader = DuskCookieJar(store, scope)
            val autoRelease = scope.launch {
                delay(1_000)
                release.complete(Unit)
            }
            assertTrue("后台水合应开始读取", started.await(2, TimeUnit.SECONDS))

            reader.saveFromResponse(url(), listOf(cookie("fresh", "new")))
            reader.clear()
            release.complete(Unit)
            autoRelease.cancel()
            runBlocking(Dispatchers.IO) { reader.flush() }

            assertTrue("登出后不得复活排队中的主线程写入", reader.loadForRequest(url()).isEmpty())
            assertTrue("登出后磁盘也必须为空", store.snapshot.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    private class GatedStore(
        private val delegate: MemoryKeyValueStore = MemoryKeyValueStore(),
    ) : KeyValueStore by delegate {
        var beforeRead: suspend (String) -> Unit = {}

        override suspend fun read(key: String): String? {
            beforeRead(key)
            return delegate.read(key)
        }

        val snapshot: Map<String, String> get() = delegate.snapshot.value
    }
}
