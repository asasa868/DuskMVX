/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:55
 * @version 2.0.0
 * @description: 轻量可插拔日志门面
 *
 * 取代 1.x 近千行的静态日志工具：默认只在控制台输出且默认关闭，
 * 文件落盘必须由宿主显式开启，未开启时整个安装过程不触碰磁盘。
 */
package com.lzq.dusk.core.plugin.builtin

import android.util.Log
import androidx.annotation.AnyThread
import androidx.annotation.WorkerThread
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.util.DuskSerialTaskQueue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 日志级别，顺序即严重程度。 */
enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR }

/** 日志出口契约，宿主可接入自己的采集通道。 */
fun interface DuskLogSink {
    /** 接收一条已经通过级别过滤的日志；由框架后台串行队列回调。 */
    @WorkerThread
    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?)
}

/** 文件日志配置，默认关闭。 */
class FileLogConfig {
    /** 是否开启文件日志，默认关闭。 */
    var enabled: Boolean = false

    /** 文件日志的最低级别。 */
    var minLevel: LogLevel = LogLevel.DEBUG

    /** 日志目录，开启文件日志时必须指定。 */
    var directory: File? = null

    /** 日志文件名前缀。 */
    var prefix: String = "dusk"

    /** 日志保留天数，小于等于零表示不清理。 */
    var saveDays: Int = 7
}

/** 日志插件配置。 */
class LoggingConfig {
    /** 是否启用日志，空值表示跟随 `Core.debug`。 */
    var enabled: Boolean? = null

    /** 未显式指定标签时使用的全局标签。 */
    var globalTag: String = "Dusk"

    /** 控制台与自定义出口的最低级别。 */
    var minLevel: LogLevel = LogLevel.DEBUG

    /** 是否输出到控制台。 */
    var consoleEnabled: Boolean = true

    /** 是否给每条日志加边框，便于在长日志中定位。 */
    var borderEnabled: Boolean = false

    /** 是否在日志前附加线程名。 */
    var headEnabled: Boolean = false

    /** 文件日志配置。 */
    val file: FileLogConfig = FileLogConfig()

    /** 微调文件日志配置。 */
    fun file(block: FileLogConfig.() -> Unit) {
        file.apply(block)
    }

    internal val sinks: MutableList<DuskLogSink> = mutableListOf()

    /** 追加一个自定义日志出口。 */
    fun sink(sink: DuskLogSink) {
        sinks += sink
    }
}

/** 生效中的日志状态，由 `Logging` 插件写入容器。 */
internal class DuskLogState(
    config: LoggingConfig,
    val enabled: Boolean,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    queueCapacity: Int = LOG_QUEUE_CAPACITY,
) {
    private val minLevel: LogLevel = config.minLevel
    private val globalTag: String = config.globalTag
    private val consoleEnabled: Boolean = config.consoleEnabled
    private val borderEnabled: Boolean = config.borderEnabled
    private val headEnabled: Boolean = config.headEnabled
    private val queue = DuskSerialTaskQueue(dispatcher, queueCapacity)
    private val sinks: List<DuskLogSink> = buildList {
        config.sinks.forEach { add(it) }
        if (config.file.enabled) {
            config.file.directory?.let { add(FileDuskLogSink(it, config.file)) }
        }
    }

    fun dispatch(level: LogLevel, tag: String?, message: String, throwable: Throwable?) {
        if (!enabled || level.ordinal < minLevel.ordinal) return
        val effectiveTag = tag ?: globalTag
        val body = buildString {
            if (headEnabled) append('[').append(Thread.currentThread().name).append("] ")
            if (borderEnabled) append("┃ ")
            append(message)
        }
        queue.tryEnqueue {
            if (consoleEnabled) {
                val _ = runCatching {
                    Log.println(level.toPriority(), effectiveTag, body)
                    throwable?.let { Log.println(Log.ERROR, effectiveTag, Log.getStackTraceString(it)) }
                }
            }
            sinks.forEach { sink -> val _ = runCatching { sink.log(level, effectiveTag, body, throwable) } }
        }
    }

    /** 停止接收新日志，已入队任务继续按序排空后自动结束工作协程。 */
    fun close() {
        queue.close(drain = true)
    }

    internal suspend fun awaitClosed() {
        queue.awaitClosed()
    }

    private fun LogLevel.toPriority(): Int = when (this) {
        LogLevel.VERBOSE -> Log.VERBOSE
        LogLevel.DEBUG -> Log.DEBUG
        LogLevel.INFO -> Log.INFO
        LogLevel.WARN -> Log.WARN
        LogLevel.ERROR -> Log.ERROR
    }

    private companion object {
        const val LOG_QUEUE_CAPACITY = 2048
    }
}

