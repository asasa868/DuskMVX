/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点运行时状态
 *
 * 事件投递、Jank 采集与崩溃转交都先经过「已安装 + 已启用 + 已同意」三重门控；
 * 同意前的事件与崩溃直接丢弃，不做缓存也不补发。TTFD 只调用系统本地标记，仅要求已安装且已启用。
 */
package com.lzq.dusk.telemetry.plugin

import com.lzq.dusk.core.util.DuskSerialTaskQueue
import com.lzq.dusk.telemetry.jank.DEBUG_TOOLS
import com.lzq.dusk.telemetry.jank.debugSample
import android.app.Activity
import android.app.Application
import android.view.Window
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.jank.DebugAlerts
import com.lzq.dusk.telemetry.jank.DuskJankEngine
import com.lzq.dusk.telemetry.jank.DuskJankMonitor
import com.lzq.dusk.telemetry.jank.JankStatsEngine
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 只读数值状态，不持有下游实例，也不改变同意或监控挂载。 */
internal data class TelemetryDebugStatus(
    val installed: Boolean,
    val enabled: Boolean,
    val consent: Boolean,
    val jankStatsEnabled: Boolean,
    val sinkCount: Int,
    val monitorActive: Boolean,
    val slowFrameMillis: Long,
    val mainStallMillis: Long,
)

/**
 * 埋点运行时状态。
 *
 * @param clock 事件时间戳时钟，测试可注入固定时钟。
 * @param jankEngineFactory 帧引擎工厂，空值使用真实 JankStats；测试注入假引擎。
 */
