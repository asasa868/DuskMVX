/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:10
 * @version 2.0.0
 * @description: 多 Activity 协作与前台状态追踪
 *
 * 全程只持有 `WeakReference<Activity>`，不会因为全局单例把已销毁页面留在内存里；
 * 同时对外提供强类型跳转、清栈与返回能力，支撑 `Dusk.to` / `Dusk.offAll` / `Dusk.back`。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 活动栈与前后台状态追踪器。
 *
 * 既可挂到 [Application] 上自动跟随生命周期，也支持手工 [register] / [unregister]，
 * 便于在无法替换宿主基类的场景复用。
 */
class DuskActivityTracker : Application.ActivityLifecycleCallbacks {
    private val stack = CopyOnWriteArrayList<WeakReference<Activity>>()
    private val started = CopyOnWriteArrayList<WeakReference<Activity>>()
    private val resumed = CopyOnWriteArrayList<WeakReference<Activity>>()
    private val foreground = MutableStateFlow(false)

    @Volatile
    private var hostContext: Context? = null

    /** 应用当前是否处于前台。 */
    @get:AnyThread
    val isAppForeground: StateFlow<Boolean> = foreground.asStateFlow()

    /** 当前栈顶活动，栈空或已被回收时返回空值。 */
    @get:AnyThread
    val topActivity: Activity?
        get() = stack.lastOrNull { it.get() != null }?.get()

    /** 当前已恢复且未结束、未销毁的 Activity；供认证等系统 UI 在内部判断前台宿主。 */
    internal val foregroundActivity: Activity?
        get() = resumed.lastOrNull { reference ->
            val activity = reference.get()
            activity != null && !activity.isFinishing && !activity.isDestroyed
        }?.get()

    /** 当前存活的活动数量。 */
    @get:AnyThread
    val activeCount: Int
        get() = stack.count { it.get() != null }

    /** 挂载到宿主应用，开始自动追踪活动生命周期。 */
    @AnyThread
    fun attach(application: Application) {
        hostContext = application.applicationContext
        application.registerActivityLifecycleCallbacks(this)
    }

    /** 从宿主应用卸载，停止自动追踪。 */
    @AnyThread
    fun detach(application: Application) {
        application.unregisterActivityLifecycleCallbacks(this)
        hostContext = null
        reset()
    }

    /** 手工登记一个活动，重复登记自动忽略。 */
    @AnyThread
    fun register(activity: Activity) {
        stack.removeAll { it.get() == null }
        if (stack.any { it.get() === activity }) return
        stack.add(WeakReference(activity))
        hostContext = activity.applicationContext
    }

    /** 手工注销一个活动。 */
    @AnyThread
    fun unregister(activity: Activity) {
        stack.removeAll { it.get() == null || it.get() === activity }
        started.removeAll { it.get() == null || it.get() === activity }
        resumed.removeAll { it.get() == null || it.get() === activity }
        refreshForeground()
    }

    /** 关闭全部活动，忽略已销毁活动抛出的异常。 */
    @MainThread
    fun finishAll() {
        snapshotActivities().asReversed().forEach { finishQuietly(it) }
    }

    /** 关闭除栈顶之外的全部活动。 */
    @MainThread
    fun finishAllExceptTop() {
        val top = topActivity
        snapshotActivities().asReversed().forEach { if (it !== top) finishQuietly(it) }
    }

    /** 关闭栈顶活动，返回是否确实关闭了某个活动。 */
    @MainThread
    fun finishTop(): Boolean {
        val top = topActivity ?: return false
        return finishQuietly(top)
    }

    /** 以强类型契约启动目标页面，返回是否成功发起跳转。 */
    @MainThread
    fun <I : Any, O : Any> start(contract: DuskActivityContract<I, O>, input: I): Boolean {
        val activity = topActivity ?: return false
        return runCatching { activity.startActivity(contract.createIntent(activity, input)) }.isSuccess
    }

    /**
     * 关闭全部活动后启动目标页面。
     *
     * 使用新任务 + 清栈标记，避免旧页面残留在返回栈中。
     */
    @MainThread
    fun <I : Any, O : Any> startAndClearStack(contract: DuskActivityContract<I, O>, input: I): Boolean {
        val context = hostContext ?: topActivity ?: return false
        val intent = contract.createIntent(context, input)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        finishAll()
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 清空追踪状态，供容器重置时保证测试隔离。 */
    internal fun reset() {
        stack.clear()
        started.clear()
        resumed.clear()
        foreground.value = false
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        register(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        started.removeAll { it.get() == null }
        if (started.none { it.get() === activity }) started.add(WeakReference(activity))
        refreshForeground()
    }

    override fun onActivityResumed(activity: Activity) {
        resumed.removeAll { it.get() == null }
        if (resumed.none { it.get() === activity }) resumed.add(WeakReference(activity))
    }

    override fun onActivityPaused(activity: Activity) {
        resumed.removeAll { it.get() == null || it.get() === activity }
    }

    override fun onActivityStopped(activity: Activity) {
        started.removeAll { it.get() == null || it.get() === activity }
        resumed.removeAll { it.get() == null || it.get() === activity }
        refreshForeground()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) {
        unregister(activity)
    }

    private fun refreshForeground() {
        foreground.value = started.any { it.get() != null }
    }

    private fun snapshotActivities(): List<Activity> = stack.mapNotNull { it.get() }

    private fun finishQuietly(activity: Activity): Boolean =
        runCatching {
            if (!activity.isFinishing) activity.finish()
            true
        }.getOrDefault(false)
}
