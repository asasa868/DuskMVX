/**
 * @projectName com.lzq.dusk.telemetry.jank
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 调试性能快照
 *
 * 只保留数值，撤销同意或卸载时丢弃全部样本。
 */
package com.lzq.dusk.telemetry.jank

import android.os.Process
import android.os.SystemClock
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 启动插件累计耗时、进程启动至首次完整绘制耗时及帧统计，单位为毫秒。 */
data class PerformanceSample(
    val startupMillis: Long? = null,
    val fullyDrawnMillis: Long? = null,
    val frames: Long = 0,
    val jank: Long = 0,
    val lastFrameMillis: Double? = null,
)

internal fun debugSample(event: DuskTelemetryEvent? = null, enabled: Boolean? = null, consent: Boolean? = null) {
    when {
        event != null -> DebugPerformance.record(event)
        enabled != null -> DebugPerformance.enable(enabled)
        consent != null -> DebugPerformance.consent(consent)
        else -> DebugPerformance.drawn()
    }
}

internal object DebugPerformance {
    private val samples = MutableStateFlow(PerformanceSample())
    val state = samples.asStateFlow()
    private var active = false
    private var allowed = false
    private var window: PerformanceWindow? = null

    @Synchronized
    fun enable(value: Boolean) {
        active = value
        if (!value) {
            samples.value = PerformanceSample()
            window?.clear()
        }
    }

    @Synchronized
    fun consent(value: Boolean) {
        allowed = value
        if (!value) {
            samples.value = PerformanceSample()
            window?.clear()
        }
    }

    @Synchronized
    fun drawn() {
        if (!active || !allowed || samples.value.fullyDrawnMillis != null) return
        val duration = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        samples.value = samples.value.copy(fullyDrawnMillis = duration.coerceAtLeast(0))
    }

    @Synchronized
    fun record(event: DuskTelemetryEvent) {
        if (!active || !allowed) return
        when (event.name) {
            "dusk.frame.slow" -> {
                recordAlert(event, TelemetryPerformanceAlertKind.SLOW_FRAME)
                return
            }
            "dusk.main.stall" -> {
                recordAlert(event, TelemetryPerformanceAlertKind.MAIN_STALL)
                return
            }
            "dusk.jank" -> Unit
            else -> return
        }
        val millis = event.properties["frameDurationMs"]?.toDoubleOrNull() ?: return
        if (!millis.isFinite() || millis < 0) return
        val slow = event.properties["isJank"]?.toBooleanStrictOrNull() ?: return
        val old = samples.value
        samples.value = old.copy(frames = old.frames + 1, jank = old.jank + if (slow) 1 else 0, lastFrameMillis = millis)
        window?.recordFrame(millis, slow)
    }

    private fun recordAlert(event: DuskTelemetryEvent, kind: TelemetryPerformanceAlertKind) {
        val duration = event.properties["durationMs"]?.toLongOrNull() ?: return
        val threshold = event.properties["thresholdMs"]?.toLongOrNull() ?: return
        if (duration < 0 || threshold <= 0 || duration < threshold) return
        window?.recordAlert(kind, duration, threshold)
    }

    @Synchronized
    internal fun openWindow(clock: () -> Long): Any {
        window?.clear()
        val created = PerformanceWindow(clock)
        window = created
        return created
    }

    @Synchronized
    internal fun ownsWindow(token: Any?): Boolean = token != null && window === token

    @Synchronized
    internal fun windowEpoch(token: Any?): Long? = if (ownsWindow(token)) window?.epoch else null

    @Synchronized
    internal fun clearWindow(token: Any?) {
        if (ownsWindow(token)) window?.clear()
    }

    @Synchronized
    internal fun closeWindow(token: Any?) {
        if (ownsWindow(token)) window = null
    }

    @Synchronized
    internal fun windowSnapshot(token: Any?, now: Long): TelemetryPerformanceWindowData? {
        if (!ownsWindow(token) || !active || !allowed) return null
        return window?.snapshot(now)
    }
}

internal enum class TelemetryPerformanceAlertKind { SLOW_FRAME, MAIN_STALL }

internal data class TelemetryPerformanceBucket(
    val startElapsedMillis: Long,
    val durationMillis: Long,
    val frames: Long,
    val jank: Long,
    val averageFrameMillis: Double?,
    val maxFrameMillis: Double?,
    val fps: Double?,
)

internal data class TelemetryPerformanceAlert(
    val kind: TelemetryPerformanceAlertKind,
    val atElapsedMillis: Long,
    val durationMillis: Long,
    val thresholdMillis: Long,
)

internal data class TelemetryPerformanceWindowData(
    val buckets: List<TelemetryPerformanceBucket>,
    val alerts: List<TelemetryPerformanceAlert>,
    val windowMillis: Long,
    val frames: Long,
    val jank: Long,
    val fps: Double?,
    val slowFrameCount: Long,
    val mainStallCount: Long,
    val lastSlowFrameElapsedMillis: Long?,
    val lastMainStallElapsedMillis: Long?,
)

