/**
 * @projectName com.lzq.dusk.telemetry.jank
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 发布构建的空告警实现
 *
 * 不创建线程、心跳或调试监听器，保留既有帧统计行为。
 */
package com.lzq.dusk.telemetry.jank

@Suppress("UNUSED_PARAMETER")
internal class DebugAlerts(stallMillis: Long, frameMillis: Long, emit: (String, Map<String, String>) -> Unit) {
    fun start() = Unit
    fun frame(nanos: Long) = Unit
    fun stop() = Unit
}

/** 发布构建编译期关闭调试入口。 */
internal const val DEBUG_TOOLS = false

/** 共用源码中的调试回调在发布构建全部内联为空。 */
@Suppress("NOTHING_TO_INLINE", "UNUSED_PARAMETER")
internal inline fun debugSample(event: com.lzq.dusk.telemetry.event.DuskTelemetryEvent? = null,
    enabled: Boolean? = null, consent: Boolean? = null) = Unit
