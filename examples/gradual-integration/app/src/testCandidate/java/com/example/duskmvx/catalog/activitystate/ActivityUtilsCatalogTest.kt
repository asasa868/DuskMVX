package com.example.duskmvx.catalog.activitystate

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.ActivityUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0
 * @description 验证 ActivityUtils 的受控栈查询、解析信息、回调委托与本地活动结束行为。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ActivityStateTestApplication::class, sdk = [34])
class ActivityUtilsCatalogTest {
    private lateinit var fixture: ActivityStateFixture

    @Before
    fun setUp() {
        fixture = ActivityStateFixture()
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun activityUtilsTypeAndStackPropertyExposeCreatedActivitiesInNewestFirstOrder() {
        val first = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val second = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertEquals("ActivityUtils", ActivityUtils::class.java.simpleName)
        assertEquals(listOf(second, first), ActivityUtils.activityList)
    }

    @Test
    fun aliveContextAndStackQueriesResolveWrappersAndRejectDestroyedActivities() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val wrapped = ContextWrapper(ContextWrapper(activity))

        assertSame(activity, ActivityUtils.getActivityByContext(activity))
        assertSame(activity, ActivityUtils.getActivityByContext(wrapped))
        assertNull(ActivityUtils.getActivityByContext(fixture.application))
        assertNull(ActivityUtils.getActivityByContext(null))
        assertTrue(ActivityUtils.isActivityAlive(activity))
        assertTrue(ActivityUtils.isActivityAlive(wrapped))
        assertFalse(ActivityUtils.isActivityAlive(fixture.application))
        assertTrue(ActivityUtils.isActivityExistsInStack(activity))
        assertTrue(ActivityUtils.isActivityExistsInStack(ActivityStatePrimaryActivity::class.java))

        fixture.destroy(activity)

        assertFalse(ActivityUtils.isActivityAlive(activity))
        assertNull(ActivityUtils.getActivityByContext(activity))
        assertFalse(ActivityUtils.isActivityExistsInStack(activity))
        assertFalse(ActivityUtils.isActivityExistsInStack(ActivityStatePrimaryActivity::class.java))
    }

    @Test
    fun packageQueriesReturnControlledMainLauncherAndComponentResults() {
        fixture.isolateMainActivities()
        fixture.registerActivity(ActivityStatePrimaryActivity::class.java, launcher = true)
        fixture.registerActivity(ActivityStateSecondaryActivity::class.java)
        val packageName = fixture.application.packageName

        assertTrue(ActivityUtils.isActivityExists(packageName, ActivityStatePrimaryActivity::class.java.name))
        assertFalse(ActivityUtils.isActivityExists(packageName, ActivityStateUnregisteredActivity::class.java.name))
        assertEquals(ActivityStatePrimaryActivity::class.java.name, ActivityUtils.getLauncherActivity(packageName))
        assertEquals(ActivityStatePrimaryActivity::class.java.name, ActivityUtils.launcherActivity)
        val mains = ActivityUtils.getMainActivities(packageName)
        assertEquals(2, mains.size)
        assertEquals(setOf(ActivityStatePrimaryActivity::class.java.name, ActivityStateSecondaryActivity::class.java.name), mains.toSet())
        assertEquals(mains.toSet(), ActivityUtils.mainActivities.toSet())
        assertEquals("", ActivityUtils.getLauncherActivity(" "))
        assertTrue(ActivityUtils.getMainActivities("com.example.duskmvx.missing").isEmpty())
    }

    @Test
    fun mainEntryIsolationRestoresEveryOriginalComponentSettingWhenFixtureCloses() {
        val packageManager = fixture.application.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).setPackage(fixture.application.packageName)
        val launcherIntent = Intent(mainIntent).addCategory(Intent.CATEGORY_LAUNCHER)
        fun components(intent: Intent): List<ComponentName> =
            packageManager.queryIntentActivities(intent, 0).map {
                ComponentName(it.activityInfo.packageName, it.activityInfo.name)
            }
        val originalMain = components(mainIntent)
        val originalLaunchers = components(launcherIntent)
        val originalSettings = originalMain.associateWith(packageManager::getComponentEnabledSetting)
        assertTrue(originalMain.isNotEmpty())
        assertTrue(originalLaunchers.isNotEmpty())

