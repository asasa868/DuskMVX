/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:30
 * @version 2.0.0
 * @description: 框架初始化入口
 *
 * 宿主既可通过继承单层 `DuskApplication` 自动初始化，也可在无法更换基类时显式调用
 * [initialize]；所有装配语义（默认全装、宿主优先、两阶段、事务回滚）都由内核引擎实现。
 */
package com.lzq.dusk

import android.app.Application
import androidx.annotation.AnyThread
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.DuskInitializationRuntime
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot

/** 框架初始化门面。 */
@AnyThread
object DuskMVX {
    /**
     * 执行初始化。
     *
     * 幂等且线程安全：并发调用只会真正装配一次，后续调用直接返回当前脱敏快照。
     *
     * @param application 宿主应用实例。
     * @param block 宿主配置块，可覆盖、替换或禁装任意内置插件。
     * @return 本次初始化的脱敏快照。
     */
    fun initialize(
        application: Application,
        block: DuskConfiguration.Builder.() -> Unit = {},
    ): DuskInitializationSnapshot = DuskInitializationRuntime.withGlobalStateLock {
        DuskBuiltInPlugins.ensureRegistered()
        DuskInitializationRuntime.initialize(application, block)
    }

    /**
     * 激活延迟阶段插件。
     *
     * 幂等可重入：重复调用不会重复执行插件；未初始化时返回空快照。
     */
    fun activateDeferred(): DuskInitializationSnapshot = DuskInitializationRuntime.activateDeferred()

    /** 返回当前脱敏快照，未初始化时返回空快照。 */
    fun snapshot(): DuskInitializationSnapshot = DuskInitializationRuntime.snapshot()
}
