/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点运行时登记表
 *
 * 门面实例在进程内只创建一次，插件未激活时所有调用都会静默丢弃，不抛异常。
 */
package com.lzq.dusk.telemetry.plugin

import android.app.Activity
import android.app.Application
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.telemetry.DuskTelemetry

/** 埋点运行时登记表，仅包内与测试可见。 */
internal object TelemetryRuntime {
    private val state = TelemetryState()

    /** 进程级门面实例，插件安装前后保持同一引用。 */
    val facade: DuskTelemetry = DuskTelemetry(state)

    /** 返回当前门面，供门面类与 Compose 修饰符复用。 */
    fun current(): DuskTelemetry = facade

    /** 冻结插件配置。 */
    fun install(
        application: Application,
        config: TelemetryConfig,
        currentActivity: () -> Activity?,
        isForeground: () -> Boolean,
    ) {
        state.install(application, config, currentActivity, isForeground)
        DuskCapabilityResetRegistry.register(this, ::reset)
    }

    /** 清空状态，供插件回滚与测试隔离使用。 */
    fun reset() {
        DuskCapabilityResetRegistry.unregister(this)
        state.reset()
    }

    /** 返回内部状态，供同能力包内的 Compose 修饰符读取阈值。 */
    fun state(): TelemetryState = state
}
