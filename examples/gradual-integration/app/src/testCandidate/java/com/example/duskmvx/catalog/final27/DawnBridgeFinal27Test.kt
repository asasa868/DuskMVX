package com.example.duskmvx.catalog.final27

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Environment
import android.provider.Settings
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.app.AppUtils
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import com.lzq.dawn.util.gson.GsonUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 记录生命周期回调次数的实现，供 DawnBridge 注册/移除入口观察。 */
class CountingLifecycleCallbacks : ActivityLifecycleCallbacks() {
    var created = 0
    var started = 0

    override fun onActivityCreated(activity: Activity) {
        created++
    }

    override fun onActivityStarted(activity: Activity) {
        started++
    }
}

/** 记录前后台切换次数的监听器。 */
class CountingStatusListener : OnAppStatusChangedListener {
    var foreground = 0
    var background = 0

    override fun onForeground(activity: Activity?) {
        foreground++
    }

    override fun onBackground(activity: Activity?) {
        background++
    }
}

/** 附着了基础上下文的替换宿主，用于验证门面更换 Application 的分支。 */
class ReplacementApplication : Application() {
    /** 暴露受保护的上下文字段赋值入口，仅测试使用。 */
    fun attachTo(base: Context) {
        attachBaseContext(base)
    }
}

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T17:52:10+08:00
 * @version 1.0.0
 * @description DawnBridge 门面的函数式接口、文件头构造器、调试/屏幕/存储/悬浮窗标记、文件与安装意图、生命周期注册与前后台监听入口的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 普通宿主；每个用例前 DawnBridge.init(app, true) 记录宿主与调试标记；
 * 生命周期与前后台回调由 Robolectric 驱动真实 Activity 生命周期触发；文件操作位于 JUnit 临时目录。
 * 限制：relaunchApp 会重启进程，仅在具备 LAUNCHER 入口的宿主中验证 Intent 目标，不实际终止测试进程。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DawnBridgeFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    /** Consumer 接口接收并保存实参。 */
    @Test fun consumerAcceptsValue() {
        var received = 0
        val consumer = object : DawnBridge.Consumer<Int> {
            override fun accept(t: Int) {
                received = t
            }
        }
        consumer.accept(7)
        assertEquals(7, received)
    }

    /** Supplier 接口返回固定值。 */
    @Test fun supplierReturnsValue() {
        val supplier = object : DawnBridge.Supplier<String> {
            override fun get(): String = "final27"
        }
        assertEquals("final27", supplier.get())
    }

    /** Func1 接口把入参映射为返回值。 */
    @Test fun func1MapsParameter() {
        val func = object : DawnBridge.Func1<String, Int> {
            override fun call(param: Int): String = "v$param"
        }
        assertEquals("v9", func.call(9))
    }

    /** Task 在成功回调时把结果交给 Consumer。 */
    @Test fun taskDeliversSuccessToConsumer() {
        var received = -1
        val task = object : DawnBridge.Task<Int>(object : DawnBridge.Consumer<Int> {
            override fun accept(t: Int) {
                received = t
            }
        }) {
            override fun doInBackground(): Int = 0
        }
        task.onSuccess(42)
        assertEquals(42, received)
    }

    /** FileHead 追加的键值按 19 字符对齐后进入 appended 文本。 */
    @Test fun fileHeadAppendsAlignedEntries() {
        val head = DawnBridge.FileHead("Final27")
        head.append("Code", "200")
        val appended = head.appended
        assertEquals("Code" + " ".repeat(15) + ": 200\n", appended)
    }

    /** FileHead 的 toString 以名称头部开始并包含追加内容。 */
    @Test fun fileHeadFormatsWholeHead() {
        val head = DawnBridge.FileHead("Final27")
        head.addFirst("Stage", "verify")
        head.append(mapOf("Result" to "ok"))
        val text = head.toString()
        assertTrue(text.startsWith("************* Final27 Head ****************\n"))
        assertTrue(text.contains("Stage" + " ".repeat(14) + ": verify"))
        assertTrue(text.contains("Result" + " ".repeat(13) + ": ok"))
    }

    /** 日志专用 Gson 与 GsonUtils 暴露同一实例。 */
    @Test fun gsonForLogUtilsSharesGsonUtilsInstance() {
        val actual = DawnBridge.gson4LogUtils
        assertSame(GsonUtils.gson4LogUtils, actual)
    }

    /** 调试标记与 AppUtils 的应用调试标记一致。 */
    @Test fun appDebugDelegatesToAppUtils() {
        val actual = DawnBridge.isAppDebug
        assertEquals(AppUtils.isAppDebug, actual)
    }

    /**
     * 首次 init 只记录宿主，不立即应用调试开关；更换宿主 Application 时才应用新的开关。
     *
     * 限制：真实运行时同一进程通常只初始化一次，本用例用反射把门面恢复为未初始化状态以验证两条分支。
     */
    @Test fun isDebugAppliesFlagOnlyWhenHostApplicationChanges() {
        resetBridgeStatics()
        DawnBridge.init(app, false)
        assertSame(app, DawnBridge.app)
        // 首次调用走记录宿主分支，isDebug 保持默认 true，尚未采用传入的 false。
        assertTrue(DawnBridge.isDebug)
        val replacement = ReplacementApplication().apply { attachTo(app) }
        DawnBridge.init(replacement, false)
        assertSame(replacement, DawnBridge.app)
        assertFalse(DawnBridge.isDebug)
    }

    /** 反射恢复门面静态状态，仅用于隔离本次重复初始化验证。 */
    private fun resetBridgeStatics() {
        val appField = DawnBridge::class.java.getDeclaredField("mApp").apply { isAccessible = true }
        appField.set(null, null)
        val debugField = DawnBridge::class.java.getDeclaredField("mIsDebug").apply { isAccessible = true }
        debugField.setBoolean(null, true)
    }

    /** 反射得到的 Application 与当前宿主同一实例。 */
    @Test fun applicationByReflectReturnsHost() {
        val actual = DawnBridge.applicationByReflect
        assertSame(app, actual)
    }

    /** 屏幕宽度与 WindowManager 报告的显示宽度一致。 */
    @Test fun appScreenWidthMatchesWindowManager() {
        val windowManager = app.getSystemService(android.view.WindowManager::class.java)
        val expected = windowManager.defaultDisplay.width
        val actual = DawnBridge.appScreenWidth
        assertEquals(expected, actual)
    }

    /** 悬浮窗授权标记与 Settings.canDrawOverlays 一致。 */
    @Test fun drawOverlaysFlagMatchesSettings() {
        val expected = Settings.canDrawOverlays(app)
        val actual = DawnBridge.isGrantedDrawOverlays
        assertEquals(expected, actual)
    }

    /** SD 卡标记与环境外部存储状态一致。 */
    @Test fun sdcardFlagMatchesEnvironment() {
        val expected = Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
        val actual = DawnBridge.isSDCardEnableByEnvironment
        assertEquals(expected, actual)
    }

    /** 结束全部活动后栈内活动进入 finishing 状态。 */
    @Test fun finishAllActivitiesFinishesStack() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        DawnBridge.finishAllActivities()
        assertTrue(activity.isFinishing)
    }

    /**
     * 回到桌面：以栈顶活动为发起 Context 压入 ACTION_MAIN + CATEGORY_HOME 意图。
     *
     * 前置条件：宿主环境需存在能响应 HOME 的入口（真实桌面）；Robolectric 下用影子包管理器登记。
     */
    @Test fun startHomeActivityStartsHomeIntent() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = app.packageName
                name = "com.example.duskmvx.gradual.Final27HomeHandler"
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(homeIntent, resolveInfo)
        DawnBridge.startHomeActivity()
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.categories!!.contains(Intent.CATEGORY_HOME))
    }

    /** 重启应用入口指向清单中的 LAUNCHER Activity。 */
    @Test fun relaunchAppTargetsLauncherActivity() {
        DawnBridge.relaunchApp()
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(com.example.duskmvx.gradual.ExistingDashboardActivity::class.java.name,
            started.component!!.className)
    }

    /** 注册全局生命周期回调后收到活动创建与启动回调。 */
    @Test fun addLifecycleCallbacksReceivesCallbacks() {
        val callbacks = CountingLifecycleCallbacks()
        DawnBridge.addActivityLifecycleCallbacks(callbacks)
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup()
        assertEquals(1, callbacks.created)
        assertEquals(1, callbacks.started)
    }

    /** 移除全局生命周期回调后不再收到新活动回调。 */
    @Test fun removeLifecycleCallbacksStopsCallbacks() {
        val callbacks = CountingLifecycleCallbacks()
        DawnBridge.addActivityLifecycleCallbacks(callbacks)
        DawnBridge.removeActivityLifecycleCallbacks(callbacks)
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup()
        assertEquals(0, callbacks.created)
    }

    /** 活动级注册只对该活动生效。 */
    @Test fun addLifecycleCallbacksForSingleActivity() {
        val controller = Robolectric.buildActivity(CatalogMetadataActivity::class.java)
        val callbacks = CountingLifecycleCallbacks()
        DawnBridge.addActivityLifecycleCallbacks(controller.get(), callbacks)
        controller.setup()
        assertEquals(1, callbacks.created)
    }

    /** 活动级移除后不再收到该活动回调。 */
    @Test fun removeLifecycleCallbacksForSingleActivity() {
        val controller = Robolectric.buildActivity(CatalogMetadataActivity::class.java)
        val callbacks = CountingLifecycleCallbacks()
        DawnBridge.addActivityLifecycleCallbacks(controller.get(), callbacks)
        DawnBridge.removeActivityLifecycleCallbacks(controller.get(), callbacks)
        controller.setup()
        assertEquals(0, callbacks.created)
    }

    /** 注册前后台监听后，活动启动触发前台回调。 */
    @Test fun statusListenerReceivesForeground() {
        val listener = CountingStatusListener()
        DawnBridge.addOnAppStatusChangedListener(listener)
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup()
        assertEquals(1, listener.foreground)
        DawnBridge.removeOnAppStatusChangedListener(listener)
    }

    /** 移除前后台监听后不再收到前台回调。 */
    @Test fun removeStatusListenerStopsCallbacks() {
        val listener = CountingStatusListener()
        DawnBridge.addOnAppStatusChangedListener(listener)
        DawnBridge.removeOnAppStatusChangedListener(listener)
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup()
        assertEquals(0, listener.foreground)
    }

    /** 单活动移除重载在无注册时安全返回。 */
    @Test fun removeLifecycleCallbacksWithoutRegistrationIsSafe() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val before = DawnBridge.activityList
        DawnBridge.removeActivityLifecycleCallbacks(activity)
        assertNotEquals(0, before.size)
    }

}
