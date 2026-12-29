/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点能力门面
 *
 * 根包只保留该入口类型；事件、插件、帧监控与 Compose 修饰符均在功能子包内。
 */
package com.lzq.dusk.telemetry

import androidx.annotation.AnyThread
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryState
import kotlinx.coroutines.flow.StateFlow

/**
 * 埋点门面，由 `Dusk.telemetry()` 返回。
 *
 * 插件未激活、未启用或未同意时，所有发送方法都静默丢弃，不抛异常。
 */
@AnyThread
class DuskTelemetry internal constructor(
    private val state: TelemetryState,
) {
    /** 当前隐私同意状态。 */
    val consent: StateFlow<Boolean>
        get() = state.consent

    /**
     * 更新隐私同意状态。
     *
     * 同意前产生的事件不会补发；关闭同意会立即停止事件投递与 JankStats。
     */
    fun setConsent(granted: Boolean) = state.setConsent(granted)

    /** 注册事件下游。 */
    fun addSink(sink: DuskAnalyticsSink) = state.addSink(sink)

    /** 移除事件下游。 */
    fun removeSink(sink: DuskAnalyticsSink) = state.removeSink(sink)

    /** 发送一条普通事件。 */
    fun track(name: String, properties: Map<String, String> = emptyMap()) = state.track(name, properties)

    /** 发送一条页面事件，事件名为 `dusk.screen.<name>`。 */
    fun screen(name: String, properties: Map<String, String> = emptyMap()) = state.screen(name, properties)

    /** 对当前前台活动调用系统 `reportFullyDrawn`，同一活动实例幂等。 */
    fun reportFullyDrawn() = state.reportFullyDrawn()

    /** 把崩溃显式转交给宿主配置的 [DuskCrashReporter]。 */
    fun reportCrash(throwable: Throwable, context: Map<String, String> = emptyMap()) =
        state.reportCrash(throwable, context)
}
