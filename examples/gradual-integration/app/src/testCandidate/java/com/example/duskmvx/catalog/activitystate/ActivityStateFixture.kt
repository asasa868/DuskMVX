package com.example.duskmvx.catalog.activitystate

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.Shadows
import org.robolectric.util.ReflectionHelpers

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0
 * @description 提供只在单个 Robolectric 用例内使用的活动、解析记录与门面状态隔离。
 */
class ActivityStateFixture : AutoCloseable {
    val application: ActivityStateTestApplication =
        RuntimeEnvironment.getApplication() as ActivityStateTestApplication
    private val singleton = ActivityLifecycleImpl.INSTANCE
    private val previousApplication =
        ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp") as Application?
    private val previousDebug = ReflectionHelpers.getStaticField(DawnBridge::class.java, "mIsDebug") as Boolean
    private val previousForegroundCount = ReflectionHelpers.getField(singleton, "mForegroundCount") as Int
    private val previousConfigCount = ReflectionHelpers.getField(singleton, "mConfigCount") as Int
    private val previousBackground = ReflectionHelpers.getField(singleton, "mIsBackground") as Boolean
    private val previousActivities =
        (ReflectionHelpers.getField(singleton, "mActivityList") as List<Activity>).toList()
    private val previousStatusListeners =
        (ReflectionHelpers.getField(singleton, "mStatusListeners") as List<OnAppStatusChangedListener>).toList()
    private val previousGlobalCallbacks =
        (ReflectionHelpers.getField(singleton, "mGlobalActivityLifecycleCallbacks") as List<ActivityLifecycleCallbacks>).toList()
    private val previousActivityCallbacks = copyActivityCallbacks()
    private val controllers = mutableListOf<OwnedActivity<out Activity>>()
    private val additionalLifecycles = mutableListOf<ActivityLifecycleImpl>()
    private val previousMainComponentStates = linkedMapOf<ComponentName, Int>()
    private var closed = false

    init {
        singleton.unInit(previousApplication ?: application)
        clearSingletonState()
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", null)
        DawnBridge.init(application, true)
        check(DawnBridge.app === application)
    }

    fun <T : Activity> create(type: Class<T>): ActivityController<T> {
        val controller = Robolectric.buildActivity(type).create().start().resume()
        controllers += OwnedActivity(controller)
        return controller
    }

    fun destroy(activity: Activity) {
        val owned = controllers.firstOrNull { it.controller.get() === activity } ?: return
        controllers.remove(owned)
        owned.destroy()
    }

    fun pauseAndStop(activity: Activity) {
        controllers.firstOrNull { it.controller.get() === activity }?.pauseAndStop()
    }

    fun newLifecycle(): ActivityLifecycleImpl {
        val lifecycle = ActivityLifecycleImpl()
        additionalLifecycles += lifecycle
        lifecycle.init(application)
        return lifecycle
    }

    fun registerActivity(
        type: Class<out Activity>,
        launcher: Boolean = false,
        main: Boolean = true,
    ): ComponentName {
        return registerActivity(ComponentName(application, type), launcher, main)
    }

    fun registerActivity(
        component: ComponentName,
        launcher: Boolean = false,
        main: Boolean = true,
    ): ComponentName {
        registerResolveInfo(Intent().setComponent(component), component, emptySet())
        if (main || launcher) {
            registerResolveInfo(
                Intent(Intent.ACTION_MAIN).setPackage(component.packageName),
                component,
                if (launcher) setOf(Intent.CATEGORY_LAUNCHER) else emptySet(),
            )
        }
        if (launcher) {
            registerResolveInfo(
                Intent(Intent.ACTION_MAIN).setPackage(component.packageName)
                    .addCategory(Intent.CATEGORY_LAUNCHER),
                component,
                setOf(Intent.CATEGORY_LAUNCHER),
            )
        }
        return component
    }

