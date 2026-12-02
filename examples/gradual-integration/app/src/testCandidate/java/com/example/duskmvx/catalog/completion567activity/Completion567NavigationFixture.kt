package com.example.duskmvx.catalog.completion567activity

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.util.ReflectionHelpers

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-12-02T00:16:36+08:00
 * @version 1.3.0
 * @description 单用例导航夹具：真实宿主与片段完成 attach/create/resume，记录库交给平台的参数，按真实生命周期阶段收尾并精确恢复单例登记。
 *
 * 前置条件：Robolectric；宿主为 FragmentActivity，窗口开启活动转场；目标组件只在夹具内注册解析信息。
 * 清理约定：关闭时按已进入阶段销毁宿主、移除解析信息、清空启动记录，并按平台真实登记表恢复 ActivityLifecycleImpl 的注册次数。
 * 反射仅用于保存/恢复既有单例内部状态及读取平台登记表，不参与任何业务效果断言。
 */
@Suppress("UNCHECKED_CAST")
class Completion567NavigationFixture(
    private val attachFragment: Boolean,
    private val failOnCreate: Boolean = false,
) : AutoCloseable {
    val application: Completion567NavigationApplication =
        RuntimeEnvironment.getApplication() as Completion567NavigationApplication
    val packageName: String = application.packageName
    val host: Completion567Host
    val fragment = Completion567Fragment()
    val image: View
    val title: View
    val richIntent: Intent

    private val controller: ActivityController<out Completion567Host>
    private val lifecycle = ActivityLifecycleImpl.INSTANCE
    private val packageManager: ShadowPackageManager = Shadows.shadowOf(application.packageManager)
    private val registered = mutableListOf<Intent>()
    private val componentIntents = linkedMapOf<String, Intent>()
    private val previousApplication =
        ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp") as Application?
    private val previousDebug =
        ReflectionHelpers.getStaticField(DawnBridge::class.java, "mIsDebug") as Boolean
    private val previousForegroundCount =
        ReflectionHelpers.getField(lifecycle, "mForegroundCount") as Int
    private val previousConfigCount =
        ReflectionHelpers.getField(lifecycle, "mConfigCount") as Int
    private val previousBackground =
        ReflectionHelpers.getField(lifecycle, "mIsBackground") as Boolean
    private val previousActivities =
        (ReflectionHelpers.getField(lifecycle, "mActivityList") as List<Activity>).toList()
    // 库 unInit 不清监听表；这些旧监听器会收到新宿主事件，必须像 ActivityStateFixture 一样完整保存/清空/恢复。
    private val previousStatusListeners =
        (ReflectionHelpers.getField(lifecycle, "mStatusListeners") as List<OnAppStatusChangedListener>).toList()
    private val previousGlobalCallbacks =
        (ReflectionHelpers.getField(lifecycle, "mGlobalActivityLifecycleCallbacks") as List<ActivityLifecycleCallbacks>).toList()
    private val previousActivityCallbacks =
        (ReflectionHelpers.getField(lifecycle, "mActivityLifecycleCallbacksMap") as
            Map<Activity, MutableList<ActivityLifecycleCallbacks>>).toMap()
    // 以平台真实登记表保存原注册次数，不用 mApp 非空推断是否已注册。
    private val previousAppRegistrationCount =
        previousApplication?.let { registrationCountOf(it, lifecycle) } ?: 0
    private val currentAppRegistrationCount = registrationCountOf(application, lifecycle)
    private var controllerTaken = false
    private var startedStage = false
    private var resumedStage = false
    private var closed = false

    init {
        controller = Robolectric.buildActivity(
            if (failOnCreate) Completion567ThrowingHost::class.java else Completion567Host::class.java,
        ) as ActivityController<Completion567Host>
        controllerTaken = true
        host = controller.get()
        image = View(host).apply { transitionName = "completion567-image" }
        title = View(host).apply { transitionName = "completion567-title" }
        richIntent = Intent(application, Completion567Target::class.java).apply {
            action = Intent.ACTION_VIEW
            // setType 会清空 data；必须用一次 setDataAndType 同时保留固定 URI 与 MIME。
            setDataAndType(Uri.parse(FIXED_URI), FIXED_MIME)
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("completion567.label", "first")
            putExtra("completion567.count", 11)
        }
        check(richIntent.dataString == FIXED_URI)
        check(richIntent.type == FIXED_MIME)
        try {
            // 单例跨用例保留旧应用与旧监听表，按平台登记表精确解除旧登记，并清空旧监听表隔离本轮真实初始化。
            normalizeRegistrations(previousApplication)
            normalizeRegistrations(application)
            lifecycle.unInit(application)
            clearLifecycleTables()
            ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", null)
            ReflectionHelpers.setField(lifecycle, "mForegroundCount", 0)
            ReflectionHelpers.setField(lifecycle, "mConfigCount", 0)
            ReflectionHelpers.setField(lifecycle, "mIsBackground", false)
            (ReflectionHelpers.getField(lifecycle, "mActivityList") as MutableList<Activity>).clear()
            DawnBridge.init(application, true)
            check(DawnBridge.app === application)
            check(registrationCountOf(application, lifecycle) == 1)

            host.window.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS)
            // controller 已接管：create 部分执行抛错时由 close 无条件尝试 destroy。
            controller.create()
            controller.start()
            startedStage = true
            controller.resume()
            resumedStage = true
            if (attachFragment) {
                host.supportFragmentManager.beginTransaction()
                    .add(fragment, "completion567-fragment")
                    .commitNow()
                check(fragment.activity === host)
            }
            host.addContentView(image, FrameLayout.LayoutParams(20, 20))
            host.addContentView(title, FrameLayout.LayoutParams(20, 20))

            register(richIntent, Completion567Target::class.java.name)
            registerComponent(Completion567Target::class.java)
            registerComponent(Completion567SecondTarget::class.java)
        } catch (failure: Throwable) {
            try {
                close()
            } catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    /** 固定附带负载，用于区分 extras 重载是否真正带入 Intent。 */
    fun extras(): Bundle = Bundle().apply {
        putString("completion567.label", "fixed-payload")
        putInt("completion567.count", 37)
    }

    /** 固定调用方选项，用于区分 options 重载是否原样透传。 */
    fun options(): Bundle = Bundle().apply {
        putString("completion567.option", "fixed-option")
        putInt("completion567.optionCount", 19)
    }

    /** 返回已注册的组件型 Intent，模拟 Class/包名重载内部构造的目标。 */
    fun componentIntent(target: Class<out Activity>): Intent =
        Intent(requireNotNull(componentIntents[target.name]))

    /** 清空三侧记录与平台启动队列，保留解析注册。 */
    fun clearRecords() {
        host.clearRecords()
        fragment.clearRecords()
        application.clearRecords()
        while (Shadows.shadowOf(host).nextStartedActivityForResult != null) {
        }
        while (Shadows.shadowOf(host).nextStartedActivity != null) {
        }
        while (Shadows.shadowOf(application).nextStartedActivity != null) {
        }
    }

    /** 撤销目标组件的解析信息，用于验证库在 Intent 不可解析时不启动。 */
    fun unresolveTarget() {
        registered.forEach {
            packageManager.removeResolveInfosForIntent(it, packageName)
            // 只移除 ResolveInfo 仍会命中 addOrUpdateActivity 登记的平台活动表，
            // 必须同时撤销 ActivityInfo，queryIntentActivities 才会真实为空。
            it.component?.let(packageManager::removeActivity)
        }
        registered.clear()
        componentIntents.clear()
        check(
            application.packageManager.queryIntentActivities(
                richIntent, PackageManager.MATCH_DEFAULT_ONLY,
            ).isEmpty(),
        )
    }

    private fun registerComponent(target: Class<out Activity>) {
        val intent = Intent().setComponent(ComponentName(packageName, target.name))
        componentIntents[target.name] = intent
        register(intent, target.name)
    }

    private fun register(intent: Intent, className: String) {
        val activityInfo = ActivityInfo().apply {
            applicationInfo = ApplicationInfo(application.applicationInfo)
            packageName = this@Completion567NavigationFixture.packageName
            name = className
            processName = this@Completion567NavigationFixture.packageName
            enabled = true
            exported = true
        }
        val resolveInfo = ResolveInfo().apply {
            this.activityInfo = activityInfo
            isDefault = true
            filter = IntentFilter().apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            }
        }
        packageManager.addOrUpdateActivity(activityInfo)
        packageManager.addResolveInfoForIntent(Intent(intent), resolveInfo)
        registered += Intent(intent)
        check(
            application.packageManager.queryIntentActivities(
                intent, PackageManager.MATCH_DEFAULT_ONLY,
            ).isNotEmpty(),
        )
    }

    /** 关闭夹具：所有自有资源与状态恢复独立尝试，失败聚合 suppressed，最后抛首次真实失败。 */
    override fun close() {
        if (closed) return
        closed = true
        var firstFailure: Throwable? = null
        fun step(block: () -> Unit) {
            try {
                block()
            } catch (failure: Throwable) {
                val first = firstFailure
                if (first == null) {
                    firstFailure = failure
                } else {
                    first.addSuppressed(failure)
                }
            }
        }
        if (controllerTaken) {
            // 只对确实成功进入的阶段调用 pause/stop；destroy 对已接管 controller 一律尝试。
            if (resumedStage) step { controller.pause() }
            if (startedStage) step { controller.stop() }
            teardownDestroyAttempts++
            step { controller.destroy() }
        }
        // 每个注册撤销、清理动作与状态恢复都单独 step：任一项失败后其余仍继续尝试。
        val intentsToRemove = registered.toList()
        intentsToRemove.forEach { intent ->
            step { packageManager.removeResolveInfosForIntent(intent, packageName) }
        }
        step { registered.clear() }
        step { componentIntents.clear() }
        step { host.clearRecords() }
        step { fragment.clearRecords() }
        step { application.clearRecords() }
        step {
            while (Shadows.shadowOf(host).nextStartedActivityForResult != null) {
            }
        }
        step {
            while (Shadows.shadowOf(host).nextStartedActivity != null) {
            }
        }
        step {
            while (Shadows.shadowOf(application).nextStartedActivity != null) {
            }
        }
        step { lifecycle.unInit(application) }
        step { restoreActivityList() }
        step { restoreForegroundCount() }
        step { restoreConfigCount() }
        step { restoreBackgroundFlag() }
        step { restoreBridgeApplication() }
        step { restoreBridgeDebug() }
        step { restoreRegistration(application, currentAppRegistrationCount) }
        val previous = previousApplication
        if (previous != null && previous !== application) {
            step { restoreRegistration(previous, previousAppRegistrationCount) }
        }
        step { restoreStatusListeners() }
        step { restoreGlobalCallbacks() }
        step { restoreActivityCallbacks() }
        firstFailure?.let { throw it }
    }

    /** 清空跨用例残留的监听表，防止旧监听器收到新宿主的真实事件。 */
    private fun clearLifecycleTables() {
        (ReflectionHelpers.getField(lifecycle, "mStatusListeners") as
            MutableList<OnAppStatusChangedListener>).clear()
        (ReflectionHelpers.getField(lifecycle, "mGlobalActivityLifecycleCallbacks") as
            MutableList<ActivityLifecycleCallbacks>).clear()
        (ReflectionHelpers.getField(lifecycle, "mActivityLifecycleCallbacksMap") as MutableMap<*, *>).clear()
    }

    /** 恢复活动栈快照。 */
    private fun restoreActivityList() {
        val activities =
            ReflectionHelpers.getField(lifecycle, "mActivityList") as MutableList<Activity>
        activities.clear()
        activities.addAll(previousActivities)
    }

    /** 恢复前台计数。 */
    private fun restoreForegroundCount() {
        ReflectionHelpers.setField(lifecycle, "mForegroundCount", previousForegroundCount)
    }

    /** 恢复配置变更计数。 */
    private fun restoreConfigCount() {
        ReflectionHelpers.setField(lifecycle, "mConfigCount", previousConfigCount)
    }

    /** 恢复后台标志。 */
    private fun restoreBackgroundFlag() {
        ReflectionHelpers.setField(lifecycle, "mIsBackground", previousBackground)
    }

    /** 恢复门面 Application 静态引用。 */
    private fun restoreBridgeApplication() {
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", previousApplication)
    }

    /** 恢复门面 debug 静态引用。 */
    private fun restoreBridgeDebug() {
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mIsDebug", previousDebug)
    }

    /** 恢复前后台监听表。 */
    private fun restoreStatusListeners() {
        val statuses = ReflectionHelpers.getField(lifecycle, "mStatusListeners") as
            MutableList<OnAppStatusChangedListener>
        statuses.clear()
        statuses.addAll(previousStatusListeners)
    }

    /** 恢复全局生命周期回调表。 */
    private fun restoreGlobalCallbacks() {
        val globals = ReflectionHelpers.getField(lifecycle, "mGlobalActivityLifecycleCallbacks") as
            MutableList<ActivityLifecycleCallbacks>
        globals.clear()
        globals.addAll(previousGlobalCallbacks)
    }

    /** 恢复按活动登记的回调映射，保留原列表引用与并发遍历语义。 */
    private fun restoreActivityCallbacks() {
        val callbacks = ReflectionHelpers.getField(lifecycle, "mActivityLifecycleCallbacksMap") as
            MutableMap<Activity, MutableList<ActivityLifecycleCallbacks>>
        callbacks.clear()
        previousActivityCallbacks.forEach { (activity, listeners) -> callbacks[activity] = listeners }
    }

    /** 仅按平台真实登记表移除本单例，次数以登记表为准。 */
    private fun normalizeRegistrations(app: Application?) {
        if (app == null) return
        while (registrationCountOf(app, lifecycle) > 0) {
            app.unregisterActivityLifecycleCallbacks(lifecycle)
        }
    }

    /** 把应用上的本单例登记次数精确恢复为目标值，并复核。 */
    private fun restoreRegistration(app: Application, expected: Int) {
        normalizeRegistrations(app)
        repeat(expected) { app.registerActivityLifecycleCallbacks(lifecycle) }
        check(registrationCountOf(app, lifecycle) == expected)
    }

    companion object {
        /** 固定负载 URI，供夹具自检与测试断言使用。 */
        const val FIXED_URI = "content://completion567/first"

        /** 固定负载 MIME，必须与 URI 同时保留。 */
        const val FIXED_MIME = "text/plain"

        /** 已接管 controller 的销毁尝试次数，供 create 抛错自检核对清理确实发生。 */
        var teardownDestroyAttempts = 0

        /**
         * 读取平台真实登记表中回调出现次数；仅用于夹具保存/恢复校验，不进入业务效果断言。
         * 只有成功读到真实 List 且计数为 0 才返回 0；字段非 List 或全继承链找不到会失败关闭。
         */
        fun registrationCountOf(app: Application, callbacks: ActivityLifecycleImpl): Int {
            var type: Class<*>? = app.javaClass
            while (type != null) {
                try {
                    val field = type.getDeclaredField("mActivityLifecycleCallbacks")
                    field.isAccessible = true
                    val value = field.get(app)
                    check(value is List<*>) {
                        "Application 登记表字段不是 List: ${value?.javaClass?.name}"
                    }
                    return value.count { it === callbacks }
                } catch (missing: NoSuchFieldException) {
                    type = type.superclass
                }
            }
            error("Application 继承链不存在 mActivityLifecycleCallbacks 字段")
        }
    }
}

