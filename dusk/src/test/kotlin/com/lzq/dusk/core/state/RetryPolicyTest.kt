/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:05
 * @version 2.1.0
 * @description: 指数退避重试策略测试
 *
 * 覆盖尝试次数、指数退避与上界、抖动区间、不可重试异常、最后一次失败原样抛出与取消穿透；
 * 所有等待均走协程虚拟时间，不引入真实睡眠。
 */
package com.lzq.dusk.core.state

import com.lzq.dusk.core.state.RetryPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RetryPolicyTest {

    @Test
    fun constructorRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(maxAttempts = 0) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(initialDelayMillis = -1L) }
        assertThrows(IllegalArgumentException::class.java) {
            RetryPolicy(initialDelayMillis = 1_000L, maxDelayMillis = 500L)
        }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(multiplier = 0.5) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(multiplier = Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(jitterRatio = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(jitterRatio = 1.1) }
    }

    @Test
    fun firstSuccessReturnsWithoutRetry() = runTest {
        val attempts = mutableListOf<Int>()
        val policy = RetryPolicy(maxAttempts = 3, jitterRatio = 0.0)

        val result = policy.execute { attempt ->
            attempts += attempt
            "成功"
        }

        assertEquals("应只执行一次", listOf(1), attempts)
        assertEquals("应返回首次结果", "成功", result)
        assertEquals("成功时不应产生等待", 0L, testScheduler.currentTime)
    }

    @Test
    fun retriesWithExponentialBackoffUntilSuccess() = runTest {
        val attempts = mutableListOf<Int>()
        var failures = 0
        val policy = RetryPolicy(
            maxAttempts = 4,
            initialDelayMillis = 100L,
            maxDelayMillis = 1_000L,
            multiplier = 2.0,
            jitterRatio = 0.0,
        )
        val start = testScheduler.currentTime

        val result = policy.execute { attempt ->
            attempts += attempt
            failures++
            if (failures < 3) throw IOException("第 $failures 次失败")
            "成功"
        }

        assertEquals("尝试序号应连续", listOf(1, 2, 3), attempts)
        assertEquals("应返回最终成功值", "成功", result)
        assertEquals("退避应为 100 + 200 毫秒", 300L, testScheduler.currentTime - start)
    }

    @Test
    fun delayNeverExceedsConfiguredMaximum() = runTest {
        var calls = 0
        val policy = RetryPolicy(
            maxAttempts = 4,
            initialDelayMillis = 1_000L,
            maxDelayMillis = 1_500L,
            multiplier = 10.0,
            jitterRatio = 0.0,
        )
        val start = testScheduler.currentTime

        val thrown = capture {
            policy.execute {
                calls++
                throw IOException("始终失败")
            }
        }

        assertTrue("应按最大次数耗尽后失败", thrown is IOException)
        assertEquals("应尝试最大次数", 4, calls)
        assertEquals("首次 1000 毫秒、其后两次封顶 1500 毫秒", 4_000L, testScheduler.currentTime - start)
    }

    @Test
    fun lastFailureIsRethrownVerbatim() = runTest {
        val errors = mutableListOf<IOException>()
        var calls = 0
        val policy = RetryPolicy(
            maxAttempts = 3,
            initialDelayMillis = 0L,
            multiplier = 2.0,
            jitterRatio = 0.0,
        )

        val thrown = capture {
            policy.execute {
                calls++
                val error = IOException("第 $calls 次失败")
                errors += error
                throw error
            }
        }

        assertEquals("应尝试 3 次", 3, calls)
        assertSame("最后一次失败应原样抛出", errors.last(), thrown)
    }

    @Test
    fun singleAttemptPolicyDoesNotRetry() = runTest {
        var calls = 0
        val policy = RetryPolicy(maxAttempts = 1, initialDelayMillis = 0L, jitterRatio = 0.0)

        val thrown = capture {
            policy.execute {
                calls++
                throw IOException("只允许一次")
            }
        }

        assertTrue("应抛出原始异常", thrown is IOException)
        assertEquals("最大次数为 1 时不得重试", 1, calls)
    }

    @Test
    fun nonRetryableErrorIsThrownImmediately() = runTest {
        var calls = 0
        val error = IllegalArgumentException("参数错误")
        val policy = RetryPolicy(
            maxAttempts = 3,
            initialDelayMillis = 0L,
            jitterRatio = 0.0,
            isRetryable = { it is IOException },
        )

        val thrown = capture {
            policy.execute {
                calls++
                throw error
            }
        }

        assertSame("不可重试异常应原样抛出", error, thrown)
        assertEquals("不可重试异常只尝试一次", 1, calls)
    }

    @Test
    fun jitterStaysWithinConfiguredRatio() = runTest {
        repeat(20) { round ->
            val policy = RetryPolicy(
                maxAttempts = 2,
                initialDelayMillis = 1_000L,
                maxDelayMillis = 30_000L,
                multiplier = 2.0,
                jitterRatio = 0.5,
            )
            val start = testScheduler.currentTime
            var calls = 0

            val thrown = capture {
                policy.execute {
                    calls++
                    throw IOException("抖动")
                }
            }

            val waited = testScheduler.currentTime - start
            assertTrue("第 $round 轮应失败", thrown is IOException)
            assertEquals("第 $round 轮只应重试一次", 2, calls)
            assertTrue("第 $round 轮等待 $waited 毫秒应落在 500..1500", waited in 500L..1_500L)
        }
    }

    @Test
    fun cancellationIsNeverRetried() = runTest {
        var calls = 0
        val policy = RetryPolicy(maxAttempts = 3, initialDelayMillis = 0L, jitterRatio = 0.0)

        val thrown = capture {
            policy.execute {
                calls++
                throw CancellationException("取消")
            }
        }

        assertTrue("取消异常应立即穿透", thrown is CancellationException)
        assertEquals("取消不应参与重试", 1, calls)
    }

    private suspend fun capture(block: suspend () -> Unit): Throwable? = try {
        block()
        null
    } catch (error: Throwable) {
        error
    }
}
