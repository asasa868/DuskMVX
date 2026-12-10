/**
 * @projectName com.lzq.dawn.permission
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 12:33
 * @version 1.6.0
 * @description: 权限请求薄封装真实设备弹窗与生命周期守卫测试
 *
 * 在真实设备或模拟器窗口下验证通知权限的允许、拒绝一次后理由回调续行与永久拒绝跳转设置、
 * 局域网权限旧系统直通与高版本系统弹窗、后台与销毁拦截以及在途重复忽略；所有注释仅使用中文。
 */
package com.lzq.dawn.permission

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.util.network.LocalNetworkPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** 通过系统无障碍窗口自动化验证权限请求薄封装在真实设备弹窗与生命周期中的行为。 */
@RunWith(AndroidJUnit4::class)
class PermissionRequesterDeviceTest {

    /** 测试专用轻量宿主活动，预注册三类权限请求器并记录回调状态。 */
    class HostActivity : ComponentActivity() {
        val rationaleRef = AtomicReference<PermissionRationaleRequest?>(null)
        val resultRef = AtomicReference<PermissionResult?>(null)
        @Volatile
        var rationaleLatch = CountDownLatch(1)
        @Volatile
        var resultLatch = CountDownLatch(1)

        lateinit var notificationRequester: PermissionRequester
            private set
        lateinit var localNetworkRequester: PermissionRequester
            private set
        lateinit var cameraRequester: PermissionRequester
            private set

        override fun onCreate(savedInstanceState: Bundle?) {
            notificationRequester = registerPermissionRequester(
                onRationale = { req ->
                    rationaleRef.set(req)
                    rationaleLatch.countDown()
                },
                onResult = { res ->
                    resultRef.set(res)
                    resultLatch.countDown()
                },
            )
            localNetworkRequester = registerPermissionRequester(
                onRationale = { req ->
                    rationaleRef.set(req)
                    rationaleLatch.countDown()
                },
                onResult = { res ->
                    resultRef.set(res)
                    resultLatch.countDown()
                },
            )
            cameraRequester = registerPermissionRequester(
                onRationale = { req ->
                    rationaleRef.set(req)
                    rationaleLatch.countDown()
                },
                onResult = { res ->
                    resultRef.set(res)
                    resultLatch.countDown()
                },
            )
            super.onCreate(savedInstanceState)
        }

        fun resetTurn() {
            rationaleRef.set(null)
            resultRef.set(null)
            rationaleLatch = CountDownLatch(1)
            resultLatch = CountDownLatch(1)
        }
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val uiAutomation: UiAutomation
        get() = instrumentation.uiAutomation.apply {
            val info = serviceInfo
            if (info != null && (info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) == 0) {
                info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                serviceInfo = info
            }
        }

