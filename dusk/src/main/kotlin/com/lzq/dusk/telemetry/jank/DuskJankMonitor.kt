/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 帧率监控挂载器
 *
 * 只在插件已安装、已同意、配置开启且存在前台活动时挂载 JankStats；
 * 前后台切换与同意状态变化都会立即 detach，未同意时连帧回调都不注册。
 */
package com.lzq.dusk.telemetry.jank

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Window

/** 帧监控引擎抽象，生产实现包装 JankStats，测试注入假实现。 */
internal interface DuskJankEngine {
    /** 开始监听帧数据。 */
    fun start(onFrame: (frameDurationNanos: Long, isJank: Boolean) -> Unit)

    /** 停止监听并释放底层资源。 */
    fun stop()
}

/**
 * 帧监控挂载器。
 *
 * @param application 宿主应用，空值表示只做手工驱动（测试）；非空时注册活动生命周期回调。
 * @param currentActivity 返回当前栈顶活动，用于同意状态在页面停留期间打开时立即挂载。
 * @param isForeground 返回应用是否处于前台。
 * @param isAllowed 返回当前是否满足安装、启用、同意与开关四项条件。
 * @param emit 帧事件出口，内部会再次经过同意门控。
 * @param engineFactory 帧引擎工厂，测试可替换为假实现。
 */
internal class DuskJankMonitor(
    private val application: Application?,
    private val currentActivity: () -> Activity?,
    private val isForeground: () -> Boolean,
    private val isAllowed: () -> Boolean,
    private val emit: (frameDurationNanos: Long, isJank: Boolean) -> Unit,
    private val alerts: DebugAlerts? = null,
    private val engineFactory: (Window) -> DuskJankEngine = { window -> JankStatsEngine(window) },
) : Application.ActivityLifecycleCallbacks {
    private var engine: DuskJankEngine? = null
    private var attachedWindow: Window? = null
    private var resumed: Activity? = null

    /** 注册生命周期回调并尝试一次挂载。 */
    fun start() {
        application?.registerActivityLifecycleCallbacks(this)
        resumed = currentActivity()
        refresh()
    }

    /** 注销回调并卸载当前引擎。 */
    fun stop() {
        application?.unregisterActivityLifecycleCallbacks(this)
        detach()
        resumed = null
    }

    /** 条件变化后重新计算挂载状态；同意关闭时立即 detach。 */
    fun refresh() {
        val activity = resumed ?: currentActivity()
        if (isAllowed() && isForeground() && activity != null) {
            attach(activity)
        } else {
            detach()
        }
    }

    override fun onActivityResumed(activity: Activity) {
        resumed = activity
        refresh()
    }

    override fun onActivityPaused(activity: Activity) {
        if (resumed === activity) {
            resumed = null
            detach()
        }
    }

    private fun attach(activity: Activity) {
        if (engine != null && attachedWindow === activity.window) return
        detach()
        attachedWindow = activity.window
        engine = engineFactory(activity.window).also { created ->
            alerts?.start()
            created.start { durationNanos, isJank ->
                if (isAllowed()) {
                    emit(durationNanos, isJank)
                    alerts?.frame(durationNanos)
                }
            }
        }
    }

    private fun detach() {
        alerts?.stop()
        engine?.stop()
        engine = null
        attachedWindow = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}

/** 基于 JankStats 的生产帧引擎，只在存在真实窗口时创建。 */
internal class JankStatsEngine(private val window: Window) : DuskJankEngine {
    private var stats: androidx.metrics.performance.JankStats? = null

    override fun start(onFrame: (frameDurationNanos: Long, isJank: Boolean) -> Unit) {
        stats = androidx.metrics.performance.JankStats.createAndTrack(window) { frame ->
            onFrame(frame.frameDurationUiNanos, frame.isJank)
        }.also { it.isTrackingEnabled = true }
    }

    override fun stop() {
        stats?.isTrackingEnabled = false
        stats = null
    }
}
