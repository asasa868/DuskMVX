package com.lzq.dawn.init

import android.app.Service
import android.content.Intent
import android.os.*
import com.lzq.dawn.*

/** 测试 APK 中的独立日志进程，只通过 Binder 传递脱敏快照。 */
open class InitializationProcessService : Service() {
    private val messenger = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(message: Message) {
            val handler = Thread.getDefaultUncaughtExceptionHandler()
            val before = filesDir.walkTopDown().map { it.relativeTo(filesDir).path }.toList()
            val result = if (message.what == 2 || message.what == 3) {
                val builder = DawnConfiguration.Builder().install(Core) { debug = message.data.getBoolean("debug") }
                if (message.what == 2) builder.install(Logging) { enabled = message.data.getBoolean("log") }
                DuskMVX.initialize(application, builder.build())
            } else null
            val snapshot = DuskMVX.snapshot()
            val after = filesDir.walkTopDown().map { it.relativeTo(filesDir).path }.toList()
            message.replyTo.send(Message.obtain().apply {
                data = Bundle().apply {
                    putInt("pid", Process.myPid())
                    putBoolean("bound", snapshot.bound)
                    putString("role", snapshot.processRole.name)
                    putString("result", result?.name)
                    putBoolean("configured", snapshot.committedConfiguration != null)
                    putBoolean("debug", snapshot.committedConfiguration?.core?.debug ?: false)
                    putBoolean("loggingInstalled", snapshot.committedConfiguration?.logging != null)
                    putBoolean("log", snapshot.committedConfiguration?.logging?.enabled ?: false)
                    putString("keys", snapshot.committedConfiguration?.pluginKeys?.joinToString(",") { it.name })
                    putBoolean("actualKnown", snapshot.currentLogEnabled != null)
                    putBoolean("actual", snapshot.currentLogEnabled ?: false)
                    putBoolean("sameHandler", handler === Thread.getDefaultUncaughtExceptionHandler())
                    putBoolean("sameFiles", before == after)
                    putBoolean("sanitized", !snapshot.toString().contains(packageName) &&
                        !snapshot.toString().contains(filesDir.path) && !snapshot.toString().contains(javaClass.name))
                }
            })
        }
    })
    override fun onBind(intent: Intent): IBinder = messenger.binder
}

/** 与日志安装进程具有独立 PID 的核心-only 测试进程。 */
class CoreOnlyProcessService : InitializationProcessService()