/** 追加写入按天切分日志文件的出口。 */
internal class FileDuskLogSink(
    private val directory: File,
    private val config: FileLogConfig,
) : DuskLogSink {
    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val lock = Any()
    private val minLevel: LogLevel = config.minLevel
    private val prefix: String = config.prefix
    private val saveDays: Int = config.saveDays

    init {
        val _ = runCatching { purgeExpired() }
    }

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        if (level.ordinal < minLevel.ordinal) return
        val _ = runCatching {
            synchronized(lock) {
                directory.mkdirs()
                val file = File(directory, "$prefix-${dayFormat.format(Date())}.log")
                val line = buildString {
                    append(timeFormat.format(Date())).append(' ').append(level.name).append('/').append(tag)
                        .append(": ").append(message).append('\n')
                    throwable?.let { append(Log.getStackTraceString(it)).append('\n') }
                }
                file.appendText(line)
            }
        }
    }

    /** 清理超过保留天数的历史日志。 */
    private fun purgeExpired() {
        val days = saveDays
        if (days <= 0 || !directory.isDirectory) return
        val expiredBefore = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("$prefix-") && file.lastModified() < expiredBefore) {
                file.delete()
            }
        }
    }
}

/**
 * 日志内置插件。
 *
 * 安装时只冻结配置，不创建后台线程；首次真正派发日志时按需启动单写者队列。
 * 队列满时丢弃新日志；回滚后恢复为空配置，已接受的日志继续排空且后续调用立即静默。
 */
object LoggingPlugin : DuskPlugin<LoggingConfig> {
    override val id: String = BuiltInPluginIds.LOGGING

    override val stage: InitStage = InitStage.STARTUP

    override fun createConfig(): LoggingConfig = LoggingConfig()

    override fun install(context: DuskPluginContext, config: LoggingConfig) {
        val resolved = config.enabled ?: context.container.isDebug
        val state = DuskLogState(config, resolved, context.container.dispatchers.io)
        val previous = context.container.logState
        context.container.logState = state
        previous?.close()
        context.onRollback {
            if (context.container.logState === state) context.container.logState = null
            state.close()
        }
    }
}

/**
 * 全局日志门面。
 *
 * 未安装 `Logging` 插件或插件被禁用时所有调用立即返回，不产生任何副作用。
 */
@AnyThread
object DuskLog {
    /** 当前是否启用日志。 */
    val isEnabled: Boolean
        get() = DuskContainer.current().logState?.enabled == true

    fun v(message: String, throwable: Throwable? = null) = write(LogLevel.VERBOSE, null, message, throwable)

    fun v(tag: String, message: String, throwable: Throwable? = null) = write(LogLevel.VERBOSE, tag, message, throwable)

    fun d(message: String, throwable: Throwable? = null) = write(LogLevel.DEBUG, null, message, throwable)

    fun d(tag: String, message: String, throwable: Throwable? = null) = write(LogLevel.DEBUG, tag, message, throwable)

    fun i(message: String, throwable: Throwable? = null) = write(LogLevel.INFO, null, message, throwable)

    fun i(tag: String, message: String, throwable: Throwable? = null) = write(LogLevel.INFO, tag, message, throwable)

    fun w(message: String, throwable: Throwable? = null) = write(LogLevel.WARN, null, message, throwable)

    fun w(tag: String, message: String, throwable: Throwable? = null) = write(LogLevel.WARN, tag, message, throwable)

    fun e(message: String, throwable: Throwable? = null) = write(LogLevel.ERROR, null, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) = write(LogLevel.ERROR, tag, message, throwable)

    private fun write(level: LogLevel, tag: String?, message: String, throwable: Throwable?) {
        val state = DuskContainer.current().logState ?: return
        if (!state.enabled) return
        state.dispatch(level, tag, message, throwable)
    }
}