/** 记录一次交给平台的启动参数，副本隔离后续 Intent 变更。 */
class Completion567Launch(
    val intent: Intent,
    val requestCode: Int,
    val options: Bundle?,
)

/** 应用上下文：保留单次与批量启动参数后继续交给平台，形成真实影子记录。 */
class Completion567NavigationApplication : Application() {
    val single = mutableListOf<Completion567Launch>()
    var batchIntents: Array<Intent>? = null
    var batchOptions: Bundle? = null
    var batchCount = 0

    override fun startActivity(intent: Intent) {
        startActivity(intent, null)
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        single += Completion567Launch(Intent(intent), -1, options?.let { Bundle(it) })
        super.startActivity(intent, options)
    }

    override fun startActivities(intents: Array<Intent>) {
        startActivities(intents, null)
    }

    override fun startActivities(intents: Array<Intent>, options: Bundle?) {
        batchIntents = intents.map { Intent(it) }.toTypedArray()
        batchOptions = options?.let { Bundle(it) }
        batchCount++
        super.startActivities(intents, options)
    }

    fun clearRecords() {
        single.clear()
        batchIntents = null
        batchOptions = null
        batchCount = 0
    }
}

/** 真实前台宿主：记录单个与批量启动的原始参数，并继续系统调用以保留实际效果。 */
open class Completion567Host : FragmentActivity() {
    var launch: Completion567Launch? = null
        private set
    var launchCount = 0
        private set
    var batchIntents: Array<Intent>? = null
        private set
    var batchOptions: Bundle? = null
        private set
    var batchCount = 0
        private set

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        launch = Completion567Launch(Intent(intent), requestCode, options?.let { Bundle(it) })
        launchCount++
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun startActivities(intents: Array<Intent>) {
        startActivities(intents, null)
    }

