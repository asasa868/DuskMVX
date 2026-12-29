/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:55
 * @version 2.0.0
 * @description: 可注入的协程调度器集合
 *
 * 框架内部所有并发入口都通过该契约取调度器，测试时可整体替换为确定性调度器，
 * 禁止在业务代码里直接写死 `Dispatchers.IO` 一类的全局单例。
 */
package com.lzq.dusk.core.util

import androidx.annotation.AnyThread
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 暴露框架需要的四类调度器。 */
@AnyThread
interface DuskDispatchers {
    /** 主线程调度器，允许从任意线程投递。 */
    val main: CoroutineDispatcher

    /** 主线程调度器，当前已在主线程时立即执行。 */
    val mainImmediate: CoroutineDispatcher

    /** 阻塞式磁盘与网络 I/O 调度器。 */
    val io: CoroutineDispatcher

    /** CPU 密集型计算调度器。 */
    val default: CoroutineDispatcher
}

/**
 * 基于 [Dispatchers] 的默认实现。
 *
 * 所有属性都是惰性取值：仅构造该实现不会触碰主线程 Looper，
 * 因此可以在纯 JVM 单元测试里安全地创建容器。
 */
@AnyThread
class DefaultDuskDispatchers : DuskDispatchers {
    override val main: CoroutineDispatcher get() = Dispatchers.Main
    override val mainImmediate: CoroutineDispatcher get() = Dispatchers.Main.immediate
    override val io: CoroutineDispatcher get() = Dispatchers.IO
    override val default: CoroutineDispatcher get() = Dispatchers.Default
}
