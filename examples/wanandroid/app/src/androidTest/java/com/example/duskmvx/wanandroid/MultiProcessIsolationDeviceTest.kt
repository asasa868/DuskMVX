/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: 真实双进程默认存储与加密 Cookie 隔离设备验证
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.session.DuskSession
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** 真实主进程与 `:dusk_probe` 进程之间的默认存储隔离验证。 */
class MultiProcessIsolationDeviceTest {
    @get:Rule(order = 0)
    val guard = DeviceGuardRule()

    @Test
    fun mainAndProbeProcessesIsolateDefaultStorageAndEncryptedCookies() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WanApplication
        DuskMVX.initialize(app)
        assertTrue("框架必须已在主进程初始化", DuskMVX.snapshot().isInitialized)
        assertEquals("instrumentation 必须运行在目标主进程", app.packageName, currentProcessName(app))

        val suffix = System.nanoTime().toString()
        val mainKey = "multiprocess.main.$suffix"
        val probeKey = "multiprocess.probe.$suffix"
        val mainValue = "main-value-$suffix"
        val probeValue = "probe-value-$suffix"
        val cookieName = "dusk_multiprocess_session"
        val cookieDomain = "multiprocess-$suffix.example.com"
        val url = "https://$cookieDomain/".toHttpUrl()
        val store = DuskStorageRuntime.keyValueStore(app)
        val cookies = app.cookies
        val duskDir = File(app.filesDir, "dusk")
        val mainStoreFile = File(duskDir, "${DuskStorageRuntime.DEFAULT_DATA_STORE_NAME}.preferences_pb")
        val mainCookieFile = File(duskDir, "$DEFAULT_COOKIE_STORE_NAME.preferences_pb")
        val expectedProbeProcess = app.packageName + DuskProcessProbeService.PROCESS_SUFFIX
        val probeProcessKey = sanitizeProcessName(expectedProbeProcess)
        val probeStoreDir = File(duskDir, "process-$probeProcessKey")
        val probeStoreFile = File(probeStoreDir, "${DuskStorageRuntime.DEFAULT_DATA_STORE_NAME}.preferences_pb")
        val probeCookieFile = File(probeStoreDir, "$DEFAULT_COOKIE_STORE_NAME.preferences_pb")
        var client: ProbeClient? = null
        var probeCleaned = false
        var primary: Throwable? = null

        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(TIMEOUT_MS) {
                    store.write(mainKey, mainValue)
                    cookies.hydrate()
                    cookies.saveFromResponse(url, listOf(cookie(cookieName, mainValue, cookieDomain)))
                    cookies.flush()
                }
            }
            assertTrue("主进程默认键值存储必须保持旧路径：$mainStoreFile", mainStoreFile.isFile)
            assertTrue("主进程加密 Cookie 必须保持旧路径：$mainCookieFile", mainCookieFile.isFile)
            assertEquals(mainValue, readKey(store, mainKey))
            assertEquals(mainValue, cookieValue(cookies, url, cookieName))

            val active = ProbeClient(app)
            client = active
            active.connect()
            val response = active.probe(mainKey, probeKey, probeValue, cookieName, cookieDomain)

            assertEquals("副进程名必须来自真实独立进程", expectedProbeProcess, response.requireString(RESULT_PROCESS_NAME))
            assertNotEquals("探针必须运行在不同 PID", Process.myPid(), response.getInt(RESULT_PID))
            assertTrue("副进程必须完成框架初始化", response.getBoolean(RESULT_INITIALIZED))
            assertFalse("副进程不得看到主进程默认键值", response.getBoolean(RESULT_MAIN_KEY_VISIBLE))
            assertEquals("", response.getString(RESULT_MAIN_KEY_VALUE).orEmpty())
            assertEquals(probeValue, response.requireString(RESULT_PROBE_KEY_VALUE))
            assertFalse("副进程测试键应为本轮首次写入", response.getBoolean(DuskProcessProbeService.RESULT_PROBE_KEY_EXISTED))
            assertFalse("副进程不得看到主进程加密 Cookie", response.getBoolean(RESULT_MAIN_COOKIE_VISIBLE))
            assertEquals("", response.getString(RESULT_MAIN_COOKIE_VALUE).orEmpty())
            assertEquals(probeValue, response.requireString(RESULT_PROBE_COOKIE_VALUE))

            assertTrue("副进程默认存储目录必须按进程隔离：$probeStoreDir", probeStoreDir.isDirectory)
            assertTrue("副进程默认键值文件缺失：$probeStoreFile", probeStoreFile.isFile)
            assertTrue("副进程加密 Cookie 文件缺失：$probeCookieFile", probeCookieFile.isFile)
            assertNotEquals("主副进程默认键值存储不得共用文件", mainStoreFile.canonicalFile, probeStoreFile.canonicalFile)
            assertNotEquals("主副进程加密 Cookie 不得共用文件", mainCookieFile.canonicalFile, probeCookieFile.canonicalFile)
            assertEncryptedCookieFile(mainCookieFile, cookieName, mainValue)
            assertEncryptedCookieFile(probeCookieFile, cookieName, probeValue)
            assertSeparateKeysetPrefs(app, probeProcessKey)

            assertEquals("副进程写入后主进程键值必须保持原值", mainValue, readKey(store, mainKey))
            assertNull("主进程不得看到副进程键值", readKey(store, probeKey))
            runBlocking(Dispatchers.IO) {
                withTimeout(TIMEOUT_MS) {
                    val reopenedCookies = DuskSession.encrypted(app, this)
                    reopenedCookies.hydrate()
                    assertEquals("副进程不得覆盖主进程 Cookie", mainValue, cookieValue(reopenedCookies, url, cookieName))
                }
            }

            val cleanup = active.cleanup(probeKey, cookieName, cookieDomain)
            assertTrue("副进程测试键未清理", cleanup.getBoolean(RESULT_KEY_CLEANED))
            assertTrue("副进程测试 Cookie 未清理", cleanup.getBoolean(RESULT_COOKIE_CLEANED))
            probeCleaned = true
            Log.i(
                TAG,
                "双进程隔离通过：mainPid=${Process.myPid()} probePid=${response.getInt(RESULT_PID)} " +
                    "mainStore=${mainStoreFile.absolutePath} probeStore=${probeStoreFile.absolutePath} " +
                    "probeCookie=${probeCookieFile.absolutePath} keyset=$probeProcessKey",
            )
        } catch (error: Throwable) {
            primary = error
        } finally {
            val cleanupFailures = mutableListOf<Throwable>()
            fun cleanup(block: () -> Unit) {
                try {
                    block()
                } catch (error: Throwable) {
                    cleanupFailures += error
                }
            }
            cleanup {
                val activeClient = client
                if (!probeCleaned && activeClient?.isConnected == true) {
                    val response = activeClient.cleanup(probeKey, cookieName, cookieDomain)
                    check(response.getBoolean(RESULT_KEY_CLEANED)) { "副进程测试键未清理" }
                    check(response.getBoolean(RESULT_COOKIE_CLEANED)) { "副进程测试 Cookie 未清理" }
                }
            }
            cleanup { client?.close() }
            cleanup {
                runBlocking(Dispatchers.IO) {
                    withTimeout(TIMEOUT_MS) {
                        store.remove(mainKey)
                        cookies.clear(cookieDomain)
                        cookies.flush()
                        cookies.hydrate()
                    }
                }
            }
            cleanup {
                check(readKey(store, mainKey) == null) { "主进程测试键未清理" }
                check(cookieValue(cookies, url, cookieName) == null) { "主进程测试 Cookie 未清理" }
            }
            val failure = primary
            if (failure != null) {
                cleanupFailures.forEach(failure::addSuppressed)
            } else if (cleanupFailures.isNotEmpty()) {
                val error = cleanupFailures.first()
                cleanupFailures.drop(1).forEach(error::addSuppressed)
                primary = error
            }
        }

        primary?.let { throw it }
    }

    private fun readKey(store: KeyValueStore, key: String): String? = runBlocking(Dispatchers.IO) {
        withTimeout(TIMEOUT_MS) { store.read(key) }
    }

    private fun cookieValue(jar: com.lzq.dusk.session.DuskCookieJar, url: HttpUrl, name: String): String? =
        jar.loadForRequest(url).firstOrNull { cookie -> cookie.name == name }?.value

    private fun cookie(name: String, value: String, domain: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain(domain)
        .path("/")
        .httpOnly()
        .build()

    private fun assertEncryptedCookieFile(file: File, cookieName: String, cookieValue: String) {
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("Cookie 文件不得包含名称明文：${file.absolutePath}", raw.contains(cookieName))
        assertFalse("Cookie 文件不得包含值明文：${file.absolutePath}", raw.contains(cookieValue))
    }

    private fun assertSeparateKeysetPrefs(app: Application, probeProcessKey: String) {
        val prefsDir = File(app.dataDir, "shared_prefs")
        val mainPrefs = File(prefsDir, "dusk_crypto_prefs.xml")
        val probePrefs = File(prefsDir, "dusk_crypto_prefs_$probeProcessKey.xml")
        assertTrue("主进程密钥集偏好文件缺失：$mainPrefs", mainPrefs.isFile)
        assertTrue("副进程密钥集偏好文件缺失：$probePrefs", probePrefs.isFile)
        assertNotEquals("主副进程不得共用密钥集偏好文件", mainPrefs.canonicalFile, probePrefs.canonicalFile)
    }

    private fun currentProcessName(app: Application): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName()
        }
        return runCatching {
            File("/proc/self/cmdline").readText().substringBefore('\u0000').trim().ifBlank { null }
        }.getOrNull() ?: app.packageName
    }

    private fun sanitizeProcessName(processName: String): String {
        val prefix = buildString {
            processName.forEach { char ->
                append(
                    when {
                        char in 'a'..'z' || char in '0'..'9' || char == '_' || char == '-' -> char
                        char in 'A'..'Z' -> char.lowercaseChar()
                        else -> '_'
                    },
                )
            }
        }.trim('_').take(48).ifEmpty { "process" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(processName.toByteArray(Charsets.UTF_8))
        val hash = buildString(16) {
            repeat(16) { index ->
                val value = digest[index / 2].toInt() and 0xFF
                val nibble = if (index % 2 == 0) value ushr 4 else value and 0x0F
                append("0123456789abcdef"[nibble])
            }
        }
        return "$prefix-$hash"
    }

    private fun Bundle.requireString(key: String): String =
        checkNotNull(getString(key)) { "探针响应缺少字段：$key" }

    private class ProbeClient(private val app: WanApplication) : AutoCloseable {
        private val thread = HandlerThread("dusk-probe-client-${System.nanoTime()}").apply { start() }
        private val responses = LinkedBlockingQueue<Pair<Int, Bundle>>()
        private val replyMessenger = Messenger(
            Handler(
                thread.looper,
                Handler.Callback { message ->
                    if (message.what == DuskProcessProbeService.MSG_RESULT) {
                        responses.offer(message.arg1 to message.data)
                    }
                    true
                },
            ),
        )
        private val serviceMessenger = AtomicReference<Messenger?>()
        private var connection: ServiceConnection? = null

        val isConnected: Boolean
            get() = serviceMessenger.get() != null

        fun connect() {
            val ready = CountDownLatch(1)
            val failure = AtomicReference<Throwable?>()
            val activeConnection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    if (service == null) {
                        failure.compareAndSet(null, IllegalStateException("副进程探针未返回绑定接口"))
                    } else {
                        serviceMessenger.set(Messenger(service))
                    }
                    ready.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    serviceMessenger.set(null)
                    failure.compareAndSet(null, IllegalStateException("副进程探针连接已断开"))
                    ready.countDown()
                }
            }
            val intent = Intent(app, DuskProcessProbeService::class.java)
                .setAction(DuskProcessProbeService.ACTION_PROBE)
            val bound = mainThreadAccess(description = "绑定副进程探针") {
                app.bindService(intent, activeConnection, Context.BIND_AUTO_CREATE)
            }
            check(bound) { "无法绑定副进程探针服务" }
            connection = activeConnection
            check(ready.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) { "等待副进程探针连接超时" }
            failure.get()?.let { throw it }
            check(isConnected) { "副进程探针未返回可用绑定" }
        }

        fun probe(
            mainKey: String,
            probeKey: String,
            probeValue: String,
            cookieName: String,
            cookieDomain: String,
        ): Bundle = request(
            DuskProcessProbeService.MSG_PROBE,
            Bundle().apply {
                putString(DuskProcessProbeService.EXTRA_MAIN_KEY, mainKey)
                putString(DuskProcessProbeService.EXTRA_PROBE_KEY, probeKey)
                putString(DuskProcessProbeService.EXTRA_PROBE_VALUE, probeValue)
                putString(DuskProcessProbeService.EXTRA_COOKIE_NAME, cookieName)
                putString(DuskProcessProbeService.EXTRA_COOKIE_DOMAIN, cookieDomain)
            },
        )

        fun cleanup(probeKey: String, cookieName: String, cookieDomain: String): Bundle = request(
            DuskProcessProbeService.MSG_CLEANUP,
            Bundle().apply {
                putString(DuskProcessProbeService.EXTRA_PROBE_KEY, probeKey)
                putString(DuskProcessProbeService.EXTRA_COOKIE_NAME, cookieName)
                putString(DuskProcessProbeService.EXTRA_COOKIE_DOMAIN, cookieDomain)
            },
        )

        private fun request(what: Int, payload: Bundle): Bundle {
            val target = checkNotNull(serviceMessenger.get()) { "副进程探针连接不可用" }
            responses.clear()
            target.send(
                Message.obtain(null, what).apply {
                    data = payload
                    replyTo = replyMessenger
                },
            )
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS)
            while (true) {
                val (command, response) = checkNotNull(responses.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                    "等待副进程探针响应超时：请求 $what"
                }
                if (command != what) continue
                response.getString(DuskProcessProbeService.RESULT_ERROR)?.let { error ->
                    throw AssertionError("副进程探针执行失败：$error")
                }
                return response
            }
        }

        override fun close() {
            try {
                connection?.let { active ->
                    mainThreadAccess(description = "解绑副进程探针") {
                        app.unbindService(active)
                    }
                }
                connection = null
            } finally {
                thread.quitSafely()
                thread.join(5_000)
                if (thread.isAlive) {
                    thread.quit()
                    thread.join(1_000)
                }
                check(!thread.isAlive) { "副进程探针客户端线程未退出" }
            }
        }
    }

    private companion object {
        const val TAG: String = "DuskMultiProcessTest"
        const val DEFAULT_COOKIE_STORE_NAME: String = "dusk.cookies"
        const val TIMEOUT_MS: Long = 15_000L

        const val RESULT_PROCESS_NAME: String = DuskProcessProbeService.RESULT_PROCESS_NAME
        const val RESULT_PID: String = DuskProcessProbeService.RESULT_PID
        const val RESULT_INITIALIZED: String = DuskProcessProbeService.RESULT_INITIALIZED
        const val RESULT_MAIN_KEY_VISIBLE: String = DuskProcessProbeService.RESULT_MAIN_KEY_VISIBLE
        const val RESULT_MAIN_KEY_VALUE: String = DuskProcessProbeService.RESULT_MAIN_KEY_VALUE
        const val RESULT_PROBE_KEY_VALUE: String = DuskProcessProbeService.RESULT_PROBE_KEY_VALUE
        const val RESULT_MAIN_COOKIE_VISIBLE: String = DuskProcessProbeService.RESULT_MAIN_COOKIE_VISIBLE
        const val RESULT_MAIN_COOKIE_VALUE: String = DuskProcessProbeService.RESULT_MAIN_COOKIE_VALUE
        const val RESULT_PROBE_COOKIE_VALUE: String = DuskProcessProbeService.RESULT_PROBE_COOKIE_VALUE
        const val RESULT_KEY_CLEANED: String = DuskProcessProbeService.RESULT_KEY_CLEANED
        const val RESULT_COOKIE_CLEANED: String = DuskProcessProbeService.RESULT_COOKIE_CLEANED
    }
}
