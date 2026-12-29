/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.12.0
 * @description: 返回栈条目结果邮箱
 *
 * 每个返回栈条目拥有独立的一次性邮箱：先到的结果先被消费，消费即出队；
 * 邮箱随条目实例存亡，不按路由值共享，也不写入 SavedState。
 */
package com.lzq.dusk.navigation.controller

import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * 返回栈条目的结果邮箱工厂。
 *
 * 控制器重建后使用全新邮箱，旧条目尚未消费的结果不会投递到新实例。
 */
internal class DuskNavResultStore {
    /** 为新的返回栈条目创建独立邮箱。 */
    fun createMailbox(): DuskNavResultMailbox = DuskNavResultMailbox()
}

/**
 * 单个返回栈条目的结果队列。
 *
 * 线程安全：内部以单锁保护队列与关闭状态，可在任意线程投递与消费。
 */
internal class DuskNavResultMailbox {
    private val lock = Any()
    private val pending = ArrayDeque<DuskRouteResult>()

    /** 版本号用于唤醒等待者，避免投递与挂起之间的丢失唤醒。 */
    private val version = MutableStateFlow(0L)
    private var open = true

    /** 向当前条目投递一个结果，排在已有结果之后；邮箱已关闭时丢弃。 */
    fun publish(result: DuskRouteResult): Boolean {
        synchronized(lock) {
            if (!open) return false
            pending.addLast(result)
            version.value += 1L
        }
        return true
    }

    /**
     * 挂起等待当前条目的下一个结果。
     *
     * 邮箱关闭后清除尚未消费的结果并返回空值，调用方据此结束结果流。
     */
    suspend fun await(): DuskRouteResult? {
        while (true) {
            var immediate: DuskRouteResult? = null
            var seen = 0L
            var active = false
            synchronized(lock) {
                active = open
                if (active) {
                    immediate = pending.removeFirstOrNull()
                    seen = version.value
                }
            }
            if (!active) return null
            immediate?.let { return it }
            version.first { it != seen }
        }
    }

    /** 关闭邮箱，丢弃未消费结果并唤醒所有挂起收集者。 */
    fun close() {
        synchronized(lock) {
            if (!open) return
            open = false
            pending.clear()
            version.value += 1L
        }
    }
}
