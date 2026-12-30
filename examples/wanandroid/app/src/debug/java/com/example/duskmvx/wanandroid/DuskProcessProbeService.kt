/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: 仅调试包可用的副进程默认存储与加密 Cookie 探针
 */
package com.example.duskmvx.wanandroid

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.session.DuskSession
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 运行在独立进程中的调试探针。
 *
 * 宿主应用会在副进程自动创建 [WanApplication] 并初始化框架；本服务再通过公开入口使用默认
 * `KeyValueStore` 与加密 Cookie 容器，把副进程读写结果返回给 instrumentation 主进程。
 */
class DuskProcessProbeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commandLock = Mutex()
    private val messenger = Messenger(
        Handler(
            Looper.getMainLooper(),
            Handler.Callback { message -> handleMessage(message) },
        ),
    )
    private lateinit var store: KeyValueStore
    private lateinit var cookies: DuskCookieJar

    override fun onCreate() {
        super.onCreate()
        DuskMVX.initialize(application)
        store = DuskStorageRuntime.keyValueStore(application)
        cookies = DuskSession.encrypted(application, scope)
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun handleMessage(message: Message): Boolean {
        val command = message.what
        if (command != MSG_PROBE && command != MSG_CLEANUP) return false
        val args = message.data
        val replyTo = message.replyTo
        scope.launch {
            val result = commandLock.withLock {
                runCatching { if (command == MSG_PROBE) probe(args) else cleanup(args) }
                    .getOrElse(::errorResult)
            }
            reply(replyTo, command, result)
        }
        return true
    }

    private suspend fun probe(args: Bundle): Bundle {
        val mainKey = args.requireString(EXTRA_MAIN_KEY)
        val probeKey = args.requireString(EXTRA_PROBE_KEY)
        val cookieName = args.requireString(EXTRA_COOKIE_NAME)
        val cookieDomain = args.requireString(EXTRA_COOKIE_DOMAIN)
        val probeValue = args.requireString(EXTRA_PROBE_VALUE)
        val url = "https://$cookieDomain/".toHttpUrl()

        val visibleMainKey = store.read(mainKey)
        val existingProbeKey = store.read(probeKey)
        store.write(probeKey, probeValue)
        val probeKeyAfterWrite = store.read(probeKey)

        cookies.hydrate()
        val visibleMainCookie = cookies.loadForRequest(url)
            .firstOrNull { cookie -> cookie.name == cookieName }
            ?.value
        cookies.saveFromResponse(
            url,
            listOf(
                Cookie.Builder()
                    .name(cookieName)
                    .value(probeValue)
                    .hostOnlyDomain(cookieDomain)
                    .path("/")
                    .httpOnly()
                    .build(),
            ),
        )
        cookies.flush()
        val reopenedCookies = DuskSession.encrypted(application, scope)
        reopenedCookies.hydrate()
        val probeCookieAfterWrite = reopenedCookies.loadForRequest(url)
            .firstOrNull { cookie -> cookie.name == cookieName }
            ?.value

        return Bundle().apply {
            putString(RESULT_PROCESS_NAME, (application as WanApplication).currentProcessName())
            putInt(RESULT_PID, Process.myPid())
            putBoolean(RESULT_INITIALIZED, DuskMVX.snapshot().isInitialized)
            putBoolean(RESULT_MAIN_KEY_VISIBLE, visibleMainKey != null)
            putString(RESULT_MAIN_KEY_VALUE, visibleMainKey.orEmpty())
            putBoolean(RESULT_PROBE_KEY_EXISTED, existingProbeKey != null)
            putString(RESULT_PROBE_KEY_VALUE, probeKeyAfterWrite.orEmpty())
            putBoolean(RESULT_MAIN_COOKIE_VISIBLE, visibleMainCookie != null)
            putString(RESULT_MAIN_COOKIE_VALUE, visibleMainCookie.orEmpty())
            putString(RESULT_PROBE_COOKIE_VALUE, probeCookieAfterWrite.orEmpty())
        }
    }

    private suspend fun cleanup(args: Bundle): Bundle {
        val probeKey = args.requireString(EXTRA_PROBE_KEY)
        val cookieName = args.requireString(EXTRA_COOKIE_NAME)
        val cookieDomain = args.requireString(EXTRA_COOKIE_DOMAIN)
        val url = "https://$cookieDomain/".toHttpUrl()

        store.remove(probeKey)
        val keyCleaned = store.read(probeKey) == null
        cookies.clear(cookieDomain)
        cookies.flush()
        cookies.hydrate()
        val cookieCleaned = cookies.loadForRequest(url).none { cookie -> cookie.name == cookieName }

        return Bundle().apply {
            putBoolean(RESULT_KEY_CLEANED, keyCleaned)
            putBoolean(RESULT_COOKIE_CLEANED, cookieCleaned)
        }
    }

    private fun reply(target: Messenger?, command: Int, data: Bundle) {
        if (target == null) return
        try {
            target.send(Message.obtain(null, MSG_RESULT, command, 0).apply { this.data = data })
        } catch (_: RemoteException) {
            // 客户端退出后不再回送结果。
        }
    }

    private fun errorResult(error: Throwable): Bundle = Bundle().apply {
        putString(RESULT_ERROR, error.stackTraceToString())
    }

    private fun Bundle.requireString(key: String): String =
        checkNotNull(getString(key)) { "探针请求缺少参数：$key" }

    companion object {
        const val ACTION_PROBE: String = "com.example.duskmvx.wanandroid.action.DUSK_PROCESS_PROBE"
        const val PROCESS_SUFFIX: String = ":dusk_probe"

        const val MSG_PROBE: Int = 1
        const val MSG_CLEANUP: Int = 2
        const val MSG_RESULT: Int = 3

        const val EXTRA_MAIN_KEY: String = "main_key"
        const val EXTRA_PROBE_KEY: String = "probe_key"
        const val EXTRA_COOKIE_NAME: String = "cookie_name"
        const val EXTRA_COOKIE_DOMAIN: String = "cookie_domain"
        const val EXTRA_PROBE_VALUE: String = "probe_value"

        const val RESULT_ERROR: String = "error"
        const val RESULT_PROCESS_NAME: String = "process_name"
        const val RESULT_PID: String = "pid"
        const val RESULT_INITIALIZED: String = "initialized"
        const val RESULT_MAIN_KEY_VISIBLE: String = "main_key_visible"
        const val RESULT_MAIN_KEY_VALUE: String = "main_key_value"
        const val RESULT_PROBE_KEY_EXISTED: String = "probe_key_existed"
        const val RESULT_PROBE_KEY_VALUE: String = "probe_key_value"
        const val RESULT_MAIN_COOKIE_VISIBLE: String = "main_cookie_visible"
        const val RESULT_MAIN_COOKIE_VALUE: String = "main_cookie_value"
        const val RESULT_PROBE_COOKIE_VALUE: String = "probe_cookie_value"
        const val RESULT_KEY_CLEANED: String = "key_cleaned"
        const val RESULT_COOKIE_CLEANED: String = "cookie_cleaned"
    }
}