internal class TelemetryState(
    private val clock: () -> Long = System::currentTimeMillis,
    private val jankEngineFactory: ((Window) -> DuskJankEngine)? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val queueCapacity: Int = TELEMETRY_QUEUE_CAPACITY,
) {
    private val mutableConsent = MutableStateFlow(false)
    private val sinks = CopyOnWriteArrayList<DuskAnalyticsSink>()
    private val fullyDrawnActivities = Collections.newSetFromMap(WeakHashMap<Activity, Boolean>())
    private var dispatchQueue: DuskSerialTaskQueue? = null

    @Volatile
    private var installed = false

    @Volatile
    private var enabled = false

    @Volatile
    private var jankStatsEnabled = true

    @Volatile
    private var crashReporter: DuskCrashReporter? = null

    @Volatile
    private var exposureMinVisibleMillis = DEFAULT_EXPOSURE_MIN_VISIBLE_MILLIS

    @Volatile
    private var monitor: DuskJankMonitor? = null

    @Volatile
    private var monitorActive = false

    private var slowFrameMillis = 0L
    private var mainStallMillis = 0L

    @Volatile
    private var generation = 0L

    @Volatile
    private var consentEpoch = 0L

    @Volatile
    private var currentActivity: () -> Activity? = { null }

    @Volatile
    private var isForeground: () -> Boolean = { false }

    /** 当前同意状态，供 Compose 订阅并在同意变化后立即取消或启动计时。 */
    val consent: StateFlow<Boolean> = mutableConsent.asStateFlow()

    /** 曝光判定阈值，转成纳秒供帧时钟使用。 */
    internal val exposureMinVisibleNanos: Long
        get() = exposureMinVisibleMillis * NANOS_PER_MILLI

    /** 返回已经登记的状态，不创建引擎或注册观察者。 */
    @Synchronized
    internal fun debugStatus(): TelemetryDebugStatus = TelemetryDebugStatus(
        installed = installed,
        enabled = enabled,
        consent = mutableConsent.value,
        jankStatsEnabled = jankStatsEnabled,
        sinkCount = sinks.size,
        monitorActive = monitorActive,
        slowFrameMillis = slowFrameMillis,
        mainStallMillis = mainStallMillis,
    )

    /** 冻结插件配置并启动帧监控；未启用或未同意时只登记状态，不挂载任何帧回调。 */
    @Synchronized
    internal fun install(
        application: Application,
        config: TelemetryConfig,
        currentActivity: () -> Activity?,
        isForeground: () -> Boolean,
    ) {
        resetLocked()
        installed = true
        enabled = config.enabled ?: true
        jankStatsEnabled = config.jankStatsEnabled
        slowFrameMillis = config.slowFrameMillis
        mainStallMillis = config.mainStallMillis
        exposureMinVisibleMillis = config.exposureMinVisibleMillis.coerceAtLeast(0L)
        crashReporter = config.crashReporter
        sinks.addAll(config.sinks.toList())
        mutableConsent.value = config.consent
        if (DEBUG_TOOLS) debugSample(consent = enabled && config.consent)
        this.currentActivity = currentActivity
        this.isForeground = isForeground
        if (jankStatsEnabled) {
            val installedGeneration = generation
            val createEngine = jankEngineFactory ?: { window: Window -> JankStatsEngine(window) }
            val created = DuskJankMonitor(
                application = application,
                currentActivity = { this.currentActivity() },
                isForeground = { this.isForeground() },
                isAllowed = { generation == installedGeneration && isJankAllowed() },
                emit = { duration, isJank ->
                    if (generation == installedGeneration && isJankAllowed()) emitJank(duration, isJank)
                },
                alerts = if (config.mainStallMillis > 0 || config.slowFrameMillis > 0) {
                    DebugAlerts(config.mainStallMillis, config.slowFrameMillis) { name, fields ->
                        if (generation == installedGeneration && isJankAllowed() && this.isForeground()) deliver(name, fields)
                    }
                } else null,
                engineFactory = { window ->
                    val delegate = createEngine(window)
                    object : DuskJankEngine {
                        @Volatile
                        private var running = false

                        override fun start(onFrame: (Long, Boolean) -> Unit) {
                            running = true
                            try {
                                delegate.start { duration, isJank ->
                                    if (running && generation == installedGeneration) onFrame(duration, isJank)
                                }
                                if (running && generation == installedGeneration) monitorActive = true
                            } catch (error: Throwable) {
                                running = false
                                throw error
                            }
                        }

                        override fun stop() {
                            running = false
                            try {
                                delegate.stop()
                            } finally {
                                if (generation == installedGeneration) monitorActive = false
                            }
                        }
                    }
                },
            )
            monitor = created
            created.start()
        }
    }

    /** 清空全部运行时状态并停止帧监控，供插件回滚与测试隔离使用。 */
    @Synchronized
    internal fun reset() {
        resetLocked()
    }

    private fun resetLocked() {
        generation++
        consentEpoch++
        dispatchQueue?.close(drain = false)
        dispatchQueue = null
        monitor?.stop()
        monitor = null
        monitorActive = false
        slowFrameMillis = 0
        mainStallMillis = 0
        installed = false
        enabled = false
        jankStatsEnabled = true
        crashReporter = null
        exposureMinVisibleMillis = DEFAULT_EXPOSURE_MIN_VISIBLE_MILLIS
        currentActivity = { null }
        isForeground = { false }
        sinks.clear()
        mutableConsent.value = false
        if (DEBUG_TOOLS) debugSample(consent = false)
        synchronized(fullyDrawnActivities) { fullyDrawnActivities.clear() }
    }

    /** 更新同意状态；打开时若已在前台会立刻挂载，关闭时立刻卸载。 */
    @Synchronized
    fun setConsent(granted: Boolean) {
        if (mutableConsent.value == granted) return
        if (!granted) {
            consentEpoch++
            dispatchQueue?.discardPending()
        }
        mutableConsent.value = granted
        if (DEBUG_TOOLS) debugSample(consent = enabled && granted)
        monitor?.refresh()
    }

    /** 注册事件下游，重复注册同一实例会被忽略。 */
    @Synchronized
    fun addSink(sink: DuskAnalyticsSink) {
        if (sinks.none { it === sink }) sinks.add(sink)
    }

    /** 移除事件下游。 */
    @Synchronized
    fun removeSink(sink: DuskAnalyticsSink) {
        sinks.removeAll { it === sink }
    }

    /** 发送一条普通事件。 */
    fun track(name: String, properties: Map<String, String>) {
        deliver(name, properties)
    }

    /** 发送一条页面事件，事件名统一为 `dusk.screen.<name>`。 */
    fun screen(name: String, properties: Map<String, String>) {
        deliver(SCREEN_PREFIX + name, properties)
    }

    /** 对当前前台活动调用一次系统 TTFD 标记，同一活动实例只调用一次。 */
    fun reportFullyDrawn() {
        if (!installed || !enabled) return
        val activity = currentActivity() ?: return
        val first = synchronized(fullyDrawnActivities) { fullyDrawnActivities.add(activity) }
        if (first) {
            activity.reportFullyDrawn()
            if (DEBUG_TOOLS && mutableConsent.value) debugSample()
        }
    }

    /** 把崩溃交给宿主上报器；未同意时静默丢弃，上报器异常被吞掉，绝不影响崩溃现场。 */
    @Synchronized
    fun reportCrash(throwable: Throwable, context: Map<String, String>) {
        if (!installed || !enabled || !mutableConsent.value) return
        val reporter = crashReporter ?: return
        val expectedGeneration = generation
        val expectedConsentEpoch = consentEpoch
        val contextSnapshot = context.toMap()
        dispatchQueueLocked().tryEnqueue {
            if (!isDispatchable(expectedGeneration, expectedConsentEpoch)) return@tryEnqueue
            val _ = runCatching { reporter.report(throwable, contextSnapshot) }
        }
    }

    /** 发送曝光事件，属性中固定包含 key。 */
    fun trackExposure(key: String, properties: Map<String, String>) {
        deliver(EXPOSURE_EVENT, properties + (KEY_PROPERTY to key))
    }

    @Synchronized
    private fun deliver(name: String, properties: Map<String, String>) {
        if (!installed || !enabled || !mutableConsent.value) return
        val event = DuskTelemetryEvent(
            name = name,
            properties = properties.toMap(),
            common = emptyMap(),
            atMillis = clock(),
        )
        if (DEBUG_TOOLS) debugSample(event)
        val sinkSnapshot = sinks.toList()
        if (sinkSnapshot.isEmpty()) return
        val expectedGeneration = generation
        val expectedConsentEpoch = consentEpoch
        dispatchQueueLocked().tryEnqueue {
            sinkSnapshot.forEach { sink ->
                if (!isDispatchable(expectedGeneration, expectedConsentEpoch)) return@forEach
                val _ = runCatching { sink.track(event) }
            }
        }
    }

    private fun dispatchQueueLocked(): DuskSerialTaskQueue =
        dispatchQueue ?: DuskSerialTaskQueue(dispatcher, queueCapacity).also { dispatchQueue = it }

    private fun isDispatchable(expectedGeneration: Long, expectedConsentEpoch: Long): Boolean =
        generation == expectedGeneration && consentEpoch == expectedConsentEpoch &&
            installed && enabled && mutableConsent.value

    internal suspend fun awaitIdle() {
        val queue = synchronized(this) { dispatchQueue }
        queue?.awaitIdle()
    }

    private fun isJankAllowed(): Boolean = installed && enabled && jankStatsEnabled && mutableConsent.value

    private fun emitJank(frameDurationNanos: Long, isJank: Boolean) {
        deliver(
            JANK_EVENT,
            mapOf(
                FRAME_DURATION_PROPERTY to String.format(java.util.Locale.ROOT, "%.2f", frameDurationNanos / NANOS_PER_MILLI.toDouble()),
                IS_JANK_PROPERTY to isJank.toString(),
            ),
        )
    }

    private companion object {
        const val DEFAULT_EXPOSURE_MIN_VISIBLE_MILLIS = 500L
        const val NANOS_PER_MILLI = 1_000_000L
        const val SCREEN_PREFIX = "dusk.screen."
        const val EXPOSURE_EVENT = "dusk.exposure"
        const val JANK_EVENT = "dusk.jank"
        const val KEY_PROPERTY = "key"
        const val FRAME_DURATION_PROPERTY = "frameDurationMs"
        const val IS_JANK_PROPERTY = "isJank"
        const val TELEMETRY_QUEUE_CAPACITY = 1024
    }
}