/** 写入只修改当前槽位；空闲时间桶在读取时生成，不用额外心跳填充。 */
private class PerformanceWindow(private val clock: () -> Long) {
    var epoch = 0L
        private set
    private val buckets = Array(BUCKET_CAPACITY) { FrameBucket() }
    private val alerts = arrayOfNulls<TelemetryPerformanceAlert>(ALERT_CAPACITY)
    private var startedAt: Long? = clock().coerceAtLeast(0)
    private var lastRecordedAt = startedAt ?: 0
    private var alertCount = 0
    private var nextAlert = 0
    private var slowFrameCount = 0L
    private var mainStallCount = 0L
    private var lastSlowFrameAt: Long? = null
    private var lastMainStallAt: Long? = null

    fun clear() {
        epoch++
        buckets.forEach { it.reset(-1) }
        alerts.fill(null)
        startedAt = null
        lastRecordedAt = 0
        alertCount = 0
        nextAlert = 0
        slowFrameCount = 0
        mainStallCount = 0
        lastSlowFrameAt = null
        lastMainStallAt = null
    }

    fun recordFrame(millis: Double, isJank: Boolean) {
        val now = recordTime()
        val index = (now - start(now)) / BUCKET_MILLIS
        val bucket = buckets[(index % BUCKET_CAPACITY).toInt()]
        if (bucket.index != index) bucket.reset(index)
        bucket.frames++
        if (isJank) bucket.jank++
        // 增量均值避免有限但极大耗时在求和时溢出。
        bucket.average += (millis - bucket.average) / bucket.frames
        bucket.maximum = maxOf(bucket.maximum, millis)
    }

    fun recordAlert(kind: TelemetryPerformanceAlertKind, duration: Long, threshold: Long) {
        val now = recordTime()
        start(now)
        alerts[nextAlert] = TelemetryPerformanceAlert(kind, now, duration, threshold)
        nextAlert = (nextAlert + 1) % ALERT_CAPACITY
        alertCount = (alertCount + 1).coerceAtMost(ALERT_CAPACITY)
        when (kind) {
            TelemetryPerformanceAlertKind.SLOW_FRAME -> {
                slowFrameCount++
                lastSlowFrameAt = now
            }
            TelemetryPerformanceAlertKind.MAIN_STALL -> {
                mainStallCount++
                lastMainStallAt = now
            }
        }
    }

    fun snapshot(nowElapsedMillis: Long): TelemetryPerformanceWindowData {
        val now = maxOf(nowElapsedMillis, lastRecordedAt, 0L)
        val origin = start(now)
        val elapsed = (now - origin).coerceAtLeast(0)
        var lastIndex = elapsed / BUCKET_MILLIS
        val current = buckets[(lastIndex % BUCKET_CAPACITY).toInt()]
        // 整桶边界尚无新帧时展示刚结束的桶，保留完整六十秒。
        if (elapsed > 0 && elapsed % BUCKET_MILLIS == 0L && current.index != lastIndex) lastIndex--
        val firstIndex = (lastIndex - BUCKET_CAPACITY + 1).coerceAtLeast(0)
        val result = (firstIndex..lastIndex).map { index ->
            val bucket = buckets[(index % BUCKET_CAPACITY).toInt()]
            val duration = (elapsed - index * BUCKET_MILLIS).coerceIn(0, BUCKET_MILLIS)
            val frames = if (bucket.index == index) bucket.frames else 0
            TelemetryPerformanceBucket(
                startElapsedMillis = origin + index * BUCKET_MILLIS,
                durationMillis = duration,
                frames = frames,
                jank = if (bucket.index == index) bucket.jank else 0,
                averageFrameMillis = if (frames > 0) bucket.average else null,
                maxFrameMillis = if (frames > 0) bucket.maximum else null,
                fps = if (duration > 0) frames * 1000.0 / duration else null,
            )
        }
        val duration = (elapsed - firstIndex * BUCKET_MILLIS).coerceAtLeast(0)
        val frames = result.sumOf { it.frames }
        val orderedAlerts = List(alertCount) { offset ->
            alerts[(nextAlert - alertCount + ALERT_CAPACITY + offset) % ALERT_CAPACITY]!!
        }
        return TelemetryPerformanceWindowData(
            buckets = result,
            alerts = orderedAlerts,
            windowMillis = duration,
            frames = frames,
            jank = result.sumOf { it.jank },
            fps = if (duration > 0) frames * 1000.0 / duration else null,
            slowFrameCount = slowFrameCount,
            mainStallCount = mainStallCount,
            lastSlowFrameElapsedMillis = lastSlowFrameAt,
            lastMainStallElapsedMillis = lastMainStallAt,
        )
    }

    private fun recordTime(): Long {
        lastRecordedAt = maxOf(lastRecordedAt, clock(), 0L)
        return lastRecordedAt
    }

    private fun start(now: Long): Long = startedAt ?: now.also { startedAt = it }

    private class FrameBucket {
        var index = -1L
        var frames = 0L
        var jank = 0L
        var average = 0.0
        var maximum = 0.0

        fun reset(value: Long) {
            index = value
            frames = 0
            jank = 0
            average = 0.0
            maximum = 0.0
        }
    }

    private companion object {
        const val BUCKET_CAPACITY = 120
        const val BUCKET_MILLIS = 500L
        const val ALERT_CAPACITY = 100
    }
}
