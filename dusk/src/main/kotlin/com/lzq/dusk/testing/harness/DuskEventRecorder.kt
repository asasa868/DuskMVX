/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:34
 * @version 2.0.0
 * @description: 线程安全的事件与状态序列记录器
 *
 * 纯 Kotlin 实现，不依赖 JUnit 或任何测试库；生产 Release 未被引用时由 R8 完全裁剪。
 */
package com.lzq.dusk.testing.harness

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/** 记录事件序列并支持等待断言。 */
@AnyThread
class DuskEventRecorder<E> {
    private val lock = Any()
    private val events = mutableListOf<E>()

    /** 记录一条事件。 */
    fun record(value: E) {
        synchronized(lock) { events += value }
    }

    /** 返回当前事件快照。 */
    fun snapshot(): List<E> = synchronized(lock) { events.toList() }

    /** 事件数量。 */
    val size: Int
        get() = synchronized(lock) { events.size }

    /** 清空记录。 */
    fun clear() {
        synchronized(lock) { events.clear() }
    }

    /**
     * 等待事件数量达到期望值。
     *
     * @return 达标时的事件快照。
     * @throws kotlinx.coroutines.TimeoutCancellationException 超时仍未达标时抛出。
     */
    suspend fun awaitCount(count: Int, timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS): List<E> =
        withTimeout(timeoutMillis) {
            while (size < count) delay(POLL_INTERVAL_MILLIS)
            snapshot()
        }

    private companion object {
        /** 默认等待超时。 */
        const val DEFAULT_TIMEOUT_MILLIS: Long = 2_000L

        /** 轮询间隔。 */
        const val POLL_INTERVAL_MILLIS: Long = 5L
    }
}

/** 状态序列断言辅助，不依赖断言库。 */
@AnyThread
object DuskSequenceAssertions {
    /**
     * 断言实际序列等于期望序列。
     *
     * @throws AssertionError 序列不一致时抛出，消息包含实际与期望内容。
     */
    fun <T> assertSequence(actual: List<T>, expected: List<T>) {
        if (actual != expected) {
            throw AssertionError(
                DuskErrorText.resolveKey(
                    "dusk_error_testing_state_sequence_mismatch_actual_expected",
                    actual,
                    expected,
                ),
            )
        }
    }
}
