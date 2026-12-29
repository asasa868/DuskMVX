/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:55
 * @version 2.0.0
 * @description: 系统时钟实现
 *
 * 生产环境使用墙上时钟，测试通过注入 `DuskClock` 替身获得确定性时间。
 */
package com.lzq.dusk.core.util

import androidx.annotation.AnyThread

/** 直接读取系统墙上时间的时钟实现。 */
@AnyThread
class SystemDuskClock : DuskClock {
    /** 返回当前系统毫秒时间。 */
    override fun nowMillis(): Long = System.currentTimeMillis()
}
