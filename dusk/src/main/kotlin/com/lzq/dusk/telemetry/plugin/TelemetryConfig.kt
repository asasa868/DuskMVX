/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点插件配置
 */
package com.lzq.dusk.telemetry.plugin

import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink

/** 埋点能力配置，安装时复制全部字段与下游列表；配置对象不是线程安全对象，安装后修改不影响运行时。 */
class TelemetryConfig {
    /** 是否启用埋点；空值表示插件安装后立即启用。 */
    var enabled: Boolean? = null

    /** 隐私门控初始值；未同意前不向任何 Sink 发送事件，也不挂载 JankStats。 */
    var consent: Boolean = false

    /** 事件下游列表，安装时复制，之后修改该列表不影响运行时。 */
    var sinks: MutableList<DuskAnalyticsSink> = mutableListOf()

    /** 崩溃上报实现，为空或未同意时 [com.lzq.dusk.telemetry.DuskTelemetry.reportCrash] 不动作。 */
    var crashReporter: DuskCrashReporter? = null

    /** 是否启用 JankStats 掉帧采集，默认开启。 */
    var jankStatsEnabled: Boolean = true

    /** 调试构建主线程心跳超时毫秒数，零表示关闭。 */
    var mainStallMillis: Long = 0
        set(value) {
            require(value >= 0)
            field = value
        }

    /** 调试构建单帧耗时告警毫秒数，零表示关闭。 */
    var slowFrameMillis: Long = 0
        set(value) {
            require(value >= 0)
            field = value
        }

    /** 曝光修饰符判定为持续可见所需的最短毫秒数。 */
    var exposureMinVisibleMillis: Long = 500
}
