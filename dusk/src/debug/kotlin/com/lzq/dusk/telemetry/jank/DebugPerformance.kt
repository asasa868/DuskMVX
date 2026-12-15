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

    @Synchronized
    fun enable(value: Boolean) {
        active = value
        if (!value) samples.value = PerformanceSample()
    }

    @Synchronized
    fun consent(value: Boolean) {
        allowed = value
        if (!value) samples.value = PerformanceSample()
    }

    @Synchronized
    fun drawn() {
        if (!active || !allowed || samples.value.fullyDrawnMillis != null) return
        val duration = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        samples.value = samples.value.copy(fullyDrawnMillis = duration.coerceAtLeast(0))
    }

    @Synchronized
    fun record(event: DuskTelemetryEvent) {
        if (!active || !allowed || event.name != "dusk.jank") return
        val millis = event.properties["frameDurationMs"]?.toDoubleOrNull() ?: return
        if (!millis.isFinite() || millis < 0) return
        val slow = event.properties["isJank"]?.toBooleanStrictOrNull() ?: return
        val old = samples.value
        samples.value = old.copy(frames = old.frames + 1, jank = old.jank + if (slow) 1 else 0, lastFrameMillis = millis)
    }
}
