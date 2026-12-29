/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:35
 * @version 2.0.0
 * @description: 日志插件测试
 *
 * 覆盖级别过滤、自定义出口、默认不落盘、显式开启落盘与回滚静默。
 */
package com.lzq.dusk.core.plugin.builtin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.support.TestPluginContext
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LoggingPluginTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var application: Application
    private lateinit var container: DuskContainer

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        container = DuskContainer()
        DuskContainer.replaceForTesting(container)
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun levelFilteringAndCustomSinkWork() {
        val received = mutableListOf<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            minLevel = LogLevel.INFO
            sink { level, _, message, _ -> received += "${level.name}:$message" }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.d("调试")
        DuskLog.i("信息")
        DuskLog.e("错误")
        drainLogs()

        assertEquals(listOf("INFO:信息", "ERROR:错误"), received)
    }

    @Test
    fun enabledFollowsCoreDebugByDefault() {
        container.isDebug = true
        LoggingPlugin.install(TestPluginContext(application, container), LoggingConfig().apply { consoleEnabled = false })

        assertTrue(DuskLog.isEnabled)

        val disabledContainer = DuskContainer()
        DuskContainer.replaceForTesting(disabledContainer)
        disabledContainer.isDebug = false
        LoggingPlugin.install(TestPluginContext(application, disabledContainer), LoggingConfig())
        assertFalse(DuskLog.isEnabled)
    }

    @Test
    fun defaultConfigurationNeverWritesToDisk() {
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            file { directory = tempFolder.root }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.e("默认不落盘")
        drainLogs()

        assertTrue(tempFolder.root.listFiles().orEmpty().none { it.isFile })
    }

    @Test
    fun fileSinkWritesOnlyWhenExplicitlyEnabled() {
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            file {
                enabled = true
                directory = tempFolder.root
                minLevel = LogLevel.ERROR
                prefix = "dusk"
            }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.w("低于文件级别")
        DuskLog.e("需要落盘")
        drainLogs()

        val files = tempFolder.root.listFiles().orEmpty().filter { it.isFile }
        assertEquals(1, files.size)
        val text = files.first().readText()
        assertTrue(text.contains("需要落盘"))
        assertFalse(text.contains("低于文件级别"))
    }

    @Test
    fun rollbackRestoresSilentLogging() {
        val context = TestPluginContext(application, container)
        val received = mutableListOf<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ -> received += message }
        }

        LoggingPlugin.install(context, config)
        val state = requireNotNull(container.logState)
        DuskLog.e("安装后可见")
        context.rollbacks.forEach { it() }
        DuskLog.e("回滚后不可见")
        runBlocking { state.awaitClosed() }

        assertFalse(DuskLog.isEnabled)
        assertEquals(listOf("安装后可见"), received)
    }

    @Test
    fun slowSinkDoesNotBlockCallerAndRunsOnAnotherThread() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val sinkThread = AtomicReference<Thread?>()
        val caller = Thread.currentThread()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, _, _ ->
                sinkThread.set(Thread.currentThread())
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
                finished.countDown()
            }
        }
        LoggingPlugin.install(TestPluginContext(application, container), config)
        val state = requireNotNull(container.logState)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val call = executor.submit { DuskLog.i("慢出口") }

            assertTrue("慢出口必须已经开始执行", entered.await(5, TimeUnit.SECONDS))
            call.get(1, TimeUnit.SECONDS)
            assertNotSame("日志出口必须在调用线程之外执行", caller, sinkThread.get())
        } finally {
            release.countDown()
            assertTrue("慢出口必须可以正常结束", finished.await(5, TimeUnit.SECONDS))
            state.close()
            runBlocking { state.awaitClosed() }
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test
    fun sinkDeliveriesStayOrdered() {
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(100)
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ ->
                received += message
                done.countDown()
            }
        }
        LoggingPlugin.install(TestPluginContext(application, container), config)

        repeat(100) { DuskLog.i(it.toString()) }

        assertTrue("所有日志都必须在限定时间内派发", done.await(5, TimeUnit.SECONDS))
        drainLogs()
        assertEquals((0 until 100).map(Int::toString), received)
    }

    @Test
    fun failingSinkDoesNotBreakLaterSinksOrEvents() {
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(4)
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, _, _ -> throw IllegalStateException("出口失败") }
            sink { _, _, message, _ ->
                received += message
                done.countDown()
            }
        }
        LoggingPlugin.install(TestPluginContext(application, container), config)

        repeat(4) { DuskLog.i("消息$it") }

        assertTrue("前一个出口抛错后仍须继续派发", done.await(5, TimeUnit.SECONDS))
        drainLogs()
        assertEquals((0 until 4).map { "消息$it" }, received)
    }

    @Test
    fun rollbackDrainsAcceptedLogsAndDropsLaterEvents() {
        val context = TestPluginContext(application, container)
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(8)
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

        repeat(8) { DuskLog.i("已接受$it") }
        context.rollbacks.forEach { it() }
        DuskLog.i("回滚之后")
        runBlocking { state.awaitClosed() }

        assertTrue("回滚必须排空已经接受的日志", done.await(5, TimeUnit.SECONDS))
        assertEquals((0 until 8).map { "已接受$it" }, received)
        assertFalse("回滚之后的日志不得再进入旧出口", "回滚之后" in received)
    }

    @Test
    fun fullQueueDropsNewestLogAndKeepsEarlierOrder() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val received = CopyOnWriteArrayList<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ ->
                received += message
                if (message == "第一条") {
                    entered.countDown()
                    release.await(5, TimeUnit.SECONDS)
                }
            }
        }
        val state = DuskLogState(config, enabled = true, dispatcher = Dispatchers.IO, queueCapacity = 1)
        try {
            state.dispatch(LogLevel.INFO, null, "第一条", null)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            state.dispatch(LogLevel.INFO, null, "第二条", null)
            state.dispatch(LogLevel.INFO, null, "第三条", null)
        } finally {
            release.countDown()
            state.close()
            runBlocking { state.awaitClosed() }
        }

        assertEquals(listOf("第一条", "第二条"), received)
    }

    @Test
    fun concurrentProducersAreSerializedBySink() {
        val received = CopyOnWriteArrayList<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val done = CountDownLatch(200)
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ ->
                val current = active.incrementAndGet()
                maxActive.accumulateAndGet(current, ::maxOf)
                Thread.yield()
                received += message
                active.decrementAndGet()
                done.countDown()
            }
        }
        LoggingPlugin.install(TestPluginContext(application, container), config)
        val executor = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        try {
            val producers = List(4) { worker ->
                executor.submit {
                    start.await(5, TimeUnit.SECONDS)
                    repeat(50) { DuskLog.i("$worker-$it") }
                }
            }
            start.countDown()
            assertTrue("并发日志必须在限定时间内全部派发", done.await(5, TimeUnit.SECONDS))
            producers.forEach { it.get(5, TimeUnit.SECONDS) }
        } finally {
            drainLogs()
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }

        assertEquals("日志出口不得被并发调用", 1, maxActive.get())
        assertEquals(200, received.size)
        for (worker in 0 until 4) {
            val owned = received.filter { it.startsWith("$worker-") }.map { it.substringAfter('-').toInt() }
            assertEquals((0 until 50).toList(), owned)
        }
    }

    private fun drainLogs() {
        val state = container.logState ?: return
        state.close()
        runBlocking { state.awaitClosed() }
    }
}
