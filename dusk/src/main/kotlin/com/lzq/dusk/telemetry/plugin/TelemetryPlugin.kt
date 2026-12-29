/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点能力内置插件
 *
 * 默认 `DEFERRED`：未显式 `Dusk.activateDeferred()` 前不注册任何帧回调、
 * 不创建 JankStats、不接收崩溃，埋点调用静默丢弃。
 */
package com.lzq.dusk.telemetry.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置埋点插件。 */
object TelemetryPlugin : DuskPlugin<TelemetryConfig> {
    override val id: String = BuiltInPluginIds.TELEMETRY

    override val stage: InitStage = InitStage.DEFERRED

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): TelemetryConfig = TelemetryConfig()

    override fun install(context: DuskPluginContext, config: TelemetryConfig) {
        val tracker = context.container.activityTracker
        val crashRecoveryReporter: (Map<String, String>) -> Unit = { fields ->
            TelemetryRuntime.current().reportCrash(
                IllegalStateException(fields.getValue("exceptionType")),
                fields,
            )
        }
        context.onRollback {
            if (context.container.crashRecoveryReporter === crashRecoveryReporter) {
                context.container.crashRecoveryReporter = null
            }
            TelemetryRuntime.reset()
        }
        TelemetryRuntime.install(
            application = context.application,
            config = config,
            currentActivity = { tracker.topActivity },
            isForeground = { tracker.isAppForeground.value },
        )
        context.container.crashRecoveryReporter = crashRecoveryReporter
    }
}
