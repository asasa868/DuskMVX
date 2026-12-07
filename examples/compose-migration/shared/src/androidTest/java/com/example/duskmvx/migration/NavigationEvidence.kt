package com.example.duskmvx.migration

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList

/** 拦截宿主的真实导航请求，隔离模拟器是否安装浏览器，不持有页面。 */
class NavigationEvidence : Instrumentation.ActivityMonitor(), AutoCloseable {
    val opened = CopyOnWriteArrayList<String>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    init { instrumentation.addMonitor(this) }

    override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
        if (intent.action != Intent.ACTION_VIEW) return null
        opened += checkNotNull(intent.dataString)
        return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
    }

    override fun close() { instrumentation.removeMonitor(this) }
}