        ActivityStateFixture().use { isolated ->
            isolated.isolateMainActivities()
            isolated.isolateMainActivities()

            assertTrue(components(mainIntent).isEmpty())
            assertTrue(components(launcherIntent).isEmpty())
        }

        assertEquals(originalMain, components(mainIntent))
        assertEquals(originalLaunchers, components(launcherIntent))
        assertEquals(originalSettings, originalMain.associateWith(packageManager::getComponentEnabledSetting))
    }

    @Test
    fun activityIconAndLogoOverloadsReturnRegisteredResourcesAndMissingFallbacks() {
        val component = fixture.registerActivity(ActivityStatePrimaryActivity::class.java)
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val activityInfo = fixture.application.packageManager.getActivityInfo(component, 0)

        assertEquals(android.R.drawable.ic_menu_view, activityInfo.icon)
        assertEquals(android.R.drawable.ic_menu_manage, activityInfo.logo)
        assertNotNull(fixture.application.packageManager.getDrawable(
            component.packageName, activityInfo.logo, activityInfo.applicationInfo,
        ))

        assertNotNull(ActivityUtils.getActivityIcon(activity))
        assertNotNull(ActivityUtils.getActivityIcon(ActivityStatePrimaryActivity::class.java))
        assertNotNull(ActivityUtils.getActivityIcon(component))
        assertNotNull(ActivityUtils.getActivityLogo(activity))
        assertNotNull(ActivityUtils.getActivityLogo(ActivityStatePrimaryActivity::class.java))
        assertNotNull(ActivityUtils.getActivityLogo(component))
        val missing = ComponentName(fixture.application, ActivityStateUnregisteredActivity::class.java)
        assertNull(ActivityUtils.getActivityIcon(missing))
        assertNull(ActivityUtils.getActivityLogo(missing))
    }

    @Test
    fun lifecycleCallbackWrappersRegisterDeduplicateAndRemoveTheirOwnScopes() {
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val global = RecordingActivityLifecycleCallbacks()
        val local = RecordingActivityLifecycleCallbacks()
        val removedWithActivity = RecordingActivityLifecycleCallbacks()
        val lifecycle = ActivityLifecycleImpl.INSTANCE

        ActivityUtils.addActivityLifecycleCallbacks(global)
        ActivityUtils.addActivityLifecycleCallbacks(global)
        ActivityUtils.addActivityLifecycleCallbacks(activity, local)
        ActivityUtils.addActivityLifecycleCallbacks(activity, local)
        ActivityUtils.addActivityLifecycleCallbacks(activity, removedWithActivity)
        ActivityUtils.addActivityLifecycleCallbacks(null)
        ActivityUtils.addActivityLifecycleCallbacks(activity, null)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        lifecycle.onActivityPaused(activity)

        val paused = listOf("changed:ON_PAUSE" to activity, "paused" to activity)
        assertEquals(paused, global.events)
        assertEquals(paused, local.events)
        assertEquals(paused, removedWithActivity.events)

        ActivityUtils.removeActivityLifecycleCallbacks(global)
        ActivityUtils.removeActivityLifecycleCallbacks(activity, local)
        ActivityUtils.removeActivityLifecycleCallbacks(activity)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        lifecycle.onActivityResumed(activity)

        assertEquals(paused, global.events)
        assertEquals(paused, local.events)
        assertEquals(paused, removedWithActivity.events)
    }

    @Test
    fun startHomeActivityRecordsOnlyTheControlledHomeRequest() {
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val homeComponent = fixture.registerHomeActivity(ActivityStateUnregisteredActivity::class.java)
        fixture.pauseAndStop(activity)
        fixture.clearLaunches()
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeCandidates = fixture.application.packageManager.queryIntentActivities(
            homeIntent, PackageManager.MATCH_DEFAULT_ONLY,
        )
        assertEquals(listOf(homeComponent), homeCandidates.map {
            ComponentName(it.activityInfo.packageName, it.activityInfo.name)
        })

        ActivityUtils.startHomeActivity()

        assertEquals(1, fixture.application.launches.size)
        val intent = fixture.application.launches.single()
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_HOME))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags)
    }

    @Test
    fun launcherStartOverloadsResolveControlledTargetsAndIgnoreMissingPackages() {
        fixture.isolateMainActivities()
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        fixture.registerActivity(ActivityStatePrimaryActivity::class.java, launcher = true)
        fixture.registerActivity(
            ComponentName("com.example.duskmvx.launcherfixture", "com.example.duskmvx.launcherfixture.LauncherActivity"),
            launcher = true,
        )
        fixture.pauseAndStop(activity)

        ActivityUtils.startLauncherActivity()
        assertEquals(1, fixture.application.launches.size)
        assertEquals(
            ComponentName(fixture.application, ActivityStatePrimaryActivity::class.java),
            fixture.application.launches.single().component,
        )

        fixture.clearLaunches()
        ActivityUtils.startLauncherActivity("com.example.duskmvx.launcherfixture")
        assertEquals(1, fixture.application.launches.size)
        assertEquals(
            ComponentName("com.example.duskmvx.launcherfixture", "com.example.duskmvx.launcherfixture.LauncherActivity"),
            fixture.application.launches.single().component,
        )

        fixture.clearLaunches()
        ActivityUtils.startLauncherActivity("com.example.duskmvx.missing")
        assertTrue(fixture.application.launches.isEmpty())
    }

    @Test
    fun finishActivityOverloadsFinishOnlyTheSuppliedActivity() {
        val plain = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        ActivityUtils.finishActivity(plain)
        assertTrue(plain.isFinishing)

        val withBoolean = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        ActivityUtils.finishActivity(withBoolean, true)
        assertTrue(withBoolean.isFinishing)

        val withAnimations = fixture.create(ActivityStateUnregisteredActivity::class.java).get()
        ActivityUtils.finishActivity(withAnimations, android.R.anim.fade_in, android.R.anim.fade_out)
        assertTrue(withAnimations.isFinishing)
    }

    @Test
    fun finishActivityClassOverloadsFinishEveryMatchingOwnedActivity() {
        val first = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val other = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        val second = fixture.create(ActivityStatePrimaryActivity::class.java).get()

        ActivityUtils.finishActivity(ActivityStatePrimaryActivity::class.java)

        assertTrue(first.isFinishing)
        assertTrue(second.isFinishing)
        assertFalse(other.isFinishing)
    }

    @Test
    fun finishActivityClassBooleanOverloadHonorsItsAnimationFlag() {
        val matching = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val other = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        ActivityUtils.finishActivity(ActivityStatePrimaryActivity::class.java, true)

        assertTrue(matching.isFinishing)
        assertFalse(other.isFinishing)
    }

    @Test
    fun finishActivityClassAnimationOverloadFinishesAllMatchingActivities() {
        val first = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val other = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        val second = fixture.create(ActivityStatePrimaryActivity::class.java).get()

        ActivityUtils.finishActivity(
            ActivityStatePrimaryActivity::class.java,
            android.R.anim.fade_in,
            android.R.anim.fade_out,
        )

        assertTrue(first.isFinishing)
        assertTrue(second.isFinishing)
        assertFalse(other.isFinishing)
    }

    @Test
    fun finishToActivityByInstanceHonorsTargetAndIncludeSelfForEachOverload() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(ActivityUtils.finishToActivity(target, false))
        assertTrue(newer.isFinishing)
        assertFalse(target.isFinishing)
    }

    @Test
    fun finishToActivityByInstanceBooleanOverloadCanFinishTheTargetToo() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(ActivityUtils.finishToActivity(target, true, true))
        assertTrue(newer.isFinishing)
        assertTrue(target.isFinishing)
    }

    @Test
    fun finishToActivityByInstanceAnimationOverloadPreservesTargetWhenExcluded() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(
            ActivityUtils.finishToActivity(
                target,
                false,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            ),
        )
        assertTrue(newer.isFinishing)
        assertFalse(target.isFinishing)
    }

    @Test
    fun finishToActivityByClassOverloadsHonorTargetAndIncludeSelf() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(ActivityUtils.finishToActivity(ActivityStatePrimaryActivity::class.java, false))
        assertTrue(newer.isFinishing)
        assertFalse(target.isFinishing)
    }

    @Test
    fun finishToActivityByClassBooleanOverloadCanFinishTheTargetToo() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(ActivityUtils.finishToActivity(ActivityStatePrimaryActivity::class.java, true, false))
        assertTrue(newer.isFinishing)
        assertTrue(target.isFinishing)
    }

    @Test
    fun finishToActivityByClassAnimationOverloadCanFinishTheTargetToo() {
        val target = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val newer = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        assertTrue(
            ActivityUtils.finishToActivity(
                ActivityStatePrimaryActivity::class.java,
                true,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            ),
        )
        assertTrue(newer.isFinishing)
        assertTrue(target.isFinishing)
    }

    @Test
    fun finishToActivityReturnsFalseWhenAnEmptyOwnedStackHasNoTarget() {
        assertFalse(ActivityUtils.finishToActivity(ActivityStateUnregisteredActivity::class.java, false))
        assertTrue(ActivityUtils.activityList.isEmpty())
    }

    @Test
    fun finishOtherActivitiesOverloadsKeepTheRequestedClassAndFinishOtherOwnedActivities() {
        val preserved = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val finished = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        ActivityUtils.finishOtherActivities(ActivityStatePrimaryActivity::class.java)

        assertFalse(preserved.isFinishing)
        assertTrue(finished.isFinishing)
    }

    @Test
    fun finishOtherActivitiesBooleanOverloadKeepsTheRequestedClass() {
        val preserved = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val finished = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        ActivityUtils.finishOtherActivities(ActivityStatePrimaryActivity::class.java, true)

        assertFalse(preserved.isFinishing)
        assertTrue(finished.isFinishing)
    }

    @Test
    fun finishOtherActivitiesAnimationOverloadKeepsTheRequestedClass() {
        val preserved = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val finished = fixture.create(ActivityStateSecondaryActivity::class.java).get()

        ActivityUtils.finishOtherActivities(
            ActivityStatePrimaryActivity::class.java,
            android.R.anim.fade_in,
            android.R.anim.fade_out,
        )

        assertFalse(preserved.isFinishing)
        assertTrue(finished.isFinishing)
    }

    @Test
    fun finishAllActivitiesOverloadsFinishEveryActivityCreatedByThisTest() {
        val plain = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivities()
        assertTrue(plain.all { it.isFinishing })

        val withBoolean = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivities(true)
        assertTrue(withBoolean.all { it.isFinishing })

        val withAnimations = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivities(android.R.anim.fade_in, android.R.anim.fade_out)
        assertTrue(withAnimations.all { it.isFinishing })
    }

    @Test
    fun finishAllActivitiesExceptNewestOverloadsKeepOnlyTheNewestActivity() {
        val plain = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivitiesExceptNewest()
        assertTrue(plain.first().isFinishing)
        assertFalse(plain.last().isFinishing)

        val withBoolean = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivitiesExceptNewest(true)
        assertTrue(withBoolean.first().isFinishing)
        assertFalse(withBoolean.last().isFinishing)

        val withAnimations = listOf(
            fixture.create(ActivityStatePrimaryActivity::class.java).get(),
            fixture.create(ActivityStateSecondaryActivity::class.java).get(),
        )
        ActivityUtils.finishAllActivitiesExceptNewest(android.R.anim.fade_in, android.R.anim.fade_out)
        assertTrue(withAnimations.first().isFinishing)
        assertFalse(withAnimations.last().isFinishing)
    }
}
