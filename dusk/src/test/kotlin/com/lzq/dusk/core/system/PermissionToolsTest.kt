/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:15
 * @version 2.0.0
 * @description: 权限工具测试
 *
 * 覆盖三态结果分类、挂起式请求、系统设置入口与 Android 17 局域网权限版本分支。
 */
package com.lzq.dusk.core.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.system.LocalNetworkPermission
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionSettings
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.core.system.PermissionStatusMapper
import com.lzq.dusk.core.system.requestAwait
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PermissionToolsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun mapperDistinguishesDeniedAndPermanentlyDenied() {
        val result = PermissionStatusMapper.classify(
            grants = mapOf("granted" to true, "denied" to false, "blocked" to false),
            requested = listOf("granted", "denied", "blocked", "missing"),
            showRationale = { it == "denied" || it == "missing" },
        )

        assertEquals(PermissionStatus.GRANTED, result.getValue("granted"))
        assertEquals(PermissionStatus.DENIED, result.getValue("denied"))
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, result.getValue("blocked"))
        assertEquals(PermissionStatus.DENIED, result.getValue("missing"))
    }

    @Test
    fun requestAwaitResumesWithMappedResult() = runTest {
        val requester = object : PermissionRequester {
            override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
                onResult(permissions.associateWith { PermissionStatus.GRANTED })
            }
        }

        val result = requester.requestAwait(listOf("android.permission.CAMERA"))

        assertEquals(mapOf("android.permission.CAMERA" to PermissionStatus.GRANTED), result)
    }

    @Test
    fun settingsIntentTargetsCurrentPackage() {
        val intent = PermissionSettings.createAppSettingsIntent(context)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package", intent.data?.scheme)
        assertEquals(context.packageName, intent.data?.schemeSpecificPart)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun localNetworkRequestDependsOnBothHostAndPlatform() {
        val host = object : android.content.ContextWrapper(context) {
            val info = android.content.pm.ApplicationInfo(context.applicationInfo)
            var granted = false
            override fun getApplicationInfo() = info
            override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
                if (granted) android.content.pm.PackageManager.PERMISSION_GRANTED
                else android.content.pm.PackageManager.PERMISSION_DENIED
        }
        host.info.targetSdkVersion = 36
        assertFalse(LocalNetworkPermission.shouldRequest(host, 37))
        host.info.targetSdkVersion = 37
        assertFalse(LocalNetworkPermission.shouldRequest(host, 36))
        assertTrue(LocalNetworkPermission.shouldRequest(host, 37))
        host.granted = true
        assertFalse(LocalNetworkPermission.shouldRequest(host, 37))
    }

    @Test
    fun localNetworkPermissionUsesApi37Boundary() {
        assertFalse(LocalNetworkPermission.isRequired(36))
        assertTrue(LocalNetworkPermission.isRequired(LocalNetworkPermission.REQUIRED_SDK))
        assertTrue(LocalNetworkPermission.isGranted(context, 36))
        assertEquals("android.permission.ACCESS_LOCAL_NETWORK", LocalNetworkPermission.PERMISSION)
    }
}
