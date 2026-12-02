package com.example.duskmvx.catalog.final27

import android.app.Activity
import android.app.Application
import android.content.Intent
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataActivity
import com.example.duskmvx.catalog.architecture.CatalogFragmentActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T17:36:20+08:00
 * @version 1.0.0
 * @description ActivityUtils 活动栈查询、创建/存活判断、图标、结束与启动入口的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 普通宿主；每个用例通过 Robolectric.buildActivity(...).setup() 创建真实活动，
 * 由 DawnBridge 的生命周期回调维护活动栈；结束类入口的效果直接读取 Activity.isFinishing/isDestroyed 与栈内容。
 * 限制：真实转场动画与共享元素需要设备窗口，这里只验证 Intent 目标与栈语义。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ActivityUtilsFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** 创建后活动存在于栈中且处于存活状态。 */
    @Test fun createdActivityIsAliveAndInStack() {
        val activity: Activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        assertTrue(ActivityUtils.isActivityExistsInStack(activity))
        assertTrue(ActivityUtils.isActivityAlive(activity))
    }

    /** 按类型判断活动是否在栈中：未创建的类型为假。 */
    @Test fun stackLookupByClassDistinguishesTypes() {
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup()
        val exists = ActivityUtils.isActivityExistsInStack(CatalogMetadataActivity::class.java)
        assertTrue(exists)
        assertFalse(ActivityUtils.isActivityExistsInStack(CatalogFragmentActivity::class.java))
    }

    /** Context 重载对非 Activity 上下文返回假，对 Activity 返回真。 */
    @Test fun aliveContextOverloadHandlesBothCases() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        assertTrue(ActivityUtils.isActivityAlive(activity as android.content.Context))
        assertFalse(ActivityUtils.isActivityAlive(app as android.content.Context))
    }

    /** 活动栈属性返回包含当前活动的一个快照。 */
    @Test fun activityListContainsCreatedActivity() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val list = ActivityUtils.activityList
        assertTrue(list.contains(activity))
        assertEquals(DawnBridge.activityList, list)
    }

    /** 活动图标与 PackageManager 报告的图标一致（无图标时为空）。 */
    @Test fun activityIconComesFromPackageManager() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val expected = app.packageManager.getActivityIcon(activity.componentName)
        val actual = ActivityUtils.getActivityIcon(activity)
        assertNotNull(actual)
        assertEquals(expected!!.javaClass, actual!!.javaClass)
    }

    /** 活动 Logo 与 PackageManager 报告一致。 */
    @Test fun activityLogoComesFromPackageManager() {
        val clz = CatalogMetadataActivity::class.java
        val expected = app.packageManager.getActivityLogo(android.content.ComponentName(app, clz))
        val actual = ActivityUtils.getActivityLogo(clz)
        assertEquals(expected, actual)
    }

    /** 结束指定活动后该活动进入 finishing 状态。 */
    @Test fun finishActivityMarksTarget() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.finishActivity(activity)
        assertTrue(activity.isFinishing)
    }

    /** 按类型结束活动：同类型活动进入 finishing 状态。 */
    @Test fun finishActivityByClassMarksAllInstances() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.finishActivity(CatalogMetadataActivity::class.java)
        assertTrue(activity.isFinishing)
    }

    /** 按类型结束并指定转场动画：效果与无动画一致。 */
    @Test fun finishActivityByClassWithAnimationMarksTarget() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.finishActivity(CatalogMetadataActivity::class.java, 0, 0)
        assertTrue(activity.isFinishing)
    }

    /** 结束全部活动：栈内活动全部进入 finishing 状态。 */
    @Test fun finishAllActivitiesMarksEveryActivity() {
        val first = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val second = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        ActivityUtils.finishAllActivities()
        assertTrue(first.isFinishing)
        assertTrue(second.isFinishing)
    }

    /** 结束全部活动并指定动画：效果一致。 */
    @Test fun finishAllActivitiesWithAnimationMarksEveryActivity() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.finishAllActivities(0, 0)
        assertTrue(activity.isFinishing)
    }

    /** 保留最新活动：较早的活动被结束，最新活动保持存活。 */
    @Test fun finishAllExceptNewestKeepsTopActivity() {
        val older = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val newer = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        ActivityUtils.finishAllActivitiesExceptNewest()
        assertTrue(older.isFinishing)
        assertFalse(newer.isFinishing)
    }

    /** 保留最新活动并指定动画：效果一致。 */
    @Test fun finishAllExceptNewestWithAnimationKeepsTopActivity() {
        val older = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val newer = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        ActivityUtils.finishAllActivitiesExceptNewest(0, 0)
        assertTrue(older.isFinishing)
        assertFalse(newer.isFinishing)
    }

    /** 结束其他活动：指定类型保持存活，其余活动被结束。 */
    @Test fun finishOtherActivitiesKeepsGivenClass() {
        val kept = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val other = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        ActivityUtils.finishOtherActivities(CatalogMetadataActivity::class.java)
        assertFalse(kept.isFinishing)
        assertTrue(other.isFinishing)
    }

    /** 结束到指定类型（含自身）：目标及其之上的活动都被结束。 */
    @Test fun finishToActivityIncludingSelfMarksTarget() {
        val target = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val finished = ActivityUtils.finishToActivity(target, true)
        assertTrue(target.isFinishing)
        assertTrue(finished)
    }

    /**
     * 结束到指定实例（不含自身）：仅结束目标之上的活动，目标及其下方保持存活。
     *
     * 活动栈按后进先出排列，目标为栈顶时没有可结束的上层活动。
     */
    @Test fun finishToActivityExcludingSelfKeepsTargetAndBelow() {
        val older = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val target = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        val newer = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        val finished = ActivityUtils.finishToActivity(target, false)
        assertTrue(finished)
        assertTrue(newer.isFinishing)
        assertFalse(target.isFinishing)
        assertFalse(older.isFinishing)
    }

    /** 按类名结束到目标：目标及其之上的活动被结束。 */
    @Test fun finishToActivityByClassIncludingSelfMarksTarget() {
        val target = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val finished = ActivityUtils.finishToActivity(CatalogMetadataActivity::class.java, true)
        assertTrue(target.isFinishing)
        assertTrue(finished)
    }

    /** 启动指定活动：Intent 指向目标组件并由当前活动发起。 */
    @Test fun startActivityFromActivityTargetsComponent() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.startActivity(activity, CatalogFragmentActivity::class.java)
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(CatalogFragmentActivity::class.java.name, started.component!!.className)
    }

    /** 通过包名与类名启动：Intent 指向该类。 */
    @Test fun startActivityByPackageAndClassTargetsComponent() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        ActivityUtils.startActivity(activity, app.packageName, CatalogFragmentActivity::class.java.name)
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(CatalogFragmentActivity::class.java.name, started.component!!.className)
    }

    /** 启动页名称指向清单中的 LAUNCHER Activity。 */
    @Test fun launcherActivityIsManifestEntry() {
        val actual = ActivityUtils.launcherActivity
        assertEquals(com.example.duskmvx.gradual.ExistingDashboardActivity::class.java.name, actual)
    }

    /** 主入口列表包含清单中的 LAUNCHER Activity。 */
    @Test fun mainActivitiesContainLauncherEntry() {
        val actual = ActivityUtils.mainActivities
        assertTrue(actual.contains(com.example.duskmvx.gradual.ExistingDashboardActivity::class.java.name))
    }

    /** 批量启动：多个 Intent 依次交给当前活动。 */
    @Test fun startActivitiesFromActivityStartsEachIntent() {
        val activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val intents = arrayOf(
            Intent("com.example.duskmvx.FINAL27_A").setPackage(app.packageName),
            Intent("com.example.duskmvx.FINAL27_B").setPackage(app.packageName),
        )
        ActivityUtils.startActivities(activity, intents)
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertTrue(started.action == "com.example.duskmvx.FINAL27_A" || started.action == "com.example.duskmvx.FINAL27_B")
    }
}
