package com.example.duskmvx.catalog.io

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DhcpInfo
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.execution.thread.*
import com.lzq.dawn.util.execution.shell.*
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.log.*
import com.lzq.dawn.util.network.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileFilter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立消费者中验证公开工具行为，不访问用户数据。
 */
@Config(sdk = [37])
class LocalPermissionCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun targetBoundaryAndGrantAreCheckedEveryTime() {
        val previousTarget = app.applicationInfo.targetSdkVersion
        try {
            app.applicationInfo.targetSdkVersion = 36
            shadowOf(app).denyPermissions(LocalNetworkPermission.PERMISSION)
            assertFalse(LocalNetworkPermission.isRequired(app))
            assertTrue(LocalNetworkPermission.isGranted(app))
            app.applicationInfo.targetSdkVersion = 37
            assertTrue(LocalNetworkPermission.isRequired(app))
            assertFalse(LocalNetworkPermission.isGranted(app))
            shadowOf(app).grantPermissions(LocalNetworkPermission.PERMISSION)
            assertTrue(LocalNetworkPermission.isGranted(app))
            shadowOf(app).denyPermissions(LocalNetworkPermission.PERMISSION)
            assertFalse(LocalNetworkPermission.isGranted(app))
        } finally {
            app.applicationInfo.targetSdkVersion = previousTarget
        }
    }
}
