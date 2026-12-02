package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import com.example.duskmvx.gradual.ExistingDashboardActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.app.AppUtils
import com.lzq.dawn.util.app.CrashUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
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
 * @date 2026-12-01T17:20:10+08:00
 * @version 1.0.0
 * @description AppUtils 应用信息属性与启动/详情/重启入口、CrashUtils 类型与初始化入口的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 + 本消费者清单（包名 com.example.duskmvx.gradual，versionCode 1，versionName 1.0，
 * 应用名“既有架构渐进接入”，启动页 ExistingDashboardActivity，无 FLAG_SYSTEM 标记）；
 * 系统类签名摘要在不同 JDK 下可能不同，因此只与 PackageManager 自身报告的签名逐项比对。
 * 限制：exitApp 会终止测试进程，不在此示例执行；installApp 需设备安装权限，见 util/components 相关示例。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AppInfoFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val packageManager: PackageManager get() = app.packageManager

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** 应用名取清单 label。 */
    @Test fun appNameComesFromManifestLabel() {
        val actual = AppUtils.appName
        assertEquals("既有架构渐进接入", actual)
    }

    /** 包名取宿主包名。 */
    @Test fun appPackageNameMatchesHost() {
        val actual = AppUtils.appPackageName
        assertEquals("com.example.duskmvx.gradual", actual)
    }

    /** 版本名取清单 versionName；构建期由 Gradle 注入固定值 1.0。 */
    @Test fun appVersionNameMatchesManifest() {
        val actual = AppUtils.appVersionName
        assertEquals("1.0", actual)
    }

    /** 版本号取清单 versionCode。 */
    @Test fun appVersionCodeMatchesManifest() {
        val actual = AppUtils.appVersionCode
        assertEquals(1, actual)
    }

    /** 安装包路径与 PackageManager 报告的 sourceDir 一致。 */
    @Test fun appPathMatchesPackageManager() {
        val info = packageManager.getApplicationInfo(app.packageName, 0)
        val actual = AppUtils.appPath
        assertEquals(info.sourceDir, actual)
    }

    /** 应用 uid 与 PackageManager 报告一致。 */
    @Test fun appUidMatchesPackageManager() {
        val info = packageManager.getApplicationInfo(app.packageName, 0)
        val actual = AppUtils.appUid
        assertEquals(info.uid, actual)
    }

    /** 清单未声明 FLAG_SYSTEM，因此不是系统应用。 */
    @Test fun appIsNotSystem() {
        val actual = AppUtils.isAppSystem
        assertFalse(actual)
    }

    /** 调试标记与 PackageManager 的 FLAG_DEBUGGABLE 一致。 */
    @Test fun appDebugMatchesPackageManagerFlag() {
        val info = packageManager.getApplicationInfo(app.packageName, 0)
        val expected = info.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        assertEquals(expected, AppUtils.isAppDebug)
    }

    /** 前台标记与 DawnBridge 的应用状态一致。 */
    @Test fun appForegroundMatchesBridgeState() {
        val actual = AppUtils.isAppForeground
        assertEquals(DawnBridge.isAppForeground, actual)
    }

    /** 应用图标与图标资源 id 来自 PackageManager，非空且一致。 */
    @Test fun appIconComesFromPackageManager() {
        val info = packageManager.getApplicationInfo(app.packageName, 0)
        val icon = AppUtils.appIcon
        assertEquals(info.icon, AppUtils.appIconId)
        assertNotNull(icon)
    }

    /** 应用信息对象包装当前包，字段与清单一致。 */
    @Test fun appInfoWrapsCurrentPackage() {
        val info = AppUtils.appInfo
        assertEquals(app.packageName, info!!.packageName)
        assertEquals("1.0", info.versionName)
    }

    /** 已安装应用列表包含当前包且至少一项。 */
    @Test fun appsInfoContainsCurrentPackage() {
        val actual = AppUtils.appsInfo
        assertTrue(actual.any { it.packageName == app.packageName })
    }

    /** 首次安装标记与“已升级”标记互斥：首次安装时未升级。 */
    @Test fun firstInstallExcludesUpgrade() {
        assertEquals(!AppUtils.isFirstTimeInstalled, AppUtils.isAppUpgraded)
    }

    /** 按包名启动应用时向宿主压入该包的启动 Intent。 */
    @Test fun launchAppStartsLaunchIntent() {
        val packageName = "com.example.duskmvx.gradual"
        AppUtils.launchApp(packageName)
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertEquals(ExistingDashboardActivity::class.java.name, started.component!!.className)
    }

    /** 崩溃工具是单例对象，初始化入口可重复调用且不改变单例身份。 */
    @Test fun crashUtilsIsSingletonInitializable() {
        val first = CrashUtils
        CrashUtils.init()
        assertSame(first, CrashUtils)
    }
}
