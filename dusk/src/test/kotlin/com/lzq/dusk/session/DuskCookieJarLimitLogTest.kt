/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 14:05
 * @version 2.11.0
 * @description: Cookie 上限警告日志测试
 *
 * 验证一次保存中无论淘汰或拒绝多少条都只记一条警告日志，未超限时不记录，
 * 且超限处理不影响已有 Cookie 的读取。
 */
package com.lzq.dusk.session

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.support.TestPluginContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskCookieJarLimitLogTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private lateinit var application: Application
    private lateinit var container: DuskContainer

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        container = DuskContainer()
        DuskContainer.replaceForTesting(container)
    }

    @After
    fun tearDown() {
        scope.cancel()
        DuskContainer.reset()
    }

    private fun captureWarnings(): MutableList<String> {
        val warnings = mutableListOf<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { level, _, message, _ -> if (level == LogLevel.WARN) warnings += message }
        }
        LoggingPlugin.install(TestPluginContext(application, container), config)
        return warnings
    }

    private fun cookie(name: String, value: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain("a.com")
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()

    @Test
    fun overflowEvictsAndLogsOnlyOncePerSave() = runBlocking {
        val warnings = captureWarnings()
        val jar = DuskCookieJar(
            EncryptedKeyValueStore(MemoryKeyValueStore(), DuskTink.generateTestKeysetHandle()),
            scope,
        )
        val target = "https://a.com/".toHttpUrl()

        jar.saveFromResponse(target, (0 until 100).map { cookie("c$it", "v$it") })
        // 一次保存写入 5 条并淘汰 5 条最旧记录，只记一条警告。
        jar.saveFromResponse(target, (100 until 105).map { cookie("c$it", "v$it") })
        // 超长单条被拒同样只记一条警告，已有记录不受影响。
        jar.saveFromResponse(target, listOf(cookie("huge", "x".repeat(5000))))
        drainLogs(jar)

        assertEquals("只有发生淘汰或拒绝的保存才记警告", 2, warnings.size)
        assertTrue("日志必须说明淘汰数量", warnings.first().contains("淘汰最旧 5 条"))
        assertTrue("日志必须说明拒绝数量", warnings.last().contains("拒绝超长 1 条"))
        val names = jar.loadForRequest(target).map { it.name }
        assertEquals(100, names.size)
        assertFalse("c0" in names)
        assertTrue("c104" in names)
        assertEquals("超长单条不得影响已有记录", 100, jar.loadForRequest(target).size)
    }

    @Test
    fun exactCountAndByteLimitsDoNotWarn() = runBlocking {
        val warnings = captureWarnings()
        val jar = DuskCookieJar(MemoryKeyValueStore(), scope)
        val target = "https://a.com/".toHttpUrl()
        jar.hydrate()

        jar.saveFromResponse(target, listOf(cookie("c0", "x".repeat(4094))) +
            (1 until 100).map { cookie("c$it", "v$it") })
        drainLogs(jar)

        assertTrue("恰好达到数量和字节上限不得记警告", warnings.isEmpty())
        val loaded = jar.loadForRequest(target)
        assertEquals(100, loaded.size)
        assertEquals(4094, loaded.single { it.name == "c0" }.value.length)
    }

    @Test
    fun coldQueuedSavesFinishBeforeWarningDrain() = runBlocking {
        assertSame(Looper.getMainLooper(), Looper.myLooper())
        val warnings = captureWarnings()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val memory = MemoryKeyValueStore()
        val store = object : KeyValueStore by memory {
            override suspend fun read(key: String): String? {
                if (key == "session.cookies.index") {
                    started.complete(Unit)
                    release.await()
                }
                return memory.read(key)
            }
        }
        val jar = DuskCookieJar(store, scope)
        val target = "https://a.com/".toHttpUrl()
        try {
            withTimeout(5_000) { started.await() }
            jar.saveFromResponse(target, (0 until 100).map { cookie("c$it", "v$it") })
            jar.saveFromResponse(target, (100 until 105).map { cookie("c$it", "v$it") })
            jar.saveFromResponse(target, listOf(cookie("huge", "x".repeat(5000))))
            assertTrue("水合阻塞时主线程保存只能排队", jar.loadForRequest(target).isEmpty())
            val drainingStarted = CompletableDeferred<Unit>()
            val draining = async(Dispatchers.IO) {
                drainingStarted.complete(Unit)
                drainLogs(jar)
            }
            try {
                withTimeout(5_000) { drainingStarted.await() }
                assertNull("保存仍排队时不得提前关闭日志", withTimeoutOrNull(200) {
                    draining.await()
                    true
                })
            } finally {
                release.complete(Unit)
            }
            withTimeout(5_000) { draining.await() }

            assertEquals("冷启动也应保留每次超限的一条警告", 2, warnings.size)
            assertTrue(warnings.first().contains("淘汰最旧 5 条"))
            assertTrue(warnings.last().contains("拒绝超长 1 条"))
            val names = jar.loadForRequest(target).map { it.name }
            assertEquals(100, names.size)
            assertFalse("c0" in names)
            assertFalse("huge" in names)
            assertTrue("c104" in names)
        } finally {
            release.complete(Unit)
        }
    }

    private suspend fun drainLogs(jar: DuskCookieJar) {
        // 保存可能仍在等待冷启动水合，先等保存结束再关闭日志接收端。
        jar.flush()
        val state = checkNotNull(container.logState)
        state.close()
        state.awaitClosed()
    }
}
