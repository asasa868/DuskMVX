package com.example.duskmvx.catalog.packageenvironment

import android.app.Application
import android.graphics.drawable.ColorDrawable
import com.lzq.dawn.util.app.AppInfo
import com.lzq.dawn.util.app.AppUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 演示指定包与宿主查询、缺失包回退及安装状态。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33], application = Application::class)
class PackageEnvironmentCatalogTest : PackageEnvironmentFixture() {
    @Test
    fun hostPropertiesReturnFixedMetadata() {
        assertEquals("com.example.duskmvx.gradual", AppUtils.appPackageName)
        assertEquals("只读宿主", AppUtils.appName)
        assertEquals("/task27-owned/host.apk", AppUtils.appPath)
        assertEquals("2.7.1", AppUtils.appVersionName)
        assertEquals(271, AppUtils.appVersionCode)
        assertEquals(10271, AppUtils.appUid)
        assertEquals(0x7f7e0027, AppUtils.appIconId)
        assertEquals(0xff123456.toInt(), (AppUtils.appIcon as ColorDrawable).color)
        assertTrue(AppUtils.isAppDebug)
        assertFalse(AppUtils.isAppSystem)
    }

    @Test
    fun namedQueriesReturnFixedHostAndGuestMetadata() {
        assertTrue(AppUtils.isAppInstalled(HOST))
        assertEquals("只读宿主", AppUtils.getAppName(HOST))
        assertEquals("/task27-owned/host.apk", AppUtils.getAppPath(HOST))
        assertEquals("2.7.1", AppUtils.getAppVersionName(HOST))
        assertEquals(271, AppUtils.getAppVersionCode(HOST))
        assertEquals(10271, AppUtils.getAppUid(HOST))
        assertEquals(0x7f7e0027, AppUtils.getAppIconId(HOST))
        assertEquals(0xff123456.toInt(), (AppUtils.getAppIcon(HOST) as ColorDrawable).color)
        assertTrue(AppUtils.isAppDebug(HOST))
        assertFalse(AppUtils.isAppSystem(HOST))

        assertTrue(AppUtils.isAppInstalled(GUEST))
        assertEquals("只读系统包", AppUtils.getAppName(GUEST))
        assertEquals("/task27-owned/guest.apk", AppUtils.getAppPath(GUEST))
        assertEquals("4.2.0", AppUtils.getAppVersionName(GUEST))
        assertEquals(420, AppUtils.getAppVersionCode(GUEST))
        assertEquals(10420, AppUtils.getAppUid(GUEST))
        assertEquals(0x7f7e0027, AppUtils.getAppIconId(GUEST))
        assertEquals(0xff654321.toInt(), (AppUtils.getAppIcon(GUEST) as ColorDrawable).color)
        assertFalse(AppUtils.isAppDebug(GUEST))
        assertTrue(AppUtils.isAppSystem(GUEST))
    }

    @Test
    fun nullBlankAndMissingPackagesReturnDocumentedFallbacks() {
        for (name in listOf(null, "", " \t\n", MISSING)) {
            assertFalse(AppUtils.isAppInstalled(name))
            assertFalse(AppUtils.isAppDebug(name))
            assertFalse(AppUtils.isAppSystem(name))
            assertEquals("", AppUtils.getAppName(name))
            assertEquals("", AppUtils.getAppPath(name))
            assertEquals("", AppUtils.getAppVersionName(name))
            assertEquals(-1, AppUtils.getAppVersionCode(name))
            assertEquals(-1, AppUtils.getAppUid(name))
            assertEquals(0, AppUtils.getAppIconId(name))
            assertNull(AppUtils.getAppIcon(name))
            assertNull(AppUtils.getAppInfo(name))
        }
    }

    @Test
    fun disabledPackageIsNotReportedAsInstalled() {
        guest.applicationInfo!!.enabled = false
        packages.installPackage(guest)

        assertFalse(AppUtils.isAppInstalled(GUEST))
    }

    @Test
    fun currentAndNamedInfoContainFixedQueryResults() {
        assertHostInfo(AppUtils.appInfo)
        assertHostInfo(AppUtils.getAppInfo(HOST))
        val info = requireNotNull(AppUtils.getAppInfo(GUEST))
        assertEquals("com.example.task27.readonly.guest", info.packageName)
        assertEquals("只读系统包", info.name)
        assertEquals("/task27-owned/guest.apk", info.packagePath)
        assertEquals("4.2.0", info.versionName)
        assertEquals(420, info.versionCode)
        assertTrue(info.isSystem)
        assertEquals(0xff654321.toInt(), (info.icon as ColorDrawable).color)
    }

    @Test
    fun installedInfoListContainsBothControlledPackagesExactlyOnce() {
        val selected = AppUtils.appsInfo.filter { it.packageName == HOST || it.packageName == GUEST }
        assertEquals(setOf("com.example.duskmvx.gradual", "com.example.task27.readonly.guest"),
            selected.map { it.packageName }.toSet())
        assertEquals(2, selected.size)
        assertHostInfo(selected.single { it.packageName == HOST })
        assertEquals(420, selected.single { it.packageName == GUEST }.versionCode)
        assertEquals("只读系统包", selected.single { it.packageName == GUEST }.name)
    }

    @Test
    fun equalInstallAndUpdateTimesReportFirstInstallation() {
        assertTrue(AppUtils.isFirstTimeInstall)
        assertTrue(AppUtils.isFirstTimeInstalled)
        assertFalse(AppUtils.isAppUpgraded)
    }

    @Test
    fun laterUpdateTimeReportsUpgrade() {
        host.lastUpdateTime = 2000L
        packages.installPackage(host)

        assertFalse(AppUtils.isFirstTimeInstall)
        assertFalse(AppUtils.isFirstTimeInstalled)
        assertTrue(AppUtils.isAppUpgraded)
    }

    @Test
    fun unavailableHostPreservesDistinctInstallationFallbacks() {
        packages.removePackage(HOST)

        assertFalse(AppUtils.isFirstTimeInstall)
        assertTrue(AppUtils.isFirstTimeInstalled)
        assertFalse(AppUtils.isAppUpgraded)
    }

    private fun assertHostInfo(value: AppInfo?) {
        val info = requireNotNull(value)
        assertEquals("com.example.duskmvx.gradual", info.packageName)
        assertEquals("只读宿主", info.name)
        assertEquals("/task27-owned/host.apk", info.packagePath)
        assertEquals("2.7.1", info.versionName)
        assertEquals(271, info.versionCode)
        assertFalse(info.isSystem)
        assertEquals(0xff123456.toInt(), (info.icon as ColorDrawable).color)
    }
}
