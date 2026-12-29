/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 13:45
 * @version 2.11.0
 * @description: 能力运行时重置登记表
 *
 * 供测试基座等无法直接依赖相机、媒体等能力包的调用方统一重置能力运行时：
 * 能力包在安装时登记自己的重置动作，调用方只依赖内核的登记表。
 */
package com.lzq.dusk.core.plugin

import androidx.annotation.AnyThread

/**
 * 能力运行时重置登记表。
 *
 * 包边界规则禁止测试基座直接引用相机与媒体等能力包，因此需要随基座一起清理的运行时
 * 在安装时登记自己的重置动作，由基座在重置与关闭时逐个调用。
 *
 * 语义：
 * - 登记以调用方给出的键区分，同一键重复登记时后者替换前者，不叠加条目也不重复调用；
 * - [resetAll] 先一次性取出并清空全部登记项，再按登记顺序逐个调用动作；
 *   动作执行期间重新登记的条目保留到下一次重置，不会在同一次重置里被再次调用；
 * - 某个动作抛出异常时不阻断其余动作，全部执行完后抛出首个异常，其余作为被抑制异常附上；
 * - 没有任何登记项时 [resetAll] 什么都不做，对应运行时未安装时不会产生任何副作用。
 */
@AnyThread
internal object DuskCapabilityResetRegistry {
    private val lock = Any()
    private val entries = LinkedHashMap<Any, () -> Unit>()

    /** 当前已登记的条目数，供测试确认重置后登记项已清理。 */
    val size: Int
        get() = synchronized(lock) { entries.size }

    /**
     * 登记或替换某个能力运行时的重置动作。
     *
     * @param key 能力运行时的登记键，同一运行时必须始终使用同一个键。
     * @param action 重置动作，应把对应运行时恢复到未安装的初始状态。
     */
    fun register(key: Any, action: () -> Unit) {
        synchronized(lock) { entries[key] = action }
    }

    /** 移除某个能力运行时的登记项；未登记时忽略，供运行时自行清理时调用。 */
    fun unregister(key: Any) {
        synchronized(lock) { entries.remove(key) }
    }

    /** 逐个执行当前全部登记的重置动作并清空登记表。 */
    fun resetAll() {
        val pending: List<() -> Unit>
        synchronized(lock) {
            if (entries.isEmpty()) return
            pending = entries.values.toList()
            entries.clear()
        }
        var firstFailure: Throwable? = null
        pending.forEach { action ->
            try {
                action()
            } catch (error: Throwable) {
                val existing = firstFailure
                if (existing == null) firstFailure = error else existing.addSuppressed(error)
            }
        }
        firstFailure?.let { throw it }
    }
}
