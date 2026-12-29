/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点门控、TTFD、崩溃与 Jank 挂载条件测试
 */
package com.lzq.dusk.telemetry

import android.app.Activity
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.jank.DuskJankEngine
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryState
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelemetryStateTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val events = mutableListOf<DuskTelemetryEvent>()
    private val sink = DuskAnalyticsSink { events += it }
    private var currentActivity: Activity? = null
    private val engine = RecordingJankEngine()

    private fun install(
        config: TelemetryConfig = TelemetryConfig().apply { jankStatsEnabled = false },
        state: TelemetryState = TelemetryState(
            clock = { 1_234L },
            jankEngineFactory = { engine },
            dispatcher = Dispatchers.Unconfined,
        ),
    ): Pair<TelemetryState, DuskTelemetry> {
        state.install(
            application = application,
            config = config,
            currentActivity = { currentActivity },
            isForeground = { currentActivity != null },
        )
        return state to DuskTelemetry(state)
    }

    private fun asyncState(): TelemetryState = TelemetryState(
        clock = { 1_234L },
        jankEngineFactory = { engine },
        dispatcher = Dispatchers.IO,
    )

    @After
    fun tearDown() {
        currentActivity = null
    }

    @Test
    fun beforeInstallEverythingIsDroppedWithoutThrowing() {
        val state = TelemetryState(clock = { 1_234L }, jankEngineFactory = { engine })
        val telemetry = DuskTelemetry(state)
        telemetry.addSink(sink)

        telemetry.track("before")
        telemetry.screen("home")
        telemetry.reportCrash(RuntimeException("boom"))
        telemetry.reportFullyDrawn()
        telemetry.setConsent(true)
        telemetry.track("still-before")

        assertTrue("未安装前不得送达任何事件", events.isEmpty())
        assertEquals(0, engine.started)
    }

    @Test
    fun consentBlocksEventsAndDoesNotBackfill() {
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = false
                jankStatsEnabled = false
                sinks.add(sink)
            },
        )

        telemetry.track("before-consent")
        assertTrue(events.isEmpty())
        assertFalse(telemetry.consent.value)

        telemetry.setConsent(true)
        telemetry.track("after-consent")

        assertEquals(listOf("after-consent"), events.map { it.name })
        assertEquals(1_234L, events.single().atMillis)
        assertTrue(telemetry.consent.value)
    }

    @Test
    fun revokingConsentStopsDelivery() {
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(sink)
            },
        )

        telemetry.track("first")
        telemetry.setConsent(false)
        telemetry.track("second")

        assertEquals(listOf("first"), events.map { it.name })
    }

    @Test
    fun screenUsesUnifiedPrefixAndKeepsProperties() {
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(sink)
            },
        )

        telemetry.screen("home", mapOf("tab" to "articles"))

        val event = events.single()
        assertEquals("dusk.screen.home", event.name)
        assertEquals(mapOf("tab" to "articles"), event.properties)
        assertTrue(event.common.isEmpty())
    }

    @Test
    fun sinksCanBeAddedAndRemovedAtRuntime() {
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
            },
        )
        val second = mutableListOf<DuskTelemetryEvent>()
        val other = DuskAnalyticsSink { second += it }

        telemetry.addSink(sink)
        telemetry.track("one")
        telemetry.addSink(other)
        telemetry.track("two")
        telemetry.removeSink(sink)
        telemetry.track("three")

        assertEquals(listOf("one", "two"), events.map { it.name })
        assertEquals(listOf("two", "three"), second.map { it.name })
    }

    @Test
    fun disabledConfigMakesFacadeInert() {
        val reporter = RecordingReporter()
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                enabled = false
                consent = true
                jankStatsEnabled = true
                crashReporter = reporter
                sinks.add(sink)
            },
        )
        currentActivity = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()

        telemetry.track("ignored")
        telemetry.reportFullyDrawn()
        telemetry.reportCrash(RuntimeException("ignored"))

        assertTrue(events.isEmpty())
        assertEquals(0, reporter.calls)
        assertEquals(0, engine.started)
    }

    @Test
    fun fullyDrawnIsIdempotentPerActivityInstance() {
        val (_, telemetry) = install(TelemetryConfig().apply { consent = true; jankStatsEnabled = false })
        val first = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()
        currentActivity = first

        telemetry.reportFullyDrawn()
        telemetry.reportFullyDrawn()
        assertEquals(1, first.fullyDrawnCalls)

        val second = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()
        currentActivity = second
        telemetry.reportFullyDrawn()
        telemetry.reportFullyDrawn()

        assertEquals(1, first.fullyDrawnCalls)
        assertEquals(1, second.fullyDrawnCalls)
    }

    @Test
    fun crashIsForwardedWithContextAndReporterFailureIsSwallowed() {
        val reporter = RecordingReporter()
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                crashReporter = reporter
            },
        )
        val error = IllegalStateException("crash")

        telemetry.reportCrash(error, mapOf("screen" to "home"))

        assertEquals(1, reporter.calls)
        assertEquals(error, reporter.throwable)
        assertEquals(mapOf("screen" to "home"), reporter.context)

        val failing = object : DuskCrashReporter {
            override fun report(throwable: Throwable, context: Map<String, String>) {
                throw IllegalStateException("reporter failed")
            }
        }
        val (_, second) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                crashReporter = failing
            },
        )
        second.reportCrash(RuntimeException("still safe"))
    }

    @Test
    fun crashIsBlockedUntilConsentAndAfterRevocation() {
        val reporter = RecordingReporter()
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = false
                jankStatsEnabled = false
                crashReporter = reporter
            },
        )

        telemetry.reportCrash(IllegalStateException("before-consent"), mapOf("screen" to "home"))
        assertEquals("未同意时不得转交崩溃", 0, reporter.calls)

        telemetry.setConsent(true)
        telemetry.reportCrash(IllegalStateException("after-consent"), mapOf("screen" to "detail"))
        assertEquals(1, reporter.calls)
        assertEquals(mapOf("screen" to "detail"), reporter.context)

        telemetry.setConsent(false)
        telemetry.reportCrash(IllegalStateException("after-revoke"))
        assertEquals("撤销同意后不得继续转交崩溃", 1, reporter.calls)
    }

    @Test
    fun crashWithoutReporterIsNoOp() {
        val (_, telemetry) = install(TelemetryConfig().apply { consent = true; jankStatsEnabled = false })

        telemetry.reportCrash(RuntimeException("no reporter"))
    }

    @Test
    fun jankAttachesOnlyWhenConsentEnabledAndForeground() {
        val config = TelemetryConfig().apply {
            consent = false
            jankStatsEnabled = true
            sinks.add(sink)
        }
        val (state, telemetry) = install(config)
        currentActivity = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()

        assertEquals("未同意时不得挂载", 0, engine.started)
        telemetry.setConsent(true)
        assertEquals("同意后必须挂载", 1, engine.started)
        assertEquals(0, engine.stopped)

        engine.listener?.invoke(16_000_000L, true)
        assertEquals("dusk.jank", events.single().name)
        assertEquals("16.00", events.single().properties["frameDurationMs"])
        assertEquals("true", events.single().properties["isJank"])

        telemetry.setConsent(false)
        assertEquals("撤销同意必须卸载", 1, engine.stopped)
        engine.listener?.invoke(20_000_000L, true)
        assertEquals("撤销后不得再上报掉帧", 1, events.size)
        state.reset()
    }

    @Test
    fun jankFramesRespectConsentAcrossAlertThreshold() {
        val config = TelemetryConfig().apply {
            slowFrameMillis = 50
            sinks.add(sink)
        }
        val (state, telemetry) = install(config)
        currentActivity = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()
        telemetry.setConsent(true)
        engine.listener!!.invoke(49_999_999, true)
        engine.listener!!.invoke(50_000_000, true)
        telemetry.setConsent(false)
        engine.listener!!.invoke(100_000_000, true)
        assertEquals(listOf("dusk.jank", "dusk.jank"), events.filter { it.name == "dusk.jank" }.map { it.name })
        state.reset()
    }

    @Test
    fun jankStaysDetachedWhenConfigDisablesIt() {
        val (_, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
            },
        )
        currentActivity = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()

        telemetry.setConsent(true)
        assertEquals(0, engine.started)
    }

    @Test
    fun slowSinkDoesNotBlockCallerAndRunsOnAnotherThread() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val sinkThread = AtomicReference<Thread?>()
        val caller = Thread.currentThread()
        val slowSink = DuskAnalyticsSink { _ ->
            sinkThread.set(Thread.currentThread())
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
            finished.countDown()
        }
        val (state, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(slowSink)
            },
            state = asyncState(),
        )
        val executor = Executors.newSingleThreadExecutor()
        try {
            val call = executor.submit { telemetry.track("慢出口") }

            assertTrue("慢出口必须已经开始执行", entered.await(5, TimeUnit.SECONDS))
            call.get(1, TimeUnit.SECONDS)
            assertNotSame("埋点出口必须在调用线程之外执行", caller, sinkThread.get())
        } finally {
            release.countDown()
            assertTrue("慢出口必须可以正常结束", finished.await(5, TimeUnit.SECONDS))
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
            state.reset()
        }
    }

    @Test
    fun eventDeliveriesStayOrdered() {
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(50)
        val orderedSink = DuskAnalyticsSink { event ->
            received += event.name
            done.countDown()
        }
        val (state, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(orderedSink)
            },
            state = asyncState(),
        )
        try {
            repeat(50) { telemetry.track("event-$it") }

            assertTrue("所有事件都必须在限定时间内派发", done.await(5, TimeUnit.SECONDS))
            assertEquals((0 until 50).map { "event-$it" }, received)
        } finally {
            state.reset()
        }
    }

    @Test
    fun failingSinkDoesNotBreakLaterSinksOrEvents() {
        val received = CopyOnWriteArrayList<String>()
        val done = CountDownLatch(4)
        val failingSink = DuskAnalyticsSink { _ -> throw IllegalStateException("出口失败") }
        val healthySink = DuskAnalyticsSink { event ->
            received += event.name
            done.countDown()
        }
        val (state, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(failingSink)
                sinks.add(healthySink)
            },
            state = asyncState(),
        )
        try {
            repeat(4) { telemetry.track("event-$it") }

            assertTrue("前一个出口抛错后仍须继续派发", done.await(5, TimeUnit.SECONDS))
            assertEquals((0 until 4).map { "event-$it" }, received)
        } finally {
            state.reset()
        }
    }

    @Test
    fun revokingConsentDropsQueuedAndNotYetDispatchedEventsEvenAfterRegrant() {
        val firstEntered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val observed = CopyOnWriteArrayList<String>()
        val afterObserved = CountDownLatch(1)
        val slowSink = DuskAnalyticsSink { _ ->
            firstEntered.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
        val observer = DuskAnalyticsSink { event ->
            observed += event.name
            if (event.name == "after") afterObserved.countDown()
        }
        val (state, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(slowSink)
                sinks.add(observer)
            },
            state = asyncState(),
        )
        val executor = Executors.newFixedThreadPool(3)
        try {
            val first = executor.submit { telemetry.track("first") }
            assertTrue("首条事件应阻塞在慢出口", firstEntered.await(5, TimeUnit.SECONDS))
            val queued = executor.submit { telemetry.track("queued") }
            val _ = runCatching { queued.get(200, TimeUnit.MILLISECONDS) }

            telemetry.setConsent(false)
            telemetry.setConsent(true)
            val after = executor.submit { telemetry.track("after") }

            release.countDown()
            first.get(5, TimeUnit.SECONDS)
            queued.get(5, TimeUnit.SECONDS)
            after.get(5, TimeUnit.SECONDS)
            assertTrue("重新同意后的新事件必须送达", afterObserved.await(5, TimeUnit.SECONDS))
            assertEquals("撤销同意必须丢弃排队和未开始的事件", listOf("after"), observed)
        } finally {
            release.countDown()
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
            state.reset()
        }
    }

    @Test
    fun resetDropsPendingEventsAndLateCallbacksStayOutOfNewInstallation() {
        val firstEntered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val slowExited = CountDownLatch(1)
        val oldObserved = CopyOnWriteArrayList<String>()
        val newObserved = CopyOnWriteArrayList<String>()
        val newDone = CountDownLatch(1)
        val oldSink = DuskAnalyticsSink { _ ->
            firstEntered.countDown()
            release.await(5, TimeUnit.SECONDS)
            slowExited.countDown()
        }
        val oldObserver = DuskAnalyticsSink { event -> oldObserved += event.name }
        val state = asyncState()
        state.install(
            application = application,
            config = TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(oldSink)
                sinks.add(oldObserver)
            },
            currentActivity = { currentActivity },
            isForeground = { currentActivity != null },
        )
        val telemetry = DuskTelemetry(state)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit { telemetry.track("first") }
            assertTrue("首条事件应阻塞在慢出口", firstEntered.await(5, TimeUnit.SECONDS))
            val queued = executor.submit { telemetry.track("queued") }
            val _ = runCatching { queued.get(200, TimeUnit.MILLISECONDS) }

            state.reset()
            state.install(
                application = application,
                config = TelemetryConfig().apply {
                    consent = true
                    jankStatsEnabled = false
                    sinks.add(DuskAnalyticsSink { event ->
                        newObserved += event.name
                        newDone.countDown()
                    })
                },
                currentActivity = { currentActivity },
                isForeground = { currentActivity != null },
            )
            release.countDown()
            first.get(5, TimeUnit.SECONDS)
            queued.get(5, TimeUnit.SECONDS)
            assertTrue("旧出口必须可以正常结束", slowExited.await(5, TimeUnit.SECONDS))
            telemetry.track("new")
            assertTrue("新安装必须收到新事件", newDone.await(5, TimeUnit.SECONDS))
            runBlocking { state.awaitIdle() }

            assertTrue("重置必须丢弃旧队列并忽略迟到回调", oldObserved.isEmpty())
            assertEquals(listOf("new"), newObserved)
        } finally {
            release.countDown()
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
            state.reset()
        }
    }

    @Test
    fun concurrentProducersStayOrderedPerThreadAndSerializeSink() {
        val received = CopyOnWriteArrayList<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val done = CountDownLatch(200)
        val sink = DuskAnalyticsSink { event ->
            val current = active.incrementAndGet()
            maxActive.accumulateAndGet(current, ::maxOf)
            Thread.yield()
            received += event.name
            active.decrementAndGet()
            done.countDown()
        }
        val (state, telemetry) = install(
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(sink)
            },
            state = asyncState(),
        )
        val executor = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        try {
            val producers = List(4) { worker ->
                executor.submit {
                    start.await(5, TimeUnit.SECONDS)
                    repeat(50) { telemetry.track("$worker-$it") }
                }
            }
            start.countDown()
            assertTrue("并发事件必须在限定时间内全部派发", done.await(5, TimeUnit.SECONDS))
            producers.forEach { it.get(5, TimeUnit.SECONDS) }
            runBlocking { state.awaitIdle() }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
            state.reset()
        }

        assertEquals("遥测出口不得被并发调用", 1, maxActive.get())
        assertEquals(200, received.size)
        for (worker in 0 until 4) {
            val owned = received.filter { it.startsWith("$worker-") }.map { it.substringAfter('-').toInt() }
            assertEquals((0 until 50).toList(), owned)
        }
    }

    private class ProbeActivity : Activity() {
        var fullyDrawnCalls = 0

        override fun reportFullyDrawn() {
            fullyDrawnCalls++
        }
    }

    private class RecordingReporter : DuskCrashReporter {
        var calls = 0
        var throwable: Throwable? = null
        var context: Map<String, String> = emptyMap()

        override fun report(throwable: Throwable, context: Map<String, String>) {
            calls++
            this.throwable = throwable
            this.context = context
        }
    }

    private class RecordingJankEngine : DuskJankEngine {
        var listener: ((Long, Boolean) -> Unit)? = null
        var started = 0
        var stopped = 0

        override fun start(onFrame: (frameDurationNanos: Long, isJank: Boolean) -> Unit) {
            listener = onFrame
            started++
        }

        override fun stop() {
            stopped++
        }
    }
}
