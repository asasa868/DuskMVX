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

import androidx.datastore.core.ReadScope
import androidx.datastore.core.Storage
import androidx.datastore.core.StorageConnection
import androidx.datastore.core.WriteScope
import androidx.datastore.core.createSingleProcessCoordinator
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Test
    fun clearBeforeHydrateRemovesPersistedKeysAndKeepsSharedStorage() = runBlocking {
        val raw = MemoryKeyValueStore(mapOf("shared.other" to "keep"))
        val store = encrypted(raw)
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "a-value", domain = "a.com")))
        writer.saveFromResponse(url("b.com"), listOf(cookie("sid", "b-value", domain = "b.com")))
        writer.flush()
        assertTrue(raw.snapshot.value.keys.any { it.startsWith("session.cookies.") })

        // 新进程未 hydrate 任何 Cookie 时直接登出。
        val fresh = jar(store)
        fresh.clear()
        fresh.flush()

        assertEquals(
            "clear 必须清除磁盘残留的会话密文键与索引，且不得误删共享存储其它键",
            setOf("shared.other"),
            raw.snapshot.value.keys,
        )
        assertTrue(jar(store).loadForRequest(url("a.com")).isEmpty())
    }

    @Test
    fun concurrentOlderSaveCannotBePersistedAfterLogout() = runBlocking {
        val base = MemoryKeyValueStore()
        val saving = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val store = object : KeyValueStore by base {
            override suspend fun writeAll(values: Map<String, String>) {
                saving.complete(Unit)
                release.await()
                base.writeAll(values)
            }
        }
        val jar = jar(store)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "old")))
        try {
            withTimeout(5_000) { saving.await() }
            jar.clear()
            val flushed = async(start = CoroutineStart.UNDISPATCHED) { jar.flush() }
            assertTrue(jar.loadForRequest(target).isEmpty())
            assertFalse("登出回执须等待进行中的旧写入", flushed.isCompleted)
            release.complete(Unit)
            withTimeout(5_000) { flushed.await() }
            assertTrue("登出后重启不得恢复旧会话", jar(base).loadForRequest(target).isEmpty())
            assertTrue(base.snapshot.value.keys.none { it.startsWith("session.cookies.") })
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun flushReportsPartialPersistenceFailureAndLaterWriteRecovers() = runBlocking {
        val base = MemoryKeyValueStore()
        val failIndex = AtomicBoolean(true)
        val failure = IOException("索引写入失败")
        val store = object : KeyValueStore by base {
            override suspend fun write(key: String, value: String) {
                if (failIndex.get() && key == "session.cookies.index") throw failure
                base.write(key, value)
            }

            override suspend fun writeAll(values: Map<String, String>) {
                values.forEach { (key, value) -> write(key, value) }
            }
        }
        val jar = jar(store)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "first")))

        assertSame(failure, runCatching { jar.flush() }.exceptionOrNull())
        assertEquals(listOf("first"), jar.loadForRequest(target).map { it.value })
        assertEquals(setOf("session.cookies.a.com"), base.snapshot.value.keys)
        assertTrue(jar(base).loadForRequest(target).isEmpty())

        failIndex.set(false)
        jar.clear()
        jar.flush()
        assertTrue(base.snapshot.value.isEmpty())
        jar.saveFromResponse(target, listOf(cookie("sid", "recovered")))
        jar.flush()
        assertEquals("recovered", jar(base).loadForRequest(target).single().value)
    }

    @Test
    fun encryptedDataStoreKeepsDomainAndIndexTogetherWhenCommitFailsAndRecovers() = runBlocking {
        val keyset = DuskTink.generateTestKeysetHandle()
        val indexKey = stringPreferencesKey("session.cookies.index")
        val domainKey = stringPreferencesKey("session.cookies.b.com")
        val writeFailure = IOException("事务写入失败")
        val readFailure = IOException("磁盘读取失败")
        val storage = RecoveringPreferencesStorage()
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(storage, scope = firstScope)
            val store = EncryptedKeyValueStore(DataStoreKeyValueStore(dataStore), keyset)
            val jar = seedTwoDomains(store)
            val before = dataStore.data.first()
            val priorIndex = before[indexKey]
            storage.beforeWrite = { if (it[indexKey] != priorIndex) throw writeFailure }

            jar.clear("b.com")
            val failedWrite = runCatching { jar.flush() }.exceptionOrNull()
            assertTrue(failedWrite is IOException)
            assertEquals(writeFailure.message, failedWrite?.message)
            assertTrue(jar.loadForRequest(url("b.com")).isEmpty())
            assertEquals("提交失败后索引与域密文均保持原样", before, dataStore.data.first())

            storage.beforeWrite = {}
            jar.hydrate()
            jar.flush()
            val after = dataStore.data.first()
            assertFalse(priorIndex == after[indexKey])
            assertNull(after[domainKey])
            firstScope.coroutineContext[Job]!!.cancelAndJoin()

            val reopened = PreferenceDataStoreFactory.create(storage, scope = secondScope)
            val reopenedStore = EncryptedKeyValueStore(DataStoreKeyValueStore(reopened), keyset)
            storage.beforeRead = { throw readFailure }
            val failedRead = runCatching { reopenedStore.read("session.cookies.index") }.exceptionOrNull()
            assertTrue(failedRead is IOException)
            assertEquals(readFailure.message, failedRead?.message)
            storage.beforeRead = {}
            val restored = jar(reopenedStore)
            restored.hydrate()
            assertEquals("a", restored.loadForRequest(url("a.com")).single().value)
            assertTrue(restored.loadForRequest(url("b.com")).isEmpty())
            assertEquals(after, reopened.data.first())
        } finally {
            firstScope.coroutineContext[Job]!!.cancelAndJoin()
            secondScope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    @Test
    fun cancelledScopeBeforeWriteReportsCancelledReceipt() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        scope.cancel()
        val base = MemoryKeyValueStore()
        val jar = DuskCookieJar(base, scope)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "memory")))

        assertTrue(withTimeout(5_000) { runCatching { jar.flush() }.exceptionOrNull() } is CancellationException)
        assertEquals("memory", jar.loadForRequest(target).single().value)
        assertTrue(base.snapshot.value.isEmpty())
    }

    @Test
    fun cancellingFlushWaiterDoesNotCancelPersistence() = runBlocking {
        val base = MemoryKeyValueStore()
        val release = CompletableDeferred<Unit>()
        val store = object : KeyValueStore by base {
            override suspend fun writeAll(values: Map<String, String>) {
                release.await()
                base.writeAll(values)
            }
        }
        val jar = jar(store)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "saved")))
        val waiter = launch(start = CoroutineStart.UNDISPATCHED) { jar.flush() }
        try {
            assertFalse(waiter.isCompleted)
            waiter.cancelAndJoin()
            assertTrue(waiter.isCancelled)
        } finally {
            release.complete(Unit)
        }
        withTimeout(5_000) { jar.flush() }
        assertEquals("saved", jar(base).loadForRequest(target).single().value)
    }

    @Test
    fun firstSynchronousHydrationWaitsForSlowDisk() = runBlocking {
        val store = ReadHookStore()
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "disk")))
        writer.flush()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        store.beforeRead = { key ->
            if (key == "session.cookies.index") {
                started.complete(Unit)
                release.await()
            }
        }
        val reader = jar(store)
        val request = async(Dispatchers.IO) { reader.loadForRequest(url("a.com")) }
        try {
            withTimeout(5_000) { started.await() }
            assertFalse("首次同步水合必须等待读盘完成", request.isCompleted)
        } finally {
            release.complete(Unit)
        }
        assertEquals(listOf("disk"), withTimeout(5_000) { request.await() }.map { it.value })
    }

    @Test
    fun constructionStartsHydrationWithoutWaitingForFirstRequest() = runBlocking {
        val store = ReadHookStore()
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "disk")))
        writer.flush()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        store.beforeRead = { key ->
            if (key == "session.cookies.index") {
                started.complete(Unit)
                release.await()
            }
        }

        val reader = jar(store)
        try {
            withTimeout(5_000) { started.await() }
        } finally {
            release.complete(Unit)
        }
        withTimeout(5_000) { reader.hydrate() }

        assertEquals(listOf("disk"), reader.loadForRequest(url("a.com")).map { it.value })
    }

    @Test
    fun concurrentReadAndSaveDuringInitialHydrationKeepDiskAndMemoryCookies() = runBlocking {
        val store = ReadHookStore()
        val writer = jar(store)
        val target = url("a.com")
        writer.saveFromResponse(target, listOf(cookie("disk", "old")))
        writer.flush()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        store.beforeRead = { key ->
            if (key == "session.cookies.index") {
                started.complete(Unit)
                release.await()
            }
        }

        val reader = jar(store)
        val loading = async(Dispatchers.IO) { reader.loadForRequest(target) }
        val saving = async(Dispatchers.IO) { reader.saveFromResponse(target, listOf(cookie("fresh", "new"))) }
        try {
            withTimeout(5_000) { started.await() }
            assertFalse("水合未完成时后台读取不能提前返回空快照", loading.isCompleted)
            assertFalse("水合未完成时后台写入必须等待已落盘会话", saving.isCompleted)
        } finally {
            release.complete(Unit)
        }
        val loaded = withTimeout(5_000) { loading.await() }
        withTimeout(5_000) { saving.await() }
        reader.flush()

        assertTrue("并发读取必须包含已落盘会话", loaded.any { it.name == "disk" && it.value == "old" })
        assertEquals(
            mapOf("disk" to "old", "fresh" to "new"),
            reader.loadForRequest(target).associate { it.name to it.value },
        )
        assertEquals(
            mapOf("disk" to "old", "fresh" to "new"),
            jar(store).loadForRequest(target).associate { it.name to it.value },
        )
    }

    @Test
    fun repeatedHydrateIsIdempotentAndKeepsPersistenceOrder() = runBlocking {
        val store = encrypted(MemoryKeyValueStore())
        val target = url("a.com")
        val writer = jar(store)
        writer.saveFromResponse(target, listOf(cookie("first", "1")))
        writer.saveFromResponse(target, listOf(cookie("second", "2")))
        writer.flush()
        val reader = jar(store)

        reader.hydrate()
        reader.hydrate()
        reader.flush()

        assertEquals(listOf("first", "second"), reader.loadForRequest(target).map { it.name })
        assertEquals(listOf("first", "second"), jar(store).loadForRequest(target).map { it.name })
    }

    @Test
    fun cancelledInitialHydrationDoesNotHangBackgroundRequest() = runBlocking {
        val store = ReadHookStore()
        store.beforeRead = { awaitCancellation() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val reader = DuskCookieJar(store, scope)
        scope.cancel()

        val loaded = withTimeout(5_000) {
            withContext(Dispatchers.IO) { reader.loadForRequest(url("a.com")) }
        }

        assertTrue(loaded.isEmpty())
    }

    @Test
    fun completedAsyncHydrationReleasesScopeChildJob() = runBlocking {
        val store = ReadHookStore()
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "disk")))
        writer.flush()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val reader = DuskCookieJar(store, scope)

        reader.hydrate()
        reader.flush()

        assertEquals("会话", listOf("disk"), reader.loadForRequest(url("a.com")).map { it.value })
        assertEquals("完成后不得在宿主作用域残留子任务", 0, scope.coroutineContext[Job]!!.children.count())
        scope.cancel()
    }

    @Test
    fun preloadedJarDoesNotReadDiskOnFirstRequest() = runBlocking {
        val store = ReadHookStore()
        seedTwoDomains(store)
        val reader = jar(store)
        reader.hydrate()
        var reread = false
        store.beforeRead = { reread = true }

        assertEquals("a", reader.loadForRequest(url("a.com")).single().value)
        assertFalse("预加载后，首次请求应直接读取内存", reread)
    }

    @Test
    fun clearDomainBeforeHydrateRemovesOnlyThatDomain() = runBlocking {
        val raw = MemoryKeyValueStore(mapOf("shared.other" to "keep"))
        val store = encrypted(raw)
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "a-value", domain = "a.com")))
        writer.saveFromResponse(url("b.com"), listOf(cookie("sid", "b-value", domain = "b.com")))
        writer.flush()

        val fresh = jar(store)
        fresh.clear("A.com")
        fresh.flush()

        assertFalse("目标域密文键必须删除", raw.snapshot.value.keys.any { it.endsWith(".a.com") })
        assertTrue("其它域密文键必须保留", raw.snapshot.value.keys.any { it.endsWith(".b.com") })
        assertTrue("共享存储其它键不得被误删", raw.snapshot.value.containsKey("shared.other"))
        assertTrue(fresh.loadForRequest(url("a.com")).isEmpty())
        assertEquals(listOf("b-value"), fresh.loadForRequest(url("b.com")).map { it.value })
    }

    @Test
    fun clearTwoDomainsBeforeHydrateRetriesFailedRemovalAndKeepsOtherDomains() = runBlocking {
        val base = MemoryKeyValueStore()
        val writer = seedTwoDomains(base)
        writer.saveFromResponse(url("c.com"), listOf(cookie("sid", "c", domain = "c.com")))
        writer.flush()
        val failedDomain = "session.cookies.a.com"
        val failure = IOException("分域删除失败")
        val failRemoval = AtomicBoolean(true)
        val store = object : KeyValueStore by base {
            override suspend fun remove(key: String) {
                if (key == failedDomain && failRemoval.get()) throw failure
                base.remove(key)
            }
        }
        val fresh = jar(store)
        fresh.clear("a.com")
        assertSame(failure, runCatching { fresh.flush() }.exceptionOrNull())
        assertTrue(base.snapshot.value.containsKey(failedDomain))

        failRemoval.set(false)
        fresh.clear("b.com")
        fresh.flush()
        fresh.hydrate()

        assertEquals(setOf("session.cookies.index", "session.cookies.c.com"), base.snapshot.value.keys)
        assertTrue(fresh.loadForRequest(url("a.com")).isEmpty())
        assertTrue(fresh.loadForRequest(url("b.com")).isEmpty())
        assertEquals("c", fresh.loadForRequest(url("c.com")).single().value)
    }

    @Test
    fun sortsMatchedCookiesByLongestPathFirstAndKeepsTieOrder() = runBlocking {
        val store = encrypted(MemoryKeyValueStore())
        val jar = jar(store)
        val target = url("a.com", "/api/items")
        jar.saveFromResponse(target, listOf(cookie("root", "r1", path = "/")))
        jar.saveFromResponse(target, listOf(cookie("api", "a1", path = "/api")))
        jar.saveFromResponse(target, listOf(cookie("first", "f1", path = "/")))
        jar.saveFromResponse(target, listOf(cookie("second", "s1", path = "/")))

        val ordered = jar.loadForRequest(target).map { it.name }

        assertEquals("RFC 6265 要求路径更长者先发送，同长度保持稳定顺序", listOf("api", "root", "first", "second"), ordered)
    }

    @Test
    fun concurrentHydrateDoesNotOverwriteNewlySavedCookie() = runBlocking {
        val gated = GatedStore(MemoryKeyValueStore())
        val jar = jar(gated)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("old", "old-value")))
        jar.flush()
        jar.hydrate()

        gated.arm()
        val hydrateJob = launch(Dispatchers.IO) { jar.hydrate() }
        assertTrue("hydrate 应开始读取磁盘", gated.readStarted.await(2, TimeUnit.SECONDS))
        // hydrate 读取磁盘期间并发保存新的 Cookie。
        jar.saveFromResponse(target, listOf(cookie("fresh", "fresh-value")))
        gated.release()
        hydrateJob.join()
        jar.flush()

        val values = jar.loadForRequest(target).associate { it.name to it.value }
        assertEquals("并发 hydrate 不得覆盖读取期间新增的内存 Cookie", mapOf("old" to "old-value", "fresh" to "fresh-value"), values)
    }

    @Test
    fun hydrateKeepsMemoryWhenPreviousWriteFailed() = runBlocking {
        val store = FailingWriteStore(MemoryKeyValueStore())
        val jar = jar(store)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "kept")))
        assertTrue(runCatching { jar.flush() }.exceptionOrNull() is IOException)
        // 落盘失败后磁盘为空，显式 hydrate 不得把内存中尚未落盘的会话清掉。
        jar.hydrate()
        assertTrue(runCatching { jar.flush() }.exceptionOrNull() is IOException)

        assertEquals("落盘失败后 hydrate 必须保留内存会话", listOf("kept"), jar.loadForRequest(target).map { it.value })
    }

    @Test
    fun explicitHydrateKeepsMemoryWhenIndexReadFails() = runBlocking {
        val base = MemoryKeyValueStore()
        val failIndexRead = AtomicBoolean(false)
        val store = object : KeyValueStore by base {
            override suspend fun read(key: String): String? {
                if (failIndexRead.get() && key == "session.cookies.index") throw IOException("存储暂不可用")
                return base.read(key)
            }
        }
        val jar = jar(store)
        val target = url("a.com")
        jar.saveFromResponse(target, listOf(cookie("sid", "kept")))
        jar.flush()
        failIndexRead.set(true)

        jar.hydrate()

        assertEquals("索引读取失败不得清空内存会话", listOf("kept"), jar.loadForRequest(target).map { it.value })
    }

    @Test
    fun domainReadFailureRejectsWholeSnapshotEvenWithoutConcurrentWrites() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        // 用另一个容器只更新磁盘，原容器的内存代次保持不变。
        val writer = jar(store)
        writer.saveFromResponse(url("a.com"), listOf(cookie("sid", "disk")))
        writer.flush()
        val before = store.base.snapshot.value
        store.beforeRead = { if (it == "session.cookies.b.com") throw IOException("分域读取失败") }

        jar.hydrate()
        jar.flush()

        assertEquals("a", jar.loadForRequest(url("a.com")).single().value)
        assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
        assertEquals(before, store.base.snapshot.value)
        store.beforeRead = {}
        jar.hydrate()
        assertEquals("disk", jar.loadForRequest(url("a.com")).single().value)
    }

    @Test
    fun failedLastReadDoesNotPersistEarlierPruning() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        store.write("session.cookies.a.com", "{")
        val before = store.base.snapshot.value
        store.beforeRead = { if (it == "session.cookies.b.com") throw IOException("分域读取失败") }

        jar.hydrate()
        jar.flush()

        assertEquals(before, store.base.snapshot.value)
        assertEquals("a", jar.loadForRequest(url("a.com")).single().value)
        assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
    }

    @Test
    fun indexAndLastDomainCancellationPropagateWithoutReplacingMemory() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        for (key in listOf("session.cookies.index", "session.cookies.b.com")) {
            val cancellation = CancellationException("取消读取")
            store.beforeRead = { if (it == key) throw cancellation }

            val failure = runCatching { jar.hydrate() }.exceptionOrNull()

            assertSame(cancellation, failure)
            assertEquals("a", jar.loadForRequest(url("a.com")).single().value)
            assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
        }
    }

    @Test
    fun malformedIndexCannotReplaceMemoryWithEmptySnapshot() = runBlocking {
        val store = MemoryKeyValueStore()
        val jar = seedTwoDomains(store)
        store.write("session.cookies.index", "{")

        jar.hydrate()

        assertEquals("a", jar.loadForRequest(url("a.com")).single().value)
        assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
    }

    @Test
    fun cancelledWriteIndexReadKeepsNewSessionUntilNextSuccessfulWrite() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        val before = store.base.snapshot.value
        store.beforeRead = { if (it == "session.cookies.index") throw CancellationException("写入前取消") }
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "fresh")))
        assertTrue(runCatching { jar.flush() }.exceptionOrNull() is CancellationException)
        assertEquals(before, store.base.snapshot.value)

        store.beforeRead = {}
        jar.hydrate()
        jar.flush()

        assertEquals("fresh", jar.loadForRequest(url("a.com")).single().value)
        assertEquals("fresh", jar(store.base).loadForRequest(url("a.com")).single().value)
    }

    @Test
    fun cancelledReaderCannotApplySnapshotEvenIfLastReadReturnsNormally() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        store.remove("session.cookies.b.com")
        store.beforeRead = { if (it == "session.cookies.b.com") currentCoroutineContext().cancel() }

        val reading = launch { jar.hydrate() }
        reading.join()

        assertTrue(reading.isCancelled)
        assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
    }

    @Test
    fun concurrentSaveSurvivesFailureDuringLastDomainRead() = runBlocking {
        val store = ReadHookStore()
        val jar = seedTwoDomains(store)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        store.beforeRead = {
            if (it == "session.cookies.b.com") {
                started.complete(Unit)
                release.await()
                throw IOException("分域读取失败")
            }
        }

        val reading = launch { jar.hydrate() }
        withTimeout(5_000) { started.await() }
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "fresh")))
        release.complete(Unit)
        reading.join()
        jar.flush()

        assertEquals("fresh", jar.loadForRequest(url("a.com")).single().value)
        assertEquals("b", jar.loadForRequest(url("b.com")).single().value)
        assertEquals("fresh", jar(store.base).loadForRequest(url("a.com")).single().value)
    }

    @Test
    fun missingDomainIsSkippedAndMalformedDomainIsPrunedAfterCompleteRead() = runBlocking {
        val store = MemoryKeyValueStore()
        val jar = seedTwoDomains(store)
        store.remove("session.cookies.b.com")
        val before = store.snapshot.value
        jar.hydrate()
        jar.flush()
        assertTrue(jar.loadForRequest(url("b.com")).isEmpty())
        assertEquals(before, store.snapshot.value)

        store.write("session.cookies.b.com", "{")
        jar.hydrate()
        jar.flush()

        assertFalse(store.snapshot.value.containsKey("session.cookies.b.com"))
        assertEquals("a", jar.loadForRequest(url("a.com")).single().value)
        assertTrue(jar.loadForRequest(url("b.com")).isEmpty())
    }

    private suspend fun seedTwoDomains(store: KeyValueStore): DuskCookieJar {
        val jar = jar(store)
        jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "a")))
        jar.saveFromResponse(url("b.com"), listOf(cookie("sid", "b", domain = "b.com")))
        jar.flush()
        return jar
    }

    private class ReadHookStore(val base: MemoryKeyValueStore = MemoryKeyValueStore()) : KeyValueStore by base {
        var beforeRead: suspend (String) -> Unit = {}

        override suspend fun read(key: String): String? {
            beforeRead(key)
            return base.read(key)
        }
    }

    @Test
    fun concurrentHydrateDoesNotRestoreStaleDiskAfterFailedWrite() = runBlocking {
        val store = RecoveringStore(MemoryKeyValueStore())
        val jar = jar(store)
        val target = url("a.com")
        store.failWrites.set(true)
        jar.saveFromResponse(target, listOf(cookie("sid", "kept")))
        assertTrue(runCatching { jar.flush() }.exceptionOrNull() is IOException)
        store.failWrites.set(false)

        // 另一条线程上的 hydrate 先拿到失败时的空磁盘快照并停在那里。
        store.blockIndexReadOnReaderThread()
        val dispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "hydrate-reader").apply { isDaemon = true }
        }.asCoroutineDispatcher()
        val stale = CoroutineScope(SupervisorJob() + dispatcher).launch { jar.hydrate() }
        try {
            assertTrue("另一条线程上的 hydrate 应停在索引读取", store.readStarted.await(2, TimeUnit.SECONDS))

            // 本线程的 hydrate 保留内存，并把之前落盘失败的会话重新写盘成功。
            jar.hydrate()
            jar.flush()
            store.release()
            stale.join()
        } finally {
            stale.cancel()
            dispatcher.close()
        }

        assertEquals(
            "重新落盘之后，拿着旧磁盘快照的 hydrate 不得把内存会话清空",
            listOf("kept"),
            jar.loadForRequest(target).map { it.value },
        )
    }

    @Test
    fun persistenceWritesDoNotDependOnScopeThread() = runBlocking {
        val threads = java.util.Collections.synchronizedList(mutableListOf<Thread>())
        val base = MemoryKeyValueStore()
        val store = object : KeyValueStore by base {
            override suspend fun write(key: String, value: String) {
                threads += Thread.currentThread()
                base.write(key, value)
            }

            override suspend fun writeAll(values: Map<String, String>) {
                threads += Thread.currentThread()
                base.writeAll(values)
            }
        }
        val scopeThread = CompletableDeferred<Thread>()
        val dispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "dusk-scope-thread").apply { isDaemon = true }
        }.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            // 先让宿主线程真正启动并记下线程对象，落盘与否都会用到它。
            scope.launch { scopeThread.complete(Thread.currentThread()) }.join()
            val jar = DuskCookieJar(store, scope)
            jar.saveFromResponse(url("a.com"), listOf(cookie("sid", "v")))
            jar.flush()

            // 按线程对象比较而不是线程名：协程调试模式会在名字后面追加「 @coroutine#N」。
            val hostThread = scopeThread.await()
            assertTrue(threads.isNotEmpty())
            assertTrue(
                "落盘任务不得在宿主 scope 线程上执行，避免主线程同步读取时死锁：${threads.map { it.name }}",
                threads.none { it === hostThread },
            )
        } finally {
            scope.cancel()
            dispatcher.close()
        }
    }

    @Test
    fun synchronousReadOnScopeThreadDoesNotDeadlockWithPendingWrite() = runBlocking {
        val dispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "dusk-scope-thread").apply { isDaemon = true }
        }.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val jar = DuskCookieJar(MemoryKeyValueStore(), scope)
            val loaded = CompletableDeferred<Int>()
            scope.launch {
                // 等价于主线程上的用法：先排一次异步落盘，再在同一线程上同步读取触发 hydrate（内部等待落盘）。
                jar.clear()
                loaded.complete(runBlocking { jar.loadForRequest(url("a.com")).size })
            }

            assertEquals("同步读取必须等到落盘完成并正常返回", 0, withTimeout(5_000) { loaded.await() })
        } finally {
            scope.cancel()
            dispatcher.close()
        }
    }

    @Test
    fun enforcesPerDomainLimitByEvictingOldest() = runBlocking {
        val jar = jar(encrypted(MemoryKeyValueStore()))
        val target = url("a.com")

        jar.saveFromResponse(target, (0 until 100).map { cookie("c$it", "v$it") })
        assertEquals("恰好 100 条时不得淘汰", 100, jar.loadForRequest(target).size)

        jar.saveFromResponse(target, listOf(cookie("c100", "v100")))

        val names = jar.loadForRequest(target).map { it.name }
        assertEquals("超过单域上限必须淘汰到 100 条", 100, names.size)
        assertFalse("最旧的记录必须被淘汰", "c0" in names)
        assertTrue("其余旧记录必须保留", "c1" in names && "c99" in names)
        assertTrue("新记录必须保留", "c100" in names)
    }

    @Test
    fun overwritingCookieRefreshesItsEvictionOrder() = runBlocking {
        val jar = jar(encrypted(MemoryKeyValueStore()))
        val target = url("a.com")
        jar.saveFromResponse(target, (0 until 100).map { cookie("c$it", "v$it") })

        jar.saveFromResponse(target, listOf(cookie("c0", "refreshed")))
        jar.saveFromResponse(target, listOf(cookie("c100", "v100")))

        val loaded = jar.loadForRequest(target)
        val names = loaded.map { it.name }
        assertEquals(100, names.size)
        assertTrue("被重新保存的记录视为最新，不得被淘汰", "c0" in names)
        assertFalse("此时最旧的是 c1", "c1" in names)
        assertEquals("refreshed", loaded.first { it.name == "c0" }.value)
    }

    @Test
    fun enforcesTotalLimitAcrossDomainsByEvictingOldest() = runBlocking {
        val jar = jar(encrypted(MemoryKeyValueStore()))
        val domains = listOf("a.com", "b.com", "c.com", "d.com", "e.com")
        domains.forEach { domain ->
            jar.saveFromResponse(url(domain), (0 until 100).map { cookie("c$it", "v$it", domain = domain) })
        }
        assertEquals("5 个域各 100 条时总数恰好 500", 500, domains.sumOf { jar.loadForRequest(url(it)).size })

        jar.saveFromResponse(url("f.com"), listOf(cookie("f0", "v", domain = "f.com")))

        assertEquals(
            "超过总数上限必须淘汰到 500 条",
            500,
            (domains + "f.com").sumOf { jar.loadForRequest(url(it)).size },
        )
        val aNames = jar.loadForRequest(url("a.com")).map { it.name }
        assertEquals("全局最旧的 a.com 首条必须被淘汰", 99, aNames.size)
        assertFalse("c0" in aNames)
        assertTrue("c1" in aNames)
        assertEquals(1, jar.loadForRequest(url("f.com")).size)
    }

    @Test
    fun evictionOrderSurvivesRestart() = runBlocking {
        val store = encrypted(MemoryKeyValueStore())
        val first = jar(store)
        // 最先保存的域按字母序排在最后，用来区分「按保存先后」与「按域名字典序」恢复。
        val domains = listOf("z.com", "a.com", "b.com", "c.com", "d.com")
        domains.forEach { domain ->
            first.saveFromResponse(url(domain), (0 until 100).map { cookie("c$it", "v$it", domain = domain) })
        }
        first.flush()

        val second = jar(store)
        second.hydrate()
        second.saveFromResponse(url("f.com"), listOf(cookie("f0", "v", domain = "f.com")))

        val zNames = second.loadForRequest(url("z.com")).map { it.name }
        assertEquals("重启后仍按保存先后淘汰全局最旧记录", 99, zNames.size)
        assertFalse("最先保存的 z.com 首条必须被淘汰", "c0" in zNames)
        assertEquals(100, second.loadForRequest(url("a.com")).size)
        assertEquals(1, second.loadForRequest(url("f.com")).size)
    }

    @Test
    fun rejectsOversizedCookieWithoutDroppingExisting() = runBlocking {
        val jar = jar(encrypted(MemoryKeyValueStore()))
        val target = url("a.com")
        // 名称 3 字节 + 值 4093 字节 = 4096 字节，恰好在上限内。
        jar.saveFromResponse(target, listOf(cookie("big", "x".repeat(4093))))
        assertEquals("恰好 4096 字节必须接受", listOf("x".repeat(4093)), jar.loadForRequest(target).map { it.value })

        // 名称 3 字节 + 值 4094 字节 = 4097 字节，超出上限必须拒绝且不覆盖已有记录。
        jar.saveFromResponse(target, listOf(cookie("big", "y".repeat(4094))))
        assertEquals("超长单条不得覆盖已有同名记录", listOf("x".repeat(4093)), jar.loadForRequest(target).map { it.value })

        jar.saveFromResponse(target, listOf(cookie("other", "z".repeat(4094))))
        assertEquals("超长新记录不得写入", listOf("big"), jar.loadForRequest(target).map { it.name })

        // 多字节字符按 UTF-8 字节数计算：2048 个汉字为 6144 字节，字符数未超但字节数超限。
        jar.saveFromResponse(target, listOf(cookie("cn", "汉".repeat(2048))))
        assertEquals("多字节字符超长同样拒绝", listOf("big"), jar.loadForRequest(target).map { it.name })
    }

    /** 用实际 DataStore 执行事务，替换文件后端以稳定注入读写故障。 */
    private class RecoveringPreferencesStorage : Storage<Preferences> {
        @Volatile private var stored = emptyPreferences()
        @Volatile var beforeRead: () -> Unit = {}
        @Volatile var beforeWrite: (Preferences) -> Unit = {}

        override fun createConnection(): StorageConnection<Preferences> = object : StorageConnection<Preferences> {
            override val coordinator = createSingleProcessCoordinator("dusk-session-test")

            override suspend fun <R> readScope(block: suspend ReadScope<Preferences>.(Boolean) -> R): R {
                val scope = object : ReadScope<Preferences> {
                    override suspend fun readData(): Preferences {
                        beforeRead()
                        return stored
                    }

                    override fun close() = Unit
                }
                return scope.block(true)
            }

            override suspend fun writeScope(block: suspend WriteScope<Preferences>.() -> Unit) {
                var updated = stored
                val scope = object : WriteScope<Preferences> {
                    override suspend fun readData(): Preferences = updated

                    override suspend fun writeData(value: Preferences) {
                        beforeWrite(value)
                        updated = value
                    }

                    override fun close() = Unit
                }
                scope.block()
                stored = updated
            }

            override fun close() = Unit
        }
    }

    /** 读取前先捕获磁盘快照并在读取时阻塞，用于制造 hydrate 读取与并发写入的交错。 */
    private class GatedStore(private val delegate: MemoryKeyValueStore) : KeyValueStore {
        private val armed = AtomicBoolean(false)
        @Volatile private var snapshot: Map<String, String> = emptyMap()
        val readStarted = CountDownLatch(1)
        private val releaseLatch = CountDownLatch(1)

        fun arm() {
            snapshot = delegate.snapshot.value
            armed.set(true)
        }

        fun release() {
            releaseLatch.countDown()
        }

        override suspend fun read(key: String): String? {
            if (armed.get()) {
                readStarted.countDown()
                releaseLatch.await()
                return snapshot[key]
            }
            return delegate.read(key)
        }

        override fun observe(key: String): Flow<String?> = delegate.observe(key)

        override suspend fun write(key: String, value: String) = delegate.write(key, value)

        override suspend fun remove(key: String) = delegate.remove(key)

        override suspend fun clear() = delegate.clear()

        override suspend fun writeAll(values: Map<String, String>) = delegate.writeAll(values)
    }

    /**
     * 写入可切换失败的存储，并可挂起指定线程上的索引读取。
     *
     * 用于制造「一次 hydrate 重新落盘期间，另一次 hydrate 仍拿着旧磁盘快照」的交错。
     */
    private class RecoveringStore(private val delegate: MemoryKeyValueStore) : KeyValueStore {
        val failWrites = AtomicBoolean(false)
        val readStarted = CountDownLatch(1)
        private val releaseLatch = CountDownLatch(1)
        private val readerThreadPrefix = "hydrate-reader"
        @Volatile private var snapshot: Map<String, String> = emptyMap()

        /** 让读取线程上的下一次索引读取停在当前磁盘快照上。 */
        fun blockIndexReadOnReaderThread() {
            snapshot = delegate.snapshot.value
        }

        /** 放开被挂起的索引读取。 */
        fun release() {
            releaseLatch.countDown()
        }

        override suspend fun read(key: String): String? {
            if (key == "session.cookies.index" && Thread.currentThread().name.startsWith(readerThreadPrefix)) {
                readStarted.countDown()
                releaseLatch.await()
                return snapshot[key]
            }
            return delegate.read(key)
        }

        override fun observe(key: String): Flow<String?> = delegate.observe(key)

        override suspend fun write(key: String, value: String) {
            failOrRun { delegate.write(key, value) }
        }

        override suspend fun remove(key: String) {
            failOrRun { delegate.remove(key) }
        }

        override suspend fun clear() {
            failOrRun { delegate.clear() }
        }

        override suspend fun writeAll(values: Map<String, String>) {
            failOrRun { delegate.writeAll(values) }
        }

        private suspend fun failOrRun(block: suspend () -> Unit) {
            if (failWrites.get()) throw IOException("磁盘写失败")
            block()
        }
    }

    /** 写入与删除总是失败的存储，用于验证落盘失败状态。 */
    private class FailingWriteStore(private val delegate: MemoryKeyValueStore) : KeyValueStore {
        override suspend fun read(key: String): String? = delegate.read(key)

        override fun observe(key: String): Flow<String?> = delegate.observe(key)

        override suspend fun write(key: String, value: String) {
            throw IOException("磁盘写失败")
        }

        override suspend fun remove(key: String) {
            throw IOException("磁盘写失败")
        }

        override suspend fun clear() {
            throw IOException("磁盘写失败")
        }

        override suspend fun writeAll(values: Map<String, String>) {
            throw IOException("磁盘写失败")
        }
    }
}