    /** 只停用当前沙箱中的既有主入口，关闭夹具时恢复原启用状态。 */
    fun isolateMainActivities() {
        val packageManager = application.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).setPackage(application.packageName)
        packageManager.queryIntentActivities(mainIntent, 0).forEach { resolved ->
            val component = ComponentName(resolved.activityInfo.packageName, resolved.activityInfo.name)
            if (component !in previousMainComponentStates) {
                previousMainComponentStates[component] = packageManager.getComponentEnabledSetting(component)
                packageManager.setComponentEnabledSetting(
                    component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    fun registerHomeActivity(type: Class<out Activity>): ComponentName {
        val component = ComponentName(application, type)
        registerResolveInfo(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            component,
            setOf(Intent.CATEGORY_HOME),
        )
        return component
    }

    fun clearLaunches() {
        application.launches.clear()
    }

    private fun registerResolveInfo(intent: Intent, component: ComponentName, categories: Set<String>) {
        val activityInfo = ActivityInfo().apply {
            applicationInfo = ApplicationInfo(application.applicationInfo)
            packageName = component.packageName
            name = component.className
            processName = component.packageName
            enabled = true
            exported = true
            icon = android.R.drawable.ic_menu_view
            logo = android.R.drawable.ic_menu_manage
        }
        val resolveInfo = ResolveInfo().apply {
            this.activityInfo = activityInfo
            isDefault = true
            filter = IntentFilter().apply {
                intent.action?.let(::addAction)
                categories.forEach(::addCategory)
            }
        }
        val packageManager = Shadows.shadowOf(application.packageManager)
        packageManager.addOrUpdateActivity(activityInfo)
        packageManager.addResolveInfoForIntent(intent, resolveInfo)
    }

    private fun copyActivityCallbacks(): Map<Activity, MutableList<ActivityLifecycleCallbacks>> {
        val callbacks = ReflectionHelpers.getField(singleton, "mActivityLifecycleCallbacksMap") as
            Map<Activity, MutableList<ActivityLifecycleCallbacks>>
        // 只复制映射，保留原回调列表引用及其并发遍历语义。
        return callbacks.toMap()
    }

    private fun clearSingletonState() {
        (ReflectionHelpers.getField(singleton, "mActivityList") as MutableList<Activity>).clear()
        (ReflectionHelpers.getField(singleton, "mStatusListeners") as MutableList<OnAppStatusChangedListener>).clear()
        (ReflectionHelpers.getField(singleton, "mGlobalActivityLifecycleCallbacks") as MutableList<ActivityLifecycleCallbacks>).clear()
        (ReflectionHelpers.getField(singleton, "mActivityLifecycleCallbacksMap") as MutableMap<*, *>).clear()
        ReflectionHelpers.setField(singleton, "mForegroundCount", 0)
        ReflectionHelpers.setField(singleton, "mConfigCount", 0)
        ReflectionHelpers.setField(singleton, "mIsBackground", false)
    }

    override fun close() {
        if (closed) return
        closed = true
        controllers.asReversed().toList().forEach { it.destroy() }
        controllers.clear()
        additionalLifecycles.asReversed().forEach { it.unInit(application) }
        additionalLifecycles.clear()
        singleton.unInit(application)
        restoreSingletonState()
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", previousApplication)
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mIsDebug", previousDebug)
        if (previousApplication != null) singleton.init(previousApplication)
        previousMainComponentStates.forEach { (component, state) ->
            application.packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        }
        previousMainComponentStates.clear()
    }

    private fun restoreSingletonState() {
        val activities = ReflectionHelpers.getField(singleton, "mActivityList") as MutableList<Activity>
        activities.clear()
        activities.addAll(previousActivities)
        val statuses = ReflectionHelpers.getField(singleton, "mStatusListeners") as MutableList<OnAppStatusChangedListener>
        statuses.clear()
        statuses.addAll(previousStatusListeners)
        val globals = ReflectionHelpers.getField(singleton, "mGlobalActivityLifecycleCallbacks") as MutableList<ActivityLifecycleCallbacks>
        globals.clear()
        globals.addAll(previousGlobalCallbacks)
        val callbacks = ReflectionHelpers.getField(singleton, "mActivityLifecycleCallbacksMap") as
            MutableMap<Activity, MutableList<ActivityLifecycleCallbacks>>
        callbacks.clear()
        previousActivityCallbacks.forEach { (activity, listeners) -> callbacks[activity] = listeners }
        ReflectionHelpers.setField(singleton, "mForegroundCount", previousForegroundCount)
        ReflectionHelpers.setField(singleton, "mConfigCount", previousConfigCount)
        ReflectionHelpers.setField(singleton, "mIsBackground", previousBackground)
    }

    private class OwnedActivity<T : Activity>(val controller: ActivityController<T>) {
        private var paused = false
        private var stopped = false
        private var destroyed = false

        fun pauseAndStop() {
            if (destroyed) return
            if (!paused) {
                controller.pause()
                paused = true
            }
            if (!stopped) {
                controller.stop()
                stopped = true
            }
        }

        fun destroy() {
            if (destroyed) return
            pauseAndStop()
            controller.destroy()
            destroyed = true
        }
    }
}

/** 只记录应用启动请求，避免将测试 Intent 转发给 Android 系统。 */
class ActivityStateTestApplication : Application() {
    val launches = mutableListOf<Intent>()

    override fun startActivity(intent: Intent) {
        launches += Intent(intent)
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        launches += Intent(intent)
    }
}

class ActivityStatePrimaryActivity : Activity()
class ActivityStateSecondaryActivity : Activity()
class ActivityStateUnregisteredActivity : Activity()

/** 记录可继承生命周期回调收到的活动和事件，作为消费者侧实现示例。 */
class RecordingActivityLifecycleCallbacks : ActivityLifecycleCallbacks() {
    val events = mutableListOf<Pair<String, Activity>>()

    override fun onActivityCreated(activity: Activity) {
        events += "created" to activity
    }

    override fun onActivityStarted(activity: Activity) {
        events += "started" to activity
    }

    override fun onActivityResumed(activity: Activity) {
        events += "resumed" to activity
    }

    override fun onActivityPaused(activity: Activity) {
        events += "paused" to activity
    }

    override fun onActivityStopped(activity: Activity) {
        events += "stopped" to activity
    }

    override fun onActivityDestroyed(activity: Activity) {
        events += "destroyed" to activity
    }

    override fun onLifecycleChanged(activity: Activity, event: Lifecycle.Event?) {
        events += "changed:$event" to activity
    }
}
