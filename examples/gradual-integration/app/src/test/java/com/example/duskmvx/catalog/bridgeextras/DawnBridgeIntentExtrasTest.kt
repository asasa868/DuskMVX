package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import com.lzq.dawn.DawnBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 验证 DawnBridge Intent 代理返回的动作、目标、数据与标志。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DawnBridgeIntentExtrasTest {
    private lateinit var app: Application
    private lateinit var shadowApp: ShadowApplication

    @Before
    fun initializePublishedBridge() {
        app = RuntimeEnvironment.getApplication()
        shadowApp = Shadows.shadowOf(app)
        DawnBridge.init(app, false)
    }

    @Test
    fun callAndDialIntentsEncodeNumberAndUseTheirDistinctActions() {
        val number = "+15550102000"

        val dial = DawnBridge.getDialIntent(number)
        val call = DawnBridge.getCallIntent(number)

        assertEquals(Intent.ACTION_DIAL, dial.action)
        assertEquals(Uri.parse("tel:%2B15550102000"), dial.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, dial.flags)
        assertEquals(Intent.ACTION_CALL, call.action)
        assertEquals(Uri.parse("tel:%2B15550102000"), call.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, call.flags)
    }

    @Test
    fun smsIntentPreservesBodyAndEncodedDestination() {
        val actual = DawnBridge.getSendSmsIntent("+15550102000", "Bridge message")

        assertEquals(Intent.ACTION_SENDTO, actual.action)
        assertEquals(Uri.parse("smsto:%2B15550102000"), actual.data)
        assertEquals("Bridge message", actual.getStringExtra("sms_body"))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.flags)
    }

    @Test
    fun uninstallIntentTargetsRequestedPackage() {
        val actual = DawnBridge.getUninstallAppIntent("com.example.bridge.target")

        assertEquals(Intent.ACTION_DELETE, actual.action)
        assertEquals(Uri.parse("package:com.example.bridge.target"), actual.data)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.flags)
    }

    @Test
    fun detailsSettingsIntentPreservesPackageAndNewTaskChoice() {
        val withoutNewTask = DawnBridge.getLaunchAppDetailsSettingsIntent(app.packageName, false)
        val withNewTask = DawnBridge.getLaunchAppDetailsSettingsIntent(app.packageName, true)

        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", withoutNewTask.action)
        assertEquals(Uri.parse("package:" + app.packageName), withoutNewTask.data)
        assertEquals(0, withoutNewTask.flags)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, withNewTask.flags)
        assertEquals(withoutNewTask.data, withNewTask.data)
    }

    @Test
    fun installIntentUriOverloadUsesArchiveMimeTypeAndReadGrant() {
        val supplied = Uri.parse("content://com.example.bridge.archive/package.apk")

        val actual = DawnBridge.getInstallAppIntent(supplied)!!

        assertEquals(Intent.ACTION_VIEW, actual.action)
        assertEquals(supplied, actual.data)
        assertEquals("application/vnd.android.package-archive", actual.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK,
            actual.flags
        )
    }

    @Test
    fun installedPackageLaunchUsesResolvedLauncherComponent() {
        val targetPackage = "com.example.bridge.launch-target"
        val targetClass = "$targetPackage.EntryActivity"
        val resolver = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = targetPackage
                name = targetClass
            }
        }
        val query = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(targetPackage)
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(query, resolver)

        assertEquals(targetClass, DawnBridge.getLauncherActivity(targetPackage))
        val actual = DawnBridge.getLaunchAppIntent(targetPackage)!!
        assertEquals(Intent.ACTION_MAIN, actual.action)
        assertTrue(actual.categories!!.contains(Intent.CATEGORY_LAUNCHER))
        assertEquals(ComponentName(targetPackage, targetClass), actual.component)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.flags)
        assertNull(DawnBridge.getLaunchAppIntent("com.example.bridge.unknown"))
    }

    @Test
    fun intentAvailabilityReflectsRegisteredResolver() {
        val supplied = Intent("com.example.bridge.action.CONSUME")
            .setData(Uri.parse("bridge-test://item/83"))
        val resolver = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = app.packageName
                name = app.packageName + ".BridgeIntentConsumer"
            }
        }
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(supplied, resolver)

        assertTrue(DawnBridge.isIntentAvailable(supplied))
        assertTrue(!DawnBridge.isIntentAvailable(Intent("com.example.bridge.action.MISSING")))
    }

    @Test
    fun bothStringResourceOverloadsReadApplicationResources() {
        val expected = app.getString(android.R.string.ok)

        assertEquals(expected, DawnBridge.getString(android.R.string.ok))
        assertEquals(expected, DawnBridge.getString(android.R.string.ok, "unused extra"))
    }

    @Test
    fun relaunchAppStartsResolvedApplicationWithClearTaskFlags() {
        val targetClass = app.packageName + ".BridgeLauncher"
        val resolver = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = app.packageName
                name = targetClass
            }
        }
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName)
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(query, resolver)
        while (shadowApp.nextStartedActivity != null) {
            // 清空夹具先前记录的启动请求，避免混入本次重启断言。
        }

        DawnBridge.relaunchApp()

        val launched = shadowApp.nextStartedActivity
        assertNotNull(launched)
        assertEquals(ComponentName(app.packageName, targetClass), launched!!.component)
        assertEquals(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK,
            launched.flags
        )
    }
}
