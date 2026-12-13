/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 强类型埋点事件
 *
 * 事件只承载不可变的字符串属性，避免把任意对象交给下游 Sink 造成生命周期泄漏。
 */
package com.lzq.dusk.telemetry.event

/**
 * 一条待上送的埋点事件。
 *
 * @param name 事件名，框架内置事件使用 `dusk.` 前缀。
 * @param properties 该事件自身的属性。
 * @param common 公共属性，预留给宿主统一下发的设备、渠道等维度；当前框架不主动填充。
 * @param atMillis 事件产生的毫秒时间戳，由注入时钟提供，便于测试可控。
 */
data class DuskTelemetryEvent(
    val name: String,
    val properties: Map<String, String> = emptyMap(),
    val common: Map<String, String> = emptyMap(),
    val atMillis: Long,
)