    @Test
    fun localNetworkPermissionBypassOnLegacyAndAllowOnApi37() {
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            lateinit var status: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activityRef = activity
                status = activity.localNetworkRequester.request(LocalNetworkPermission.PERMISSION)
            }
            if (!LocalNetworkPermission.isRequired(activityRef)) {
                // 旧系统或未达目标版本要求时直接短路已授予，绝不弹窗。
                assertEquals(PermissionLaunchStatus.ALREADY_GRANTED, status)
                assertTrue(activityRef.resultLatch.await(2, TimeUnit.SECONDS))
                val result = requireNotNull(activityRef.resultRef.get())
                assertTrue(result.allGranted)
                assertEquals(listOf(LocalNetworkPermission.PERMISSION), result.granted)
                assertFalse(waitForPermissionDialogWindow(timeoutMs = 500))
                saveScreenshot("local_network_legacy_bypass_api${Build.VERSION.SDK_INT}")
            } else {
                // 目标系统需要运行时局域网权限时走系统授权框。
                assertEquals(PermissionLaunchStatus.LAUNCHED, status)
                assertTrue("未弹出系统局域网权限对话框", clickDialogButton(ALLOW_BUTTON_SUFFIXES))
                assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
                val result = requireNotNull(activityRef.resultRef.get())
                assertTrue(result.allGranted)
                assertTrue(LocalNetworkPermission.isGranted(activityRef))
                saveScreenshot("local_network_api37_allowed")
            }
        }
    }

    @Test
    fun localNetworkPermissionDenyOnceRationaleAndPermanentlyDeniedOnApi37() {
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            scenario.onActivity { activityRef = it }
            assumeTrue("当前系统无需局域网运行时权限，跳过弹窗拒绝对照", LocalNetworkPermission.isRequired(activityRef))

            lateinit var firstStatus: PermissionLaunchStatus
            scenario.onActivity { activity ->
                firstStatus = activity.localNetworkRequester.request(LocalNetworkPermission.PERMISSION)
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, firstStatus)
            assertTrue("未找到局域网首次拒绝按钮", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val firstResult = requireNotNull(activityRef.resultRef.get())
            assertFalse(firstResult.allGranted)
            assertFalse(firstResult.hasPermanentlyDenied)
            assertEquals(listOf(LocalNetworkPermission.PERMISSION), firstResult.denied)

            // 二次申请应进入理由说明回调，确认继续后再次拒绝触发永久拒绝并可跳设置。
            lateinit var secondStatus: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activity.resetTurn()
                secondStatus = activity.localNetworkRequester.request(LocalNetworkPermission.PERMISSION)
            }
            assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, secondStatus)
            assertTrue(activityRef.rationaleLatch.await(5, TimeUnit.SECONDS))
            val rationale = requireNotNull(activityRef.rationaleRef.get())
            lateinit var proceedStatus: PermissionLaunchStatus
            scenario.onActivity {
                proceedStatus = rationale.proceed()
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, proceedStatus)
            assertTrue("未找到局域网二次拒绝按钮", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val secondResult = requireNotNull(activityRef.resultRef.get())
            assertTrue(secondResult.hasPermanentlyDenied)
            assertEquals(listOf(LocalNetworkPermission.PERMISSION), secondResult.permanentlyDenied)

            var opened = false
            scenario.onActivity { activity ->
                opened = PermissionSettings.openAppDetails(activity)
            }
            assertTrue(opened)
            assertTrue("未能跳转系统应用设置详情页，当前窗口=${currentWindowPackages()}", waitForSettingsWindow(timeoutMs = 8000))
            saveScreenshot("local_network_api37_settings")
            uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            SystemClock.sleep(500)
        }
    }

    @Test
    fun backgroundAndDestroyedHostRejectsWithoutDialog() {
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            scenario.onActivity { activityRef = it }

            scenario.moveToState(Lifecycle.State.CREATED)
            lateinit var backgroundStatus: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activity.resetTurn()
                backgroundStatus = activity.cameraRequester.request(Manifest.permission.CAMERA)
            }
            assertEquals(PermissionLaunchStatus.REJECTED_NOT_FOREGROUND, backgroundStatus)
            assertFalse(activityRef.cameraRequester.isInFlight)
            assertFalse("退到后台后不得弹出系统权限框", waitForPermissionDialogWindow(timeoutMs = 500))

            scenario.moveToState(Lifecycle.State.DESTROYED)
            lateinit var destroyedStatus: PermissionLaunchStatus
            instrumentation.runOnMainSync {
                destroyedStatus = activityRef.cameraRequester.request(Manifest.permission.CAMERA)
            }
            assertEquals(PermissionLaunchStatus.REJECTED_NOT_FOREGROUND, destroyedStatus)
            assertFalse(activityRef.cameraRequester.isInFlight)
        }
    }

    @Test
    fun inFlightDuplicateRequestReturnsIgnoredInFlight() {
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            lateinit var firstStatus: PermissionLaunchStatus
            lateinit var duplicateStatus: PermissionLaunchStatus
            var inFlightWhileActive = false
            scenario.onActivity { activity ->
                activityRef = activity
                firstStatus = activity.cameraRequester.request(Manifest.permission.CAMERA)
                inFlightWhileActive = activity.cameraRequester.isInFlight
                duplicateStatus = activity.cameraRequester.request(Manifest.permission.CAMERA)
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, firstStatus)
            assertTrue(inFlightWhileActive)
            assertEquals(PermissionLaunchStatus.IGNORED_IN_FLIGHT, duplicateStatus)

            assertTrue("未能关闭在途系统权限弹窗", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            assertFalse(activityRef.cameraRequester.isInFlight)
            saveScreenshot("in_flight_duplicate_ignored_api${Build.VERSION.SDK_INT}")
        }
    }

    @Test
    fun postNotificationsAllowDirectPath() {
        assumeTrue("通知运行时权限仅在 Android 13 及以上适用", Build.VERSION.SDK_INT >= 33)
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            lateinit var status: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activityRef = activity
                status = activity.notificationRequester.request(Manifest.permission.POST_NOTIFICATIONS)
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, status)
            assertTrue("未找到通知权限允许按钮", clickDialogButton(ALLOW_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val result = requireNotNull(activityRef.resultRef.get())
            assertTrue(result.allGranted)
            assertTrue(result.denied.isEmpty())
            assertTrue(result.permanentlyDenied.isEmpty())
            saveScreenshot("notifications_allowed_api${Build.VERSION.SDK_INT}")
        }
    }

    @Test
    fun postNotificationsDenyOnceRationaleProceedThenAllow() {
        assumeTrue("通知运行时权限仅在 Android 13 及以上适用", Build.VERSION.SDK_INT >= 33)
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            lateinit var firstStatus: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activityRef = activity
                firstStatus = activity.notificationRequester.request(Manifest.permission.POST_NOTIFICATIONS)
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, firstStatus)
            assertTrue("首次请求未弹出拒绝按钮", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val deniedOnce = requireNotNull(activityRef.resultRef.get())
            assertFalse(deniedOnce.allGranted)
            assertFalse(deniedOnce.hasPermanentlyDenied)
            assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), deniedOnce.denied)

            lateinit var secondStatus: PermissionLaunchStatus
            scenario.onActivity { activity ->
                activity.resetTurn()
                secondStatus = activity.notificationRequester.request(Manifest.permission.POST_NOTIFICATIONS)
            }
            assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, secondStatus)
            assertTrue(activityRef.rationaleLatch.await(5, TimeUnit.SECONDS))
            val rationale = requireNotNull(activityRef.rationaleRef.get())
            assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), rationale.permissions)

            lateinit var proceedStatus: PermissionLaunchStatus
            scenario.onActivity {
                proceedStatus = rationale.proceed()
            }
            assertEquals(PermissionLaunchStatus.LAUNCHED, proceedStatus)
            assertTrue("二次弹窗未找到允许按钮", clickDialogButton(ALLOW_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val finalResult = requireNotNull(activityRef.resultRef.get())
            assertTrue(finalResult.allGranted)
            saveScreenshot("notifications_rationale_allowed_api${Build.VERSION.SDK_INT}")
        }
    }

    @Test
    fun postNotificationsPermanentlyDeniedAndOpenAppDetails() {
        assumeTrue("通知运行时权限仅在 Android 13 及以上适用", Build.VERSION.SDK_INT >= 33)
        ActivityScenario.launch(HostActivity::class.java).use { scenario ->
            lateinit var activityRef: HostActivity
            scenario.onActivity { activity ->
                activityRef = activity
                assertEquals(
                    PermissionLaunchStatus.LAUNCHED,
                    activity.notificationRequester.request(Manifest.permission.POST_NOTIFICATIONS),
                )
            }
            assertTrue("首次请求未找到拒绝按钮", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            assertFalse(requireNotNull(activityRef.resultRef.get()).hasPermanentlyDenied)

            scenario.onActivity { activity ->
                activity.resetTurn()
                assertEquals(
                    PermissionLaunchStatus.AWAITING_RATIONALE,
                    activity.notificationRequester.request(Manifest.permission.POST_NOTIFICATIONS),
                )
            }
            assertTrue(activityRef.rationaleLatch.await(5, TimeUnit.SECONDS))
            val rationale = requireNotNull(activityRef.rationaleRef.get())
            scenario.onActivity {
                assertEquals(PermissionLaunchStatus.LAUNCHED, rationale.proceed())
            }
            assertTrue("二次请求未找到不再询问或拒绝按钮", clickDialogButton(DENY_BUTTON_SUFFIXES))
            assertTrue(activityRef.resultLatch.await(10, TimeUnit.SECONDS))
            val finalResult = requireNotNull(activityRef.resultRef.get())
            assertTrue(finalResult.hasPermanentlyDenied)
            assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), finalResult.permanentlyDenied)
            saveScreenshot("notifications_permanently_denied_api${Build.VERSION.SDK_INT}")

            var opened = false
            scenario.onActivity { activity ->
                opened = PermissionSettings.openAppDetails(activity)
            }
            assertTrue(opened)
            assertTrue("未能拉起应用详情设置页，当前窗口=${currentWindowPackages()}", waitForSettingsWindow(timeoutMs = 8000))
            saveScreenshot("notifications_settings_opened_api${Build.VERSION.SDK_INT}")
            uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            SystemClock.sleep(500)
        }
    }

    private fun clickDialogButton(suffixes: List<String>, timeoutMs: Long = 8000): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            for (suffix in suffixes) {
                val node = findNodeByIdSuffix(PERMISSION_PACKAGES, suffix) ?: continue
                val clicked = performClickOrTap(node)
                if (clicked) {
                    SystemClock.sleep(300)
                    return true
                }
            }
            SystemClock.sleep(150)
        }
        return false
    }

    private fun waitForPermissionDialogWindow(timeoutMs: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (hasWindowInPackages(PERMISSION_PACKAGES)) return true
            SystemClock.sleep(100)
        }
        return false
    }

    private fun waitForSettingsWindow(timeoutMs: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (hasWindowInPackages(SETTINGS_PACKAGES)) return true
            SystemClock.sleep(150)
        }
        return false
    }

    private fun hasWindowInPackages(packages: Set<String>): Boolean {
        for (window in uiAutomation.windows) {
            val pkg = window.root?.packageName?.toString()
            if (pkg in packages) return true
        }
        val activePkg = uiAutomation.rootInActiveWindow?.packageName?.toString()
        return activePkg in packages
    }

    private fun findNodeByIdSuffix(packages: Set<String>, suffix: String): AccessibilityNodeInfo? {
        val roots = ArrayList<AccessibilityNodeInfo>()
        for (window in uiAutomation.windows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() in packages) {
                roots += root
            }
        }
        uiAutomation.rootInActiveWindow?.let { active ->
            if (active.packageName?.toString() in packages) {
                roots += active
            }
        }
        for (root in roots) {
            val found = dfsFindByIdSuffix(root, suffix)
            if (found != null) return found
        }
        return null
    }

    private fun dfsFindByIdSuffix(node: AccessibilityNodeInfo, suffix: String): AccessibilityNodeInfo? {
        val id = node.viewIdResourceName
        if (id != null && id.endsWith(suffix) && node.isEnabled) {
            return node
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val match = dfsFindByIdSuffix(child, suffix)
            if (match != null) return match
        }
        return null
    }

    private fun currentWindowPackages(): Set<String> {
        val pkgs = LinkedHashSet<String>()
        for (window in uiAutomation.windows) {
            window.root?.packageName?.toString()?.let { pkgs += it }
        }
        uiAutomation.rootInActiveWindow?.packageName?.toString()?.let { pkgs += it }
        return pkgs
    }

    private fun performClickOrTap(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        val x = rect.centerX().toFloat()
        val y = rect.centerY().toFloat()
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        val up = MotionEvent.obtain(downTime, downTime + 40, MotionEvent.ACTION_UP, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        return try {
            uiAutomation.injectInputEvent(down, true) && uiAutomation.injectInputEvent(up, true)
        } finally {
            down.recycle()
            up.recycle()
        }
    }

    private fun saveScreenshot(name: String) {
        val bitmap = uiAutomation.takeScreenshot() ?: return
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "e2d-dawn-evidence").apply { mkdirs() }
        val target = File(dir, "$name.png")
        try {
            target.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        private val PERMISSION_PACKAGES = setOf(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
        )
        private val SETTINGS_PACKAGES = setOf("com.android.settings")
        private val ALLOW_BUTTON_SUFFIXES = listOf(
            ":id/permission_allow_button",
            ":id/permission_allow_foreground_only_button",
        )
        private val DENY_BUTTON_SUFFIXES = listOf(
            ":id/permission_deny_and_dont_ask_again_button",
            ":id/permission_deny_button",
        )
    }
}
