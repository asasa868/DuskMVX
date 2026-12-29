/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:19
 * @version 2.11.0
 * @description 性能窗口的时钟、容量、隐私与生命周期回归
 */
package com.lzq.dusk.debug.observe

import android.app.Activity
import android.app.Application
import android.view.Window
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.jank.DebugAlerts
import com.lzq.dusk.telemetry.jank.DebugPerformance
import com.lzq.dusk.telemetry.jank.DuskJankEngine
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryDebugStatus
import com.lzq.dusk.telemetry.plugin.TelemetryState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimePerformanceSourceTest {
    private var now = 0L
    private var enabled = true
    private var status = defaultStatus()
    private val sources = mutableListOf<RuntimePerformanceSource>()

    @Before
    fun prepare() {
        DebugPerformance.enable(false)
        DebugPerformance.consent(false)
        DebugPerformance.enable(true)
        DebugPerformance.consent(true)
    }

    @After
    fun reset() {
        sources.forEach { it.close() }
        DebugPerformance.enable(false)
        DebugPerformance.consent(false)
    }

    @Test
    fun publicationWaitsHalfSecondAndDoesNotFollowFrameRate() {
        val source = source()
        val initial = source.snapshot()
        repeat(59) {
            now = (it + 1) * 8L
            frame(1.0)
            assertSame(initial, source.snapshot())
        }
        now = 499
        assertSame(initial, source.snapshot())
        now = 500
        val published = source.snapshot()
        assertNotSame(initial, published)
        assertEquals(59L, published.frames)
        now = 999
        frame(2.0)
        assertSame(published, source.snapshot())
        now = 1000
        assertEquals(60L, source.snapshot().frames)
    }

    @Test
    fun structurallyEqualSnapshotsKeepThePublishedReference() {
        val source = source()
        now = 60_000
        val stable = source.snapshot()
        assertEquals(120, stable.buckets.size)
        now = 60_500
        val next = source.snapshot()
        assertNotSame(stable, next)
        assertSame(next, source.snapshot())
        source.pause()
        val paused = source.snapshot()
        now = 90_000
        assertSame(paused, source.snapshot())
    }

    @Test
    fun activeWindowWithoutFramesHasZeroFpsAfterElapsedTime() {
        val source = source()
        assertNull(source.snapshot().fps)
        now = 500
        val snapshot = source.snapshot()
        assertTrue(snapshot.available)
        assertTrue(snapshot.active)
        assertEquals(0.0, snapshot.fps!!, 0.0)
        assertEquals(500L, snapshot.windowMillis)
        assertNull(snapshot.buckets.single().averageFrameMillis)
        assertNull(snapshot.buckets.single().maxFrameMillis)
        assertEquals(0.0, snapshot.buckets.single().fps!!, 0.0)
    }

    @Test
    fun fpsUsesWallClockForSixtyNinetyAndOneHundredTwentyHertz() {
        listOf(60, 90, 120).forEach { frequency ->
            now = 0
            val source = source()
            repeat(frequency) { index ->
                now = index * 1000L / frequency
                frame(1.0, index % 2 == 0)
            }
            now = 1000
            val snapshot = source.snapshot()
            assertEquals(frequency.toLong(), snapshot.frames)
            assertEquals((frequency / 2).toLong(), snapshot.jank)
            assertEquals(frequency.toDouble(), snapshot.fps!!, 0.001)
            assertEquals(frequency.toDouble(), snapshot.buckets.last().fps!!, 0.001)
            source.close()
        }
    }

    @Test
    fun bucketsKeepOnlyOneHundredTwentyHalfSeconds() {
        val source = source()
        repeat(130) { index ->
            now = index * 500L
            frame(index.toDouble(), true)
        }
        now = 65_000
        val snapshot = source.snapshot()
        assertEquals(120, snapshot.buckets.size)
        assertEquals(5000L, snapshot.buckets.first().startElapsedMillis)
        assertEquals(64_500L, snapshot.buckets.last().startElapsedMillis)
        assertTrue(snapshot.buckets.all { it.durationMillis == 500L })
        assertEquals(60_000L, snapshot.windowMillis)
        assertEquals(120L, snapshot.frames)
        assertEquals(120L, snapshot.jank)
        assertEquals(2.0, snapshot.fps!!, 0.0)
        now = 130_000
        val expired = source.snapshot()
        assertEquals(120, expired.buckets.size)
        assertEquals(0L, expired.frames)
        assertEquals(0.0, expired.fps!!, 0.0)
    }

    @Test
    fun frameBucketsKeepNumericMeanMaximumAndJank() {
        val source = source()
        frame(10.0)
        frame(30.0, true)
        now = 500
        val bucket = source.snapshot().buckets.single()
        assertEquals(2L, bucket.frames)
        assertEquals(1L, bucket.jank)
        assertEquals(20.0, bucket.averageFrameMillis!!, 0.0)
        assertEquals(30.0, bucket.maxFrameMillis!!, 0.0)
        assertEquals(4.0, bucket.fps!!, 0.0)
    }

    @Test
    fun malformedNegativeAndNonFiniteFramesAreDiscarded() {
        val source = source()
        listOf("NaN", "Infinity", "-Infinity", "-0.1", "broken").forEach { value ->
            event("dusk.jank", mapOf("frameDurationMs" to value, "isJank" to "true"))
        }
        event("dusk.jank", mapOf("frameDurationMs" to "10", "isJank" to "broken"))
        event("dusk.jank", emptyMap())
        now = 500
        assertEquals(0L, source.snapshot().frames)
        assertEquals(0L, DebugPerformance.state.value.frames)
        frame(0.0)
        now = 1000
        assertEquals(1L, source.snapshot().frames)
        assertEquals(0.0, DebugPerformance.state.value.lastFrameMillis!!, 0.0)
    }

    @Test
    fun veryLargeFiniteDurationsKeepFiniteMean() {
        val source = source()
        frame(Double.MAX_VALUE)
        frame(Double.MAX_VALUE)
        now = 500
        val bucket = source.snapshot().buckets.single()
        assertEquals(Double.MAX_VALUE, bucket.averageFrameMillis!!, 0.0)
        assertTrue(bucket.averageFrameMillis.isFinite())
    }

    @Test
    fun alertsKeepLastOneHundredWithSeparateLifetimeCounts() {
        val source = source()
        repeat(125) { index ->
            now = index.toLong()
            alert(if (index % 2 == 0) "dusk.frame.slow" else "dusk.main.stall", 75, 50)
        }
        now = 500
        val snapshot = source.snapshot()
        assertEquals(100, snapshot.alerts.size)
        assertEquals(25L, snapshot.alerts.first().atElapsedMillis)
        assertEquals(124L, snapshot.alerts.last().atElapsedMillis)
        assertEquals(63L, snapshot.slowFrameCount)
        assertEquals(62L, snapshot.mainStallCount)
        assertEquals(124L, snapshot.lastSlowFrameElapsedMillis)
        assertEquals(123L, snapshot.lastMainStallElapsedMillis)
        assertTrue(snapshot.alerts.all { it.durationMillis == 75L && it.thresholdMillis == 50L })
        assertEquals(PerformanceAlertKind.MAIN_STALL, snapshot.alerts.first().kind)
        assertEquals(PerformanceAlertKind.SLOW_FRAME, snapshot.alerts.last().kind)
        assertEquals(0L, snapshot.frames)
        now = 70_000
        assertEquals(100, source.snapshot().alerts.size)
    }

    @Test
    fun unknownBusinessPropertiesAndMalformedAlertsAreNotRetained() {
        val source = source()
        event("business.event", mapOf("password" to "private-value"))
        listOf("NaN", "-1", "Infinity", "x").forEach { value ->
            event("dusk.frame.slow", mapOf("durationMs" to value, "thresholdMs" to "1"))
        }
        alert("dusk.main.stall", 30, 50)
        alert("dusk.main.stall", 50, 0)
        event("dusk.frame.slow", mapOf("durationMs" to "50", "thresholdMs" to "50", "password" to "private-value"))
        now = 500
        val snapshot = source.snapshot()
        assertEquals(1, snapshot.alerts.size)
        assertEquals(1L, snapshot.slowFrameCount)
        assertEquals(0L, snapshot.mainStallCount)
        assertFalse(snapshot.toString().contains("private-value"))
    }

    @Test
    fun existingSlowFrameCallbackFeedsTheWindowWithoutAnotherMonitor() {
        val source = source()
        val alerts = DebugAlerts(0, 50) { name, fields -> event(name, fields) }
        alerts.frame(49_999_999)
        alerts.frame(50_000_000)
        now = 500
        val snapshot = source.snapshot()
        assertEquals(1L, snapshot.slowFrameCount)
        assertEquals(50L, snapshot.alerts.single().durationMillis)
        assertEquals(50L, snapshot.alerts.single().thresholdMillis)
        alerts.stop()
    }

    @Test
    fun consentRevocationClearsWindowImmediatelyAndRejectsLateCallbacks() {
        val source = source()
        frame(10.0)
        alert("dusk.frame.slow", 60, 50)
        now = 500
        assertEquals(1L, source.snapshot().frames)
        DebugPerformance.consent(false)
        status = status.copy(consent = false)
        frame(20.0)
        alert("dusk.main.stall", 100, 100)
        val revoked = source.snapshot()
        assertFalse(revoked.active)
        assertFalse(revoked.consented)
        assertTrue(revoked.buckets.isEmpty())
        assertTrue(revoked.alerts.isEmpty())
        assertEquals(0L, revoked.slowFrameCount)
        assertEquals(0L, DebugPerformance.state.value.frames)
        DebugPerformance.consent(true)
        status = status.copy(consent = true)
        now = 1000
        assertEquals(0L, source.snapshot().frames)
    }

    @Test
    fun revokeAndRestoreBetweenReadsCannotResurfaceThrottledData() {
        val source = source()
        frame(10.0)
        now = 500
        assertEquals(1L, source.snapshot().frames)
        DebugPerformance.consent(false)
        DebugPerformance.consent(true)
        now = 501
        val fresh = source.snapshot()
        assertEquals(0L, fresh.frames)
        assertTrue(fresh.alerts.isEmpty())
    }

    @Test
    fun disablingDebugClearsWindowAndRejectsCallbacks() {
        val source = source()
        frame(10.0)
        alert("dusk.frame.slow", 60, 50)
        now = 500
        source.snapshot()
        enabled = false
        DebugPerformance.enable(false)
        frame(30.0)
        val disabled = source.snapshot()
        assertFalse(disabled.available)
        assertFalse(disabled.active)
        assertTrue(disabled.alerts.isEmpty())
        assertTrue(disabled.buckets.isEmpty())
        enabled = true
        DebugPerformance.enable(true)
        assertEquals(0L, source.snapshot().frames)
    }

    @Test
    fun telemetryDisableAndFrameSwitchHaveExplicitInactiveState() {
        val source = source()
        frame(10.0)
        status = status.copy(enabled = false)
        val disabled = source.snapshot()
        assertFalse(disabled.available)
        assertFalse(disabled.active)
        assertTrue(disabled.buckets.isEmpty())
        status = status.copy(enabled = true, jankStatsEnabled = false)
        val noFrames = source.snapshot()
        assertTrue(noFrames.available)
        assertFalse(noFrames.active)
        assertNull(noFrames.fps)
    }

    @Test
    fun pauseAndCloseClearOnlyTheLocalWindow() {
        val source = source()
        frame(10.0)
        alert("dusk.frame.slow", 60, 50)
        now = 500
        assertEquals(1L, source.snapshot().frames)
        source.pause()
        frame(20.0)
        assertTrue(source.snapshot().buckets.isEmpty())
        assertTrue(source.snapshot().alerts.isEmpty())
        assertEquals(2L, DebugPerformance.state.value.frames)
        source.resume()
        frame(30.0)
        now = 1000
        assertEquals(1L, source.snapshot().frames)
        assertEquals(3L, DebugPerformance.state.value.frames)
        source.close()
        source.close()
        source.resume()
        frame(40.0)
        assertFalse(source.snapshot().active)
        assertTrue(source.snapshot().buckets.isEmpty())
        assertEquals(4L, DebugPerformance.state.value.frames)
    }

    @Test
    fun leavingOldPanelDoesNotEraseNewPanelsWindow() {
        val previous = source()
        frame(10.0)
        val current = source()
        previous.close()
        frame(20.0)
        now = 500
        assertEquals(1L, current.snapshot().frames)
        assertFalse(previous.snapshot().active)
    }

    @Test
    fun missingTelemetryDoesNotPretendToHaveZeroFps() {
        status = status.copy(installed = false, enabled = false, consent = false)
        val source = source()
        now = 500
        val snapshot = source.snapshot()
        assertFalse(snapshot.available)
        assertFalse(snapshot.consented)
        assertFalse(snapshot.active)
        assertNull(snapshot.fps)
        assertNull(snapshot.startupMillis)
        assertTrue(snapshot.buckets.isEmpty())
    }

    @Test
    fun disablingDebugDoesNotDisableConsentedBusinessTelemetry() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val state = TelemetryState()
        val events = mutableListOf<DuskTelemetryEvent>()
        try {
            state.install(application, TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                sinks.add(DuskAnalyticsSink { events.add(it) })
            }, { null }, { false })
            DebugPerformance.enable(false)
            state.track("business.event", mapOf("field" to "value"))
            runBlocking { state.awaitIdle() }
            assertEquals("business.event", events.single().name)
            assertTrue(state.debugStatus().consent)
            assertTrue(state.debugStatus().enabled)
            assertEquals(1, state.debugStatus().sinkCount)
            assertEquals(0L, DebugPerformance.state.value.frames)
        } finally {
            state.reset()
        }
    }

    @Test
    fun telemetryStatusReadsHaveNoEngineOrConsentSideEffectsAndResetClearsSamples() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        var starts = 0
        var stops = 0
        var listener: ((Long, Boolean) -> Unit)? = null
        val engine = object : DuskJankEngine {
            override fun start(onFrame: (Long, Boolean) -> Unit) {
                starts++
                listener = onFrame
            }
            override fun stop() { stops++ }
        }
        val state = TelemetryState(jankEngineFactory = { _: Window -> engine })
        val source = RuntimePerformanceSource(
            clock = { now }, telemetryStatus = state::debugStatus, debugEnabled = { true }, startupMillis = { null },
        ).also { sources.add(it) }
        try {
            assertFalse(state.debugStatus().installed)
            state.install(application, TelemetryConfig().apply { slowFrameMillis = 50 }, { activity }, { true })
            repeat(3) {
                val read = state.debugStatus()
                assertTrue(read.installed)
                assertTrue(read.enabled)
                assertFalse(read.consent)
                assertFalse(read.monitorActive)
                assertEquals(50L, read.slowFrameMillis)
                assertEquals(0L, read.mainStallMillis)
                assertEquals(0, read.sinkCount)
            }
            assertEquals(0, starts)
            state.setConsent(true)
            assertEquals(1, starts)
            assertTrue(state.debugStatus().monitorActive)
            listener!!.invoke(16_000_000, false)
            now = 500
            assertEquals(1L, source.snapshot().frames)
            val previousListener = requireNotNull(listener)
            state.setConsent(false)
            assertFalse(state.debugStatus().monitorActive)
            state.setConsent(true)
            assertTrue(state.debugStatus().monitorActive)
            previousListener.invoke(16_000_000, false)
            assertEquals(0L, DebugPerformance.state.value.frames)
            listener.invoke(16_000_000, false)
            assertEquals(1L, DebugPerformance.state.value.frames)
            state.reset()
            listener.invoke(16_000_000, false)
            assertEquals(2, stops)
            assertFalse(state.debugStatus().monitorActive)
            assertFalse(state.debugStatus().installed)
            assertEquals(0L, DebugPerformance.state.value.frames)
            assertTrue(source.snapshot().buckets.isEmpty())
        } finally {
            state.reset()
            activity.finish()
        }
    }

    private fun source(): RuntimePerformanceSource = RuntimePerformanceSource(
        clock = { now }, telemetryStatus = { status }, debugEnabled = { enabled }, startupMillis = { 42L },
    ).also { sources.add(it) }

    private fun frame(duration: Double, isJank: Boolean = false) {
        event("dusk.jank", mapOf("frameDurationMs" to duration.toString(), "isJank" to isJank.toString()))
    }

    private fun alert(name: String, duration: Long, threshold: Long) {
        event(name, mapOf("durationMs" to duration.toString(), "thresholdMs" to threshold.toString()))
    }

    private fun event(name: String, properties: Map<String, String>) {
        DebugPerformance.record(DuskTelemetryEvent(name, properties, atMillis = Long.MAX_VALUE))
    }

    private fun defaultStatus() = TelemetryDebugStatus(
        installed = true, enabled = true, consent = true, jankStatsEnabled = true, sinkCount = 0,
        monitorActive = true, slowFrameMillis = 50, mainStallMillis = 100,
    )
}
