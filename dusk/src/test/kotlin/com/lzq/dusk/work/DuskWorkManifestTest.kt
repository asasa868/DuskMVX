/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:30
 * @version 2.1.0
 * @description: 清单合并断言
 *
 * 直接读取合并后的清单，核对 WorkManager 自动初始化已移除、前台服务权限已声明、
 * 前台服务类型为数据同步，且没有混入任何商业 SDK 组件。
 */
package com.lzq.dusk.work

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskWorkManifestTest {

    @Test
    fun workManagerInitializerIsRemovedFromMergedManifest() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val startup = runCatching {
            context.packageManager.getProviderInfo(
                ComponentName(context.packageName, STARTUP_PROVIDER),
                PackageManager.GET_META_DATA,
            )
        }.getOrNull()

        assertFalse(
            "合并后的清单不得保留 WorkManager 自动初始化",
            startup?.metaData?.containsKey(WORK_MANAGER_INITIALIZER) == true,
        )
    }

    @Test
    fun systemProcessInitProviderIsDeclared() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val provider = context.packageManager.resolveContentProvider(
            "${context.packageName}.dusk.work-init",
            0,
        )

        assertNotNull("必须声明系统任务进程的 WorkManager 初始化 Provider", provider)
        assertEquals(
            "com.lzq.dusk.work.runtime.DuskWorkInitProvider",
            provider?.name,
        )
    }

    @Test
    fun foregroundServicePermissionsAreDeclared() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions
            ?.toSet()
            .orEmpty()

        assertTrue("必须声明 FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE" in requested)
        assertTrue(
            "必须声明 FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC" in requested,
        )
    }

    @Test
    fun systemForegroundServiceDeclaresDataSyncType() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val service = context.packageManager.getServiceInfo(
            ComponentName(context.packageName, SYSTEM_FOREGROUND_SERVICE),
            0,
        )

        assertNotNull(service)
        assertEquals(
            "WorkManager 前台服务必须声明数据同步类型",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            service.foregroundServiceType,
        )
    }

    @Test
    fun noCommercialSdkComponentsAreMergedIn() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS,
        )
        val components = packageInfo.services.orEmpty().map { it.name } +
            packageInfo.receivers.orEmpty().map { it.name }

        val commercial = listOf("com.huawei", "com.jpush", "com.umeng", "com.sensorsdata", "com.tencent.bugly")
        assertTrue(
            "库清单不得声明商业 SDK 组件：$components",
            components.none { name -> commercial.any { name.startsWith(it) } },
        )
    }

    private companion object {
        /** `androidx.startup` 的初始化 Provider。 */
        const val STARTUP_PROVIDER: String = "androidx.startup.InitializationProvider"

        /** WorkManager 的自动初始化节点。 */
        const val WORK_MANAGER_INITIALIZER: String = "androidx.work.WorkManagerInitializer"

        /** WorkManager 自带的前台服务。 */
        const val SYSTEM_FOREGROUND_SERVICE: String = "androidx.work.impl.foreground.SystemForegroundService"
    }
}
