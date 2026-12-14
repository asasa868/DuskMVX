package com.lzq.dusk

import android.app.Application
import android.os.StrictMode
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin

/** 让可靠性指南的宿主配置随主库单测一起编译。 */
internal fun configureReliability(
    application: Application,
    analyticsAllowed: Boolean,
    hostReporter: DuskCrashReporter,
    hostSink: DuskAnalyticsSink,
    debug: Boolean,
) {
    // region snippet:reliability.install
    DuskMVX.initialize(application) {
        install(CorePlugin)
        install(CrashPlugin) {
            enabled = true
            recoveryEnabled = true
            chainPreviousHandler = true
        }
        install(TelemetryPlugin) {
            consent = analyticsAllowed
            crashReporter = hostReporter
            sinks.add(hostSink)
            jankStatsEnabled = true
            mainStallMillis = 500
            slowFrameMillis = 64
        }
    }
    DuskMVX.activateDeferred()
    // endregion
    // region snippet:reliability.strict
    if (debug) {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy())
                .detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build()
        )
    }
    // endregion
}
