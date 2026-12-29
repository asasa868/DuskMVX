/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 崩溃上报 SPI
 *
 * 只做显式转发，不替换系统崩溃处理器；需要自动捕获时把 `CrashPlugin.listener`
 * 接到 `Dusk.telemetry().reportCrash(...)` 即可，两者互不干扰。
 */
package com.lzq.dusk.telemetry.crash

import androidx.annotation.WorkerThread

/** 崩溃上报实现，由宿主接入自有崩溃平台。 */
interface DuskCrashReporter {
    /** 上报一次崩溃，[context] 为调用方补充的诊断维度；由框架后台串行队列回调。 */
    @WorkerThread
    fun report(throwable: Throwable, context: Map<String, String> = emptyMap())
}
