/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:19
 * @version 2.11.0
 * @description 运行观测面板的有界性能数值来源
 */
package com.lzq.dusk.debug.observe

import android.os.SystemClock
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.telemetry.jank.DebugPerformance
import com.lzq.dusk.telemetry.jank.TelemetryPerformanceAlertKind
import com.lzq.dusk.telemetry.plugin.TelemetryDebugStatus
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime

internal enum class PerformanceAlertKind { SLOW_FRAME, MAIN_STALL }

internal data class PerformanceAlertSnapshot(
    val kind: PerformanceAlertKind,
    val atElapsedMillis: Long,
    val durationMillis: Long,
    val thresholdMillis: Long,
)

/** 帧率按桶覆盖的墙钟计算；零时长未定义帧率，无帧的有效时间段帧率为零。 */
internal data class PerformanceBucketSnapshot(
    val startElapsedMillis: Long,
    val durationMillis: Long,
    val frames: Long,
    val jank: Long,
    val averageFrameMillis: Double?,
    val maxFrameMillis: Double?,
    val fps: Double?,
)

/** 仅承载分类与数值，启动耗时是启动阶段插件累计安装耗时。 */
internal data class PerformanceWindowSnapshot(
    val available: Boolean,
    val consented: Boolean,
    val active: Boolean,
    val buckets: List<PerformanceBucketSnapshot> = emptyList(),
    val alerts: List<PerformanceAlertSnapshot> = emptyList(),
    val startupMillis: Long? = null,
    val fullyDrawnMillis: Long? = null,
    val windowMillis: Long = 0,
    val frames: Long = 0,
    val jank: Long = 0,
    val fps: Double? = null,
    val slowFrameCount: Long = 0,
    val mainStallCount: Long = 0,
    val lastSlowFrameElapsedMillis: Long? = null,
    val lastMainStallElapsedMillis: Long? = null,
)

/**
 * 复用既有帧与告警出口，不注册平台监听器或计时器。
 * 同时只有最近打开的面板持有窗口；旧面板退出不会清空新面板的数据。
 */
internal class RuntimePerformanceSource(
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val telemetryStatus: () -> TelemetryDebugStatus = { TelemetryRuntime.state().debugStatus() },
    private val debugEnabled: () -> Boolean = { DuskDebug.enabled },
    private val startupMillis: () -> Long? = {
        DuskDebug.initializationSnapshot()?.takeIf { it.isInitialized }?.plugins?.values
            ?.filter { it.stage == InitStage.STARTUP }?.sumOf { it.durationMs }
    },
) : AutoCloseable {
    private var token: Any? = DebugPerformance.openWindow(clock)
    private var paused = false
    private var closed = false
    private var lastPublishedAt: Long? = null
    private var published: PerformanceWindowSnapshot? = null
    private var publishedEpoch: Long? = null

    /** 每半秒最多发布一次数值变化；权限撤销与暂停立即清空，不受节流延迟。 */
    @Synchronized
    fun snapshot(nowElapsedMillis: Long = clock()): PerformanceWindowSnapshot {
        val status = telemetryStatus()
        val available = debugEnabled() && status.installed && status.enabled
        val consented = status.consent
        val active = available && consented && status.jankStatsEnabled && !paused && !closed &&
            DebugPerformance.ownsWindow(token)
        val previous = published
        val epoch = DebugPerformance.windowEpoch(token)
        if (!active) {
            DebugPerformance.clearWindow(token)
        } else if (previous != null && publishedEpoch == epoch && previous.available == available &&
            previous.consented == consented && previous.active) {
            val elapsed = lastPublishedAt?.let { nowElapsedMillis - it }
            if (elapsed != null && elapsed in 0L until PUBLISH_INTERVAL_MILLIS) return previous
        }
        val window = if (active) DebugPerformance.windowSnapshot(token, nowElapsedMillis) else null
        val next = PerformanceWindowSnapshot(
            available = available,
            consented = consented,
            active = active,
            buckets = window?.buckets.orEmpty().map { it.toPanelSnapshot() },
            alerts = window?.alerts.orEmpty().map { it.toPanelSnapshot() },
            startupMillis = if (available && consented && !closed) startupMillis() else null,
            fullyDrawnMillis = if (available && consented && !closed) DebugPerformance.state.value.fullyDrawnMillis else null,
            windowMillis = window?.windowMillis ?: 0,
            frames = window?.frames ?: 0,
            jank = window?.jank ?: 0,
            fps = window?.fps,
            slowFrameCount = window?.slowFrameCount ?: 0,
            mainStallCount = window?.mainStallCount ?: 0,
            lastSlowFrameElapsedMillis = window?.lastSlowFrameElapsedMillis,
            lastMainStallElapsedMillis = window?.lastMainStallElapsedMillis,
        )
        if (previous != null && next == previous) return previous
        published = next
        publishedEpoch = epoch
        lastPublishedAt = nowElapsedMillis
        return next
    }

    /** 暂停时释放并清空当前面板窗口，不影响历史面板累计样本或正常遥测。 */
    @Synchronized
    fun pause() {
        if (paused || closed) return
        paused = true
        DebugPerformance.closeWindow(token)
        token = null
        published = null
        lastPublishedAt = null
    }

    /** 恢复时从新的单调时间起点开始，不补录暂停期间的帧。 */
    @Synchronized
    fun resume() {
        if (!paused || closed) return
        paused = false
        token = DebugPerformance.openWindow(clock)
        published = null
        lastPublishedAt = null
    }

    /** 离开面板后丢弃数值环；重复关闭无副作用。 */
    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        DebugPerformance.closeWindow(token)
        token = null
        published = null
        lastPublishedAt = null
    }

    private companion object {
        const val PUBLISH_INTERVAL_MILLIS = 500L
    }
}

private fun com.lzq.dusk.telemetry.jank.TelemetryPerformanceBucket.toPanelSnapshot() =
    PerformanceBucketSnapshot(startElapsedMillis, durationMillis, frames, jank, averageFrameMillis, maxFrameMillis, fps)

private fun com.lzq.dusk.telemetry.jank.TelemetryPerformanceAlert.toPanelSnapshot() =
    PerformanceAlertSnapshot(
        if (kind == TelemetryPerformanceAlertKind.SLOW_FRAME) PerformanceAlertKind.SLOW_FRAME else PerformanceAlertKind.MAIN_STALL,
        atElapsedMillis, durationMillis, thresholdMillis,
    )
