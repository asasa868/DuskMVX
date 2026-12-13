/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 示例埋点事件展示
 *
 * 只保留最近 100 条事件供设置页与设备用例断言，不做任何网络上报。
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 进程内埋点事件观察器。 */
object TelemetryDemo {
    private val mutableEvents = MutableStateFlow<List<DuskTelemetryEvent>>(emptyList())

    /** 当前保留的事件快照。 */
    val events: StateFlow<List<DuskTelemetryEvent>> = mutableEvents.asStateFlow()

    /** 记录一条事件，只保留最近 100 条。 */
    fun record(event: DuskTelemetryEvent) {
        mutableEvents.update { current -> (current + event).takeLast(100) }
    }

    /** 清空事件，供设备用例隔离。 */
    fun reset() {
        mutableEvents.value = emptyList()
    }
}
