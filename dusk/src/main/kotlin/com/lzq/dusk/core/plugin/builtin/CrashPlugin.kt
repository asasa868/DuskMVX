/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:05
 * @version 2.0.0
 * @description: 可链式转发的崩溃捕获插件
 *
 * 安装时实时抓取当前默认处理器，崩溃先通知宿主监听器并安全落盘，
 * 再按配置把异常交还给前任处理器，绝不吞掉 Bugly、Crashlytics 等三方崩溃链路。
 */
package com.lzq.dusk.core.plugin.builtin

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 崩溃插件配置。 */
class CrashConfig {
    /** 是否启用崩溃捕获，空值表示跟随 `!Core.debug`。 */
    var enabled: Boolean? = null

    /** 下次启动显示诊断恢复页，默认关闭，仅作用于主进程。 */
    var recoveryEnabled: Boolean = false

    /** 崩溃日志落盘目录，为空时不写文件。 */
    var directory: File? = null

    /** 是否把异常继续交还给安装时抓取到的前任处理器。 */
    var chainPreviousHandler: Boolean = true

    /** 崩溃时的宿主监听器，先于落盘与转发执行。 */
    var listener: ((Thread, Throwable) -> Unit)? = null
}

/**
 * 崩溃内置插件。
 *
 * 安装时记录前任处理器用于精准回滚；关闭时完全不替换系统处理器。
 */
object CrashPlugin : DuskPlugin<CrashConfig> {
    override val id: String = BuiltInPluginIds.CRASH

    override val stage: InitStage = InitStage.STARTUP

    override fun createConfig(): CrashConfig = CrashConfig()

    override fun install(context: DuskPluginContext, config: CrashConfig) {
        val enabled = config.enabled ?: !context.container.isDebug
        if (!enabled) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val recovery = if (config.recoveryEnabled && context.isMainProcess) {
            CrashRecovery(context.application.noBackupFilesDir).also { it.restore() }
        } else null
        context.container.crashRecovery = recovery
        val handler = DuskUncaughtExceptionHandler(config, previous, recovery)
        Thread.setDefaultUncaughtExceptionHandler(handler)
        context.onRollback {
            if (context.container.crashRecovery === recovery) context.container.crashRecovery = null
            if (Thread.getDefaultUncaughtExceptionHandler() === handler) {
                Thread.setDefaultUncaughtExceptionHandler(previous)
            }
        }
    }
}

/**
 * 链式崩溃处理器。
 *
 * 处理器内部任何环节都不允许向外抛异常，否则会掩盖原始崩溃；
 * 因此监听器与落盘都做兜底捕获，只记录失败不影响后续转发。
 */
internal class DuskUncaughtExceptionHandler(
    private val config: CrashConfig,
    private val previous: Thread.UncaughtExceptionHandler?,
    private val recovery: CrashRecovery? = null,
) : Thread.UncaughtExceptionHandler {
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val listener = config.listener
    private val crashDirectory = config.directory
    private val chainPreviousHandler = config.chainPreviousHandler

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        val _ = runCatching { listener?.invoke(thread, throwable) }
        val _ = runCatching { recovery?.record(throwable) }
        val _ = runCatching { writeCrashFile(thread, throwable) }
        if (chainPreviousHandler) {
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashFile(thread: Thread, throwable: Throwable) {
        val directory = crashDirectory ?: return
        directory.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val file = File(directory, "crash-$stamp-${thread.id}.log")
        file.appendText(
            buildString {
                append("时间：").append(timeFormat.format(Date())).append('\n')
                append("线程：").append(thread.name).append('\n')
                append("异常：").append(throwable.javaClass.name).append('\n')
                append(Log.getStackTraceString(throwable)).append('\n')
            },
        )
    }
}
