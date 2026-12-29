package com.lzq.dusk.telemetry

import android.app.Activity
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.jank.DuskJankEngine
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelemetryAlertsTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val events = mutableListOf<DuskTelemetryEvent>()
    private val sink = DuskAnalyticsSink { events += it }
    private var currentActivity: Activity? = null
    private val engine = RecordingJankEngine()
    private val state = TelemetryState(clock = { 1_234L }, jankEngineFactory = { engine })

    private fun install(config: TelemetryConfig): Pair<TelemetryState, DuskTelemetry> {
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
        state.reset()
        currentActivity = null
    }

    @Test
    fun alertsRemainDisabledWithThresholdAndConsent() {
        val config = TelemetryConfig().apply {
            slowFrameMillis = 50
            sinks.add(sink)
        }
        val (state, telemetry) = install(config)
        currentActivity = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()
        telemetry.setConsent(true)
        engine.listener!!.invoke(49_999_999, true)
        engine.listener!!.invoke(50_000_000, true)
        runBlocking { state.awaitIdle() }
        telemetry.setConsent(false)
        engine.listener!!.invoke(100_000_000, true)
        assertEquals(listOf("dusk.jank", "dusk.jank"), events.map { it.name })
        assertEquals(0, events.count { it.name == "dusk.frame.slow" || it.name == "dusk.main.stall" })
        state.reset()
    }

    private class ProbeActivity : Activity()

    private class RecordingJankEngine : DuskJankEngine {
        var listener: ((Long, Boolean) -> Unit)? = null

        override fun start(onFrame: (frameDurationNanos: Long, isJank: Boolean) -> Unit) {
            listener = onFrame
        }

        override fun stop() = Unit
    }
}