    override fun startActivities(intents: Array<Intent>, options: Bundle?) {
        batchIntents = intents.map { Intent(it) }.toTypedArray()
        batchOptions = options?.let { Bundle(it) }
        batchCount++
        super.startActivities(intents, options)
    }

    fun clearRecords() {
        launch = null
        launchCount = 0
        batchIntents = null
        batchOptions = null
        batchCount = 0
    }
}

/** 已附着片段：记录库交给片段的原始请求码与选项，再交给真实片段实现路由。 */
class Completion567Fragment : Fragment() {
    var rawRequest = Int.MIN_VALUE
        private set
    var rawIntent: Intent? = null
        private set
    var rawOptions: Bundle? = null
        private set
    var rawCount = 0
        private set

    override fun startActivityForResult(intent: Intent, requestCode: Int) {
        startActivityForResult(intent, requestCode, null)
    }

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        rawRequest = requestCode
        rawIntent = Intent(intent)
        rawOptions = options?.let { Bundle(it) }
        rawCount++
        super.startActivityForResult(intent, requestCode, options)
    }

    fun clearRecords() {
        rawRequest = Int.MIN_VALUE
        rawIntent = null
        rawOptions = null
        rawCount = 0
    }
}

/** 第一个受控目标，只用于核对组件与负载。 */
class Completion567Target : Activity()

/** 第二个受控目标，只用于核对批量启动顺序。 */
class Completion567SecondTarget : Activity()

/** 创建期抛错宿主：验证夹具对已接管 controller 的销毁尝试与原始异常保留。 */
class Completion567ThrowingHost : Completion567Host() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        throw IllegalStateException(CREATE_FAILURE)
    }

    companion object {
        const val CREATE_FAILURE = "completion567-create-failure"
    }
}
