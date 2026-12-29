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
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.support.TestPluginContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskCookieJarLimitLogTest {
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
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
        val target = "https://a.com/".toHttpUrl()

        jar.saveFromResponse(target, (0 until 100).map { cookie("c$it", "v$it") })
        // 一次保存写入 5 条并淘汰 5 条最旧记录，只记一条警告。
        jar.saveFromResponse(target, (100 until 105).map { cookie("c$it", "v$it") })
        // 超长单条被拒同样只记一条警告，已有记录不受影响。
        jar.saveFromResponse(target, listOf(cookie("huge", "x".repeat(5000))))
        drainLogs()

        assertEquals("只有发生淘汰或拒绝的保存才记警告", 2, warnings.size)
        assertTrue("日志必须说明淘汰数量", warnings.first().contains("淘汰最旧 5 条"))
        assertTrue("日志必须说明拒绝数量", warnings.last().contains("拒绝超长 1 条"))
        val names = jar.loadForRequest(target).map { it.name }
        assertEquals(100, names.size)
        assertFalse("c0" in names)
        assertTrue("c104" in names)
        assertEquals("超长单条不得影响已有记录", 100, jar.loadForRequest(target).size)
    }

    private fun drainLogs() = runBlocking {
        val state = container.logState ?: return@runBlocking
        state.close()
        state.awaitClosed()
    }
}
