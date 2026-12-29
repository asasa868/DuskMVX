/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 09:05
 * @version 2.1.0
 * @description: 指数退避重试策略
 *
 * 只负责「失败后是否重试、重试前等待多久」，不感知网络与业务语义；
 * 取消异常永远立即穿透，参数非法在构造期 fail-fast，最后一次失败原样抛出。
 */
package com.lzq.dusk.core.state

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * 带指数退避与抖动的重试策略。
 *
 * 退避时长按 `initialDelayMillis * multiplier^(attempt-1)` 计算并受 [maxDelayMillis] 封顶，
 * 再叠加 `±jitterRatio` 的随机抖动，用于打散大量客户端的重试峰值。
 *
 * @param maxAttempts 最大尝试次数（含首次），必须大于等于 1。
 * @param initialDelayMillis 首次重试前的等待毫秒数，不得为负数。
 * @param maxDelayMillis 单次等待上限毫秒数，不得小于 [initialDelayMillis]。
 * @param multiplier 每次失败后的退避倍数，必须大于等于 1。
 * @param jitterRatio 抖动比例，取值 0.0..1.0，0 表示不抖动。
 * @param isRetryable 判定异常是否值得重试，返回 false 时立即抛出。
 */
@AnyThread
class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 500L,
    val maxDelayMillis: Long = 30_000L,
    val multiplier: Double = 2.0,
    val jitterRatio: Double = 0.2,
    val isRetryable: (Throwable) -> Boolean = { true },
) {
    init {
        require(maxAttempts >= 1) {
            DuskErrorText.resolveKey("dusk_error_retry_max_attempts_low", maxAttempts)
        }
        require(initialDelayMillis >= 0L) {
            DuskErrorText.resolveKey("dusk_error_retry_initial_delay_negative", initialDelayMillis)
        }
        require(maxDelayMillis >= initialDelayMillis) {
            DuskErrorText.resolveKey(
                "dusk_error_retry_max_delay_below_initial",
                maxDelayMillis,
                initialDelayMillis,
            )
        }
        require(multiplier.isFinite() && multiplier >= 1.0) {
            DuskErrorText.resolveKey("dusk_error_retry_multiplier_low", multiplier)
        }
        require(jitterRatio in 0.0..1.0) {
            DuskErrorText.resolveKey("dusk_error_retry_jitter_range", jitterRatio)
        }
    }

    /**
     * 执行给定代码块，失败时按策略重试。
     *
     * @param block 实际业务逻辑，入参为从 1 开始的尝试序号。
     * @return 首次成功时的返回值。
     * @throws CancellationException 代码块抛出取消异常时立即穿透，不参与重试。
     * @throws Throwable 达到最大次数或异常被判定为不可重试时，原样抛出最后一次失败。
     */
    suspend fun <T> execute(block: suspend (attempt: Int) -> T): T {
        var attempt = 1
        while (true) {
            try {
                return block(attempt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (attempt >= maxAttempts || !isRetryable(error)) throw error
                delay(delayMillisFor(attempt))
                attempt++
            }
        }
    }

    /** 计算第 [attempt] 次失败后、下一次尝试前的等待毫秒数。 */
    private fun delayMillisFor(attempt: Int): Long {
        val exponent = (attempt - 1).coerceIn(0, MAX_EXPONENT)
        val base = min(maxDelayMillis.toDouble(), initialDelayMillis.toDouble() * multiplier.pow(exponent))
        if (jitterRatio == 0.0) return base.toLong()
        val factor = 1.0 + (Random.nextDouble() * 2.0 - 1.0) * jitterRatio
        return (base * factor).toLong().coerceIn(0L, maxDelayMillis)
    }

    private companion object {
        /** 防止倍数极大时幂运算失控的无意义上限。 */
        const val MAX_EXPONENT = 64
    }
}
