/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点下游接口
 */
package com.lzq.dusk.telemetry.event

/** 埋点事件的最终消费者，可同时注册多个实现。 */
fun interface DuskAnalyticsSink {
    /** 接收一条已通过同意门控的事件；实现不得抛出异常，框架也会兜底捕获。 */
    fun track(event: DuskTelemetryEvent)
}
