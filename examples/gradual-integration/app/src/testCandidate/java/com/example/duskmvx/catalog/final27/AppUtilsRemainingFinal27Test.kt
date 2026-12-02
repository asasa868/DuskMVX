package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataService
import com.example.duskmvx.gradual.ExistingDashboardActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.app.AppUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:40:00+08:00
 * @version 1.0.0
 * @description AppUtils 包信息、版本、路径、签名入口、安装/卸载/启动/详情设置意图及首次安装标记的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主；安装意图依赖消费者声明的 FileProvider；详情设置意图在影子包管理器中登记解析项。
 * 限制：exitApp 会终止进程，relaunchApp 依赖真实调度，均不在单元测试中触发。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AppUtilsRemainingFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    @Test fun packageAndVersionPropertiesMatchPackageManager() {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        assertEquals(app.packageName, AppUtils.appPackageName)
        assertEquals(info.versionName, AppUtils.appVersionName)
        assertEquals(info.versionCode, AppUtils.appVersionCode)
    }

    @Test fun namePathUidAndIconMatchApplicationInfo() {
        assertEquals(app.applicationInfo.uid, AppUtils.appUid)
        assertEquals(app.applicationInfo.sourceDir, AppUtils.appPath)
        assertEquals(app.applicationInfo.loadLabel(app.packageManager).toString(), AppUtils.appName)
        assertEquals(app.applicationInfo.icon, AppUtils.appIconId)
        assertEquals(app.applicationInfo.loadIcon(app.packageManager) != null, AppUtils.appIcon != null)
    }

    @Test fun appInfoAndAppsInfoDescribeCurrentPackage() {
        assertEquals(app.packageName, AppUtils.appInfo!!.packageName)
        assertTrue(AppUtils.appsInfo.any { it.packageName == app.packageName })
    }

    @Test fun installAndUpgradeFlagsFollowPackageTimestamps() {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        val firstOnly = info.firstInstallTime == info.lastUpdateTime
        assertEquals(firstOnly, AppUtils.isFirstTimeInstall)
        assertEquals(firstOnly, AppUtils.isFirstTimeInstalled)
        assertEquals(!firstOnly, AppUtils.isAppUpgraded)
        assertEquals((app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0, AppUtils.isAppDebug)
        assertFalse(AppUtils.isAppSystem)
        assertEquals(DawnBridge.isAppForeground, AppUtils.isAppForeground)
    }

    @Test fun uninstallIntentTargetsCurrentPackage() {
        AppUtils.uninstallApp(app.packageName)
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_DELETE, started.action)
        assertEquals("package:" + app.packageName, started.dataString)
    }

    @Test fun launchAppStartsLauncherActivity() {
        AppUtils.launchApp(app.packageName)
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(ExistingDashboardActivity::class.java.name, started.component!!.className)
    }

    @Test fun launchAppDetailsSettingsStartsSettingsIntent() {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName))
        shadowOf(app.packageManager).addResolveInfoForIntent(details, android.content.pm.ResolveInfo())
        AppUtils.launchAppDetailsSettings()
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals("package:" + app.packageName, started.dataString)
    }
}
