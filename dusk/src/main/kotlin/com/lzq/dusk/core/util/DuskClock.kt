/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 可注入的时间读取契约
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.core.util

import androidx.annotation.AnyThread

/** 提供毫秒时间读取入口，业务代码不得假设其一定来自系统时钟。 */
@AnyThread
fun interface DuskClock {
    /** 返回当前毫秒时间。 */
    fun nowMillis(): Long
}
