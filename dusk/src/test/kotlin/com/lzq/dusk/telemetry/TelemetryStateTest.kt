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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        state: TelemetryState = TelemetryState(clock = { 1_234L }, jankEngineFactory = { engine }),
    ): Pair<TelemetryState, DuskTelemetry> {
        state.install(
            application = application,
            config = config,
            currentActivity = { currentActivity },
            isForeground = { currentActivity != null },
        )
        return state to DuskTelemetry(state)
    }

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
