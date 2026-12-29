/**
 * @projectName com.lzq.dusk.core.plugin.builtin
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:30
 * @version 2.11.5
 * @description: 日志与遥测异步串行派发、排空、关闭及异常隔离并发测试
 */
package com.lzq.dusk.core.plugin.builtin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.support.TestPluginContext
import com.lzq.dusk.support.runConcurrently
import com.lzq.dusk.telemetry.DuskTelemetry
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryState
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskObservabilityConcurrencyTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun loggingStateConcurrentDispatchDrainsSeriallyAndIsolatesSinkFailures() {
        val threads = 8
        val perThread = 100
        val received = CopyOnWriteArrayList<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val failedSinkCalls = AtomicInteger()
        val done = CountDownLatch(threads * perThread)
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, _, _ ->
                failedSinkCalls.incrementAndGet()
                throw IllegalStateException("日志出口失败")
            }
            sink { _, _, message, _ ->
                val now = active.incrementAndGet()
                maxActive.accumulateAndGet(now, ::maxOf)
                received += message
                active.decrementAndGet()
                done.countDown()
            }
        }
        val state = DuskLogState(
            config = config,
            enabled = true,
            dispatcher = Dispatchers.Default,
            queueCapacity = threads * perThread,
        )
        try {
            runConcurrently(threads, timeoutSeconds = 15) { thread ->
                repeat(perThread) { index ->
                    state.dispatch(LogLevel.INFO, "T$thread", "$thread-$index", null)
                }
            }
            state.close()
            runBlocking { withTimeout(10_000) { state.awaitClosed() } }

            assertTrue("所有已接受日志都应排空", done.await(1, TimeUnit.SECONDS))
            assertEquals(threads * perThread, received.size)
            assertEquals(threads * perThread, failedSinkCalls.get())
            assertEquals("日志出口不得被并发调用", 1, maxActive.get())
            for (thread in 0 until threads) {
                val owned = received.filter { it.startsWith("$thread-") }.map { it.substringAfter('-').toInt() }
                assertEquals((0 until perThread).toList(), owned)
            }

            state.dispatch(LogLevel.INFO, "T", "closed", null)
            assertEquals("关闭后不得再接受日志", threads * perThread, received.size)
        } finally {
            state.close()
            runBlocking { withTimeout(5_000) { state.awaitClosed() } }
        }
    }

    @Test
    fun loggingPluginRollbackDrainsAcceptedLogsAndRejectsLateLogs() {
        val container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        val context = TestPluginContext(application, container)
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(4 * 50)
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ ->
                received += message
                done.countDown()
            }
        }
        LoggingPlugin.install(context, config)
        val state = requireNotNull(container.logState)

        runConcurrently(4, timeoutSeconds = 15) { thread ->
            repeat(50) { index -> DuskLog.i("$thread-$index") }
        }
        context.rollbacks.forEach { it() }
        DuskLog.i("late")
        runBlocking { withTimeout(10_000) { state.awaitClosed() } }

        assertTrue("回滚必须排空已接受日志", done.await(1, TimeUnit.SECONDS))
        assertEquals(200, received.size)
        assertFalse("回滚后的日志不得进入旧队列", "late" in received)
    }

    @Test
    fun telemetryStateConcurrentTrackSerializesSinksAndIsolatesFailures() {
        val threads = 8
        val perThread = 50
        val received = CopyOnWriteArrayList<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val failedSinkCalls = AtomicInteger()
        val done = CountDownLatch(threads * perThread)
        val state = TelemetryState(
            clock = { 1_234L },
            jankEngineFactory = { throw AssertionError("未启用 JankStats 时不得创建引擎") },
            dispatcher = Dispatchers.Default,
            queueCapacity = threads * perThread,
        )
        val config = TelemetryConfig().apply {
            consent = true
            jankStatsEnabled = false
            sinks.add(
                DuskAnalyticsSink {
                    failedSinkCalls.incrementAndGet()
                    throw IllegalStateException("遥测出口失败")
                },
            )
            sinks.add(
                DuskAnalyticsSink { event ->
                    val now = active.incrementAndGet()
                    maxActive.accumulateAndGet(now, ::maxOf)
                    received += event.name
                    active.decrementAndGet()
                    done.countDown()
                },
            )
        }
        state.install(
            application = application,
            config = config,
            currentActivity = { null },
            isForeground = { false },
        )
        val telemetry = DuskTelemetry(state)
        try {
            runConcurrently(threads, timeoutSeconds = 15) { thread ->
                repeat(perThread) { index -> telemetry.track("$thread-$index") }
            }

            assertTrue("并发遥测事件必须在限定时间内派发", done.await(5, TimeUnit.SECONDS))
            runBlocking { withTimeout(10_000) { state.awaitIdle() } }

            assertEquals(threads * perThread, received.size)
            assertEquals(threads * perThread, failedSinkCalls.get())
            assertEquals("遥测出口不得被并发调用", 1, maxActive.get())
            for (thread in 0 until threads) {
                val owned = received.filter { it.startsWith("$thread-") }.map { it.substringAfter('-').toInt() }
                assertEquals((0 until perThread).toList(), owned)
            }
        } finally {
            state.reset()
        }
    }

    @Test
    fun telemetryResetDropsQueuedAndLateCallbacks() {
        val entered = CountDownLatch(1)
        val slowExited = CountDownLatch(1)
        val release = CountDownLatch(1)
        val observed = CopyOnWriteArrayList<String>()
        val state = TelemetryState(
            clock = { 1L },
            jankEngineFactory = { throw AssertionError("未启用 JankStats 时不得创建引擎") },
            dispatcher = Dispatchers.Default,
        )
        val config = TelemetryConfig().apply {
            consent = true
            jankStatsEnabled = false
            sinks.add(
                DuskAnalyticsSink {
                    try {
                        entered.countDown()
                        release.await(5, TimeUnit.SECONDS)
                    } finally {
                        slowExited.countDown()
                    }
                },
            )
            sinks.add(DuskAnalyticsSink { event -> observed += event.name })
        }
        state.install(
            application = application,
            config = config,
            currentActivity = { null },
            isForeground = { false },
        )
        val telemetry = DuskTelemetry(state)
        try {
            telemetry.track("first")
            assertTrue("慢出口应进入执行", entered.await(5, TimeUnit.SECONDS))
            telemetry.track("queued")

            state.reset()
            release.countDown()
            assertTrue("旧慢出口必须能够收尾", slowExited.await(5, TimeUnit.SECONDS))
            runBlocking { withTimeout(5_000) { state.awaitIdle() } }

            assertTrue("重置必须丢弃已排队和未派发事件", observed.isEmpty())
            telemetry.track("after-reset")
            assertTrue("重置后不得再接受事件", observed.isEmpty())
        } finally {
            release.countDown()
            state.reset()
        }
    }
}
