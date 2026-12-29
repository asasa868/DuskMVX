/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 可并发推进的确定性测试时钟
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.testing.fakes

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.util.DuskClock
import java.util.concurrent.atomic.AtomicLong

/** 仅由显式推进改变时间，支持并发调用且拒绝倒退和溢出。 */
@AnyThread
class FakeDuskClock(initialTimeMillis: Long = 0L) : DuskClock {
    private val current = AtomicLong(initialTimeMillis)

    /** 返回当前测试时间，读取不改变状态。 */
    override fun nowMillis(): Long = current.get()

    /** 原子推进非负毫秒数并返回新时间，非法值或溢出时保留原时间。 */
    fun advanceBy(milliseconds: Long): Long {
        require(milliseconds >= 0L) {
            DuskErrorText.resolveKey("dusk_error_testing_advancing_time_must_not_negative")
        }
        return current.updateAndGet { Math.addExact(it, milliseconds) }
    }
}
