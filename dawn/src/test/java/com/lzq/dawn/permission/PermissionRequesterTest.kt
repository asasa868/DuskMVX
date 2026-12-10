/**
 * @projectName com.lzq.dawn.permission
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:36
 * @version 1.6.0
 * @description: 权限请求薄封装单元测试套件
 *
 * 使用模拟运行环境多系统版本与官方兼容委托驱动真实活动结果注册表，验证单多权限分桶、
 * 理由续行取消、在途防重、后台与销毁守卫、应用设置跳转以及局域网权限跨系统版本兼容策略。
 */
package com.lzq.dawn.permission

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.lzq.dawn.util.network.LocalNetworkPermission
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 覆盖权限请求器、设置跳转与局域网权限委托在多系统级别下的契约边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34, 37], application = Application::class, manifest = Config.NONE)
class PermissionRequesterTest {
    private val harness = PermissionDispatchHarness()

    @Before fun installHarness() {
        ActivityCompat.setPermissionCompatDelegate(harness)
    }

    @After fun clearHarnessAndHooks() {
        ActivityCompat.setPermissionCompatDelegate(null)
        TestPermissionActivity.onCreateAction = null
    }

    @Test fun singleAndMultiplePermissionsDeduplicateAndPartitionMutuallyExclusively() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.grantedPermissions += Manifest.permission.ACCESS_NETWORK_STATE
        activity.rationalePermissions += Manifest.permission.CAMERA

        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(
            onResult = { results += it },
        )
        controller.start().resume()

        val status = requester.request(
            listOf(
                Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CAMERA,
            ),
        )

        assertEquals(PermissionLaunchStatus.LAUNCHED, status)
        assertTrue(requester.isInFlight)
        assertEquals(1, harness.launchCount)
        assertArrayEquals(
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
            harness.lastInput,
        )

        activity.grantedPermissions += Manifest.permission.CAMERA
        activity.rationalePermissions.clear()
        activity.rationalePermissions += Manifest.permission.ACCESS_NETWORK_STATE
        // 模拟相机获批，但录音未获批且不再展示理由
        harness.dispatchGrants(
            activity,
            mapOf(
                Manifest.permission.CAMERA to true,
                Manifest.permission.RECORD_AUDIO to false,
            ),
        )

        assertFalse(requester.isInFlight)
        assertEquals(1, results.size)
        val result = results.single()
        assertEquals(
            listOf(
                Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
            ),
            result.requested,
        )
        assertEquals(
            listOf(Manifest.permission.ACCESS_NETWORK_STATE, Manifest.permission.CAMERA),
            result.granted,
        )
        assertTrue(result.denied.isEmpty())
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), result.permanentlyDenied)
        assertFalse(result.allGranted)
        assertTrue(result.hasPermanentlyDenied)

        assertThrows(UnsupportedOperationException::class.java) {
            @Suppress("UNCHECKED_CAST")
            (result.granted as MutableList<String>).add("非法权限")
        }
    }

    @Test fun alreadyGrantedPermissionsShortCircuitWithoutLaunchingSystemDialog() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.grantedPermissions += Manifest.permission.CAMERA

        var rationaleCalls = 0
        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(
            onRationale = { rationaleCalls++ },
            onResult = { results += it },
        )
        controller.start().resume()

        val status = requester.request(Manifest.permission.CAMERA)

        assertEquals(PermissionLaunchStatus.ALREADY_GRANTED, status)
        assertFalse(requester.isInFlight)
        assertEquals(0, harness.launchCount)
        assertEquals(0, rationaleCalls)
        assertTrue(results.single().allGranted)
        assertEquals(listOf(Manifest.permission.CAMERA), results.single().granted)
    }

    @Test fun rationaleCallbackSupportsProceedAndCancelPaths() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.rationalePermissions += Manifest.permission.CAMERA

        var capturedHandle: PermissionRationaleRequest? = null
        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(
            onRationale = { capturedHandle = it },
            onResult = { results += it },
        )
        controller.start().resume()

        // 1. 先走解释理由后取消路径
        val cancelFlowStatus = requester.request(Manifest.permission.CAMERA)
        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, cancelFlowStatus)
        assertTrue(requester.isInFlight)
        assertEquals(listOf(Manifest.permission.CAMERA), capturedHandle?.permissions)

        capturedHandle!!.cancel()
        assertFalse(requester.isInFlight)
        assertEquals(0, harness.launchCount)
        assertEquals(1, results.size)
        assertFalse(results.last().allGranted)
        assertFalse(results.last().hasPermanentlyDenied)
        assertEquals(listOf(Manifest.permission.CAMERA), results.last().denied)

        // 2. 再走解释理由后继续调起系统请求路径
        capturedHandle = null
        val proceedFlowStatus = requester.request(Manifest.permission.CAMERA)
        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, proceedFlowStatus)
        val launchStatus = capturedHandle!!.proceed()
        assertEquals(PermissionLaunchStatus.LAUNCHED, launchStatus)
        assertEquals(1, harness.launchCount)

        activity.grantedPermissions += Manifest.permission.CAMERA
        harness.dispatchGrants(activity, mapOf(Manifest.permission.CAMERA to true))
        assertFalse(requester.isInFlight)
        assertEquals(2, results.size)
        assertTrue(results.last().allGranted)
    }

    @Test fun fragmentHostSupportsRegistrationLaunchDetachRejectionAndDestroyCleanup() {
        val activityController = Robolectric.buildActivity(TestPermissionActivity::class.java).setup()
        val activity = activityController.get()
        activity.rationalePermissions += Manifest.permission.CAMERA

        val fragment = TestPermissionFragment()
        activity.supportFragmentManager.beginTransaction()
            .add(android.R.id.content, fragment)
            .commitNow()

        var rationaleHandle: PermissionRationaleRequest? = null
        fragment.onRationale = { rationaleHandle = it }
        val results = mutableListOf<PermissionResult>()
        fragment.onResult = { results += it }

        val status = fragment.requester.request(Manifest.permission.CAMERA)
        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, status)
        assertEquals(PermissionLaunchStatus.LAUNCHED, rationaleHandle!!.proceed())

        activity.grantedPermissions += Manifest.permission.CAMERA
        harness.dispatchGrants(activity, mapOf(Manifest.permission.CAMERA to true))
        assertTrue(results.single().allGranted)

        // 摘除片段后变为未附加状态，不可再发起弹窗
        activity.supportFragmentManager.beginTransaction().remove(fragment).commitNow()
        assertEquals(
            PermissionLaunchStatus.REJECTED_NOT_FOREGROUND,
            fragment.requester.request(Manifest.permission.RECORD_AUDIO),
        )
        assertFalse(fragment.requester.isInFlight)
    }

    @Test fun activityRecreationStillDeliversPendingSystemPermissionResult() {
        val results = mutableListOf<PermissionResult>()
        lateinit var currentRequester: PermissionRequester
        TestPermissionActivity.onCreateAction = { activity ->
            currentRequester = activity.registerPermissionRequester(onResult = { results += it })
        }

        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).setup()
        assertEquals(PermissionLaunchStatus.LAUNCHED, currentRequester.request(Manifest.permission.CAMERA))

        // 重建后只由新界面注册器承接真实内置结果注册表的投递
        results.clear()
        val recreated = controller.recreate().get()
        recreated.grantedPermissions += Manifest.permission.CAMERA
        harness.dispatchGrants(recreated, mapOf(Manifest.permission.CAMERA to true))

        assertEquals(1, results.size)
        assertTrue(results.single().allGranted)
        assertEquals(listOf(Manifest.permission.CAMERA), results.single().granted)
    }

    @Test fun neg01BlankOrEmptyPermissionInputsAreRejected() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        val requester = activity.registerPermissionRequester { }
        controller.start().resume()

        assertThrows(IllegalArgumentException::class.java) { requester.request("") }
        assertThrows(IllegalArgumentException::class.java) { requester.request("   ") }
        assertThrows(IllegalArgumentException::class.java) { requester.request(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            requester.request(listOf(Manifest.permission.CAMERA, "  "))
        }
        assertFalse(requester.isInFlight)
    }

    @Test fun neg02BackgroundAndMainThreadChecksRejectIllegalCalls() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        val requester = activity.registerPermissionRequester { }

        // 创建态尚未进入启动态，禁止弹窗
        assertEquals(
            PermissionLaunchStatus.REJECTED_NOT_FOREGROUND,
            requester.request(Manifest.permission.CAMERA),
        )
        assertFalse(requester.isInFlight)

        controller.start().resume()
        controller.pause().stop()
        assertEquals(
            PermissionLaunchStatus.REJECTED_NOT_FOREGROUND,
            requester.request(Manifest.permission.CAMERA),
        )
        assertEquals(0, harness.launchCount)

        // 正在结束的活动同样拒绝弹窗
        controller.start().resume()
        activity.finish()
        assertEquals(
            PermissionLaunchStatus.REJECTED_NOT_FOREGROUND,
            requester.request(Manifest.permission.CAMERA),
        )

        // 非主线程注册与发起请求同步拒绝
        val executor = Executors.newSingleThreadExecutor()
        try {
            val registerError = executor.submit<Throwable?> {
                runCatching { activity.registerPermissionRequester { } }.exceptionOrNull()
            }.get()
            val requestError = executor.submit<Throwable?> {
                runCatching { requester.request(Manifest.permission.CAMERA) }.exceptionOrNull()
            }.get()
            assertTrue(registerError is IllegalStateException)
            assertTrue(requestError is IllegalStateException)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun neg03InFlightRequestsAreIgnoredAndLateRegistrationThrows() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.rationalePermissions += Manifest.permission.CAMERA

        var rationaleHandle: PermissionRationaleRequest? = null
        val requester = activity.registerPermissionRequester(
            onRationale = { rationaleHandle = it },
            onResult = { },
        )
        controller.start().resume()

        // 启动后才注册必须透传框架状态异常
        assertThrows(IllegalStateException::class.java) {
            activity.registerPermissionRequester { }
        }

        // 1. 等待理由说明阶段重复发起被忽略
        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, requester.request(Manifest.permission.CAMERA))
        assertEquals(PermissionLaunchStatus.IGNORED_IN_FLIGHT, requester.request(Manifest.permission.RECORD_AUDIO))
        assertEquals(0, harness.launchCount)

        // 2. 系统弹窗等待结果阶段重复发起被忽略
        assertEquals(PermissionLaunchStatus.LAUNCHED, rationaleHandle!!.proceed())
        assertEquals(PermissionLaunchStatus.IGNORED_IN_FLIGHT, requester.request(Manifest.permission.RECORD_AUDIO))
        assertEquals(1, harness.launchCount)
    }

    @Test fun neg04ProceedWhileBackgroundedAbortsAndReleasesInFlightLock() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.rationalePermissions += Manifest.permission.CAMERA

        var handle: PermissionRationaleRequest? = null
        val requester = activity.registerPermissionRequester(
            onRationale = { handle = it },
            onResult = { },
        )
        controller.start().resume()

        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, requester.request(Manifest.permission.CAMERA))
        controller.pause().stop()

        val status = handle!!.proceed()
        assertEquals(PermissionLaunchStatus.REJECTED_NOT_FOREGROUND, status)
        assertFalse(requester.isInFlight)
        assertEquals(0, harness.launchCount)
    }

    @Test fun neg05RepeatedRationaleHandleCallsAndDestroyStayIdempotent() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.rationalePermissions += Manifest.permission.CAMERA

        var handle: PermissionRationaleRequest? = null
        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(
            onRationale = { handle = it },
            onResult = { results += it },
        )
        controller.start().resume()

        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, requester.request(Manifest.permission.CAMERA))
        handle!!.cancel()
        handle!!.cancel()
        assertEquals(PermissionLaunchStatus.IGNORED_IN_FLIGHT, handle!!.proceed())
        assertEquals(1, results.size)

        // 重新发起并挂在等待理由阶段，随后销毁宿主验证自动清理且不崩溃
        handle = null
        assertEquals(PermissionLaunchStatus.AWAITING_RATIONALE, requester.request(Manifest.permission.CAMERA))
        controller.pause().stop().destroy()

        assertFalse(requester.isInFlight)
        assertEquals(Lifecycle.State.DESTROYED, activity.lifecycle.currentState)
        assertEquals(PermissionLaunchStatus.REJECTED_NOT_FOREGROUND, handle!!.proceed())
        handle!!.cancel()
        assertEquals(1, results.size)
        assertEquals(PermissionLaunchStatus.REJECTED_NOT_FOREGROUND, requester.request(Manifest.permission.CAMERA))
    }

    @Test
    @Config(sdk = [26, 34])
    fun neg06LocalNetworkPermissionBypassesDialogOnOlderAndroidVersions() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        activity.customTargetSdk = 37

        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(
            onRationale = { error("旧系统不应触发局域网权限理由回调") },
            onResult = { results += it },
        )
        controller.start().resume()

        val status = requester.request(LocalNetworkPermission.PERMISSION)
        assertEquals(PermissionLaunchStatus.ALREADY_GRANTED, status)
        assertEquals(0, harness.launchCount)
        assertTrue(activity.checkedPermissions.isEmpty())
        assertTrue(results.single().allGranted)
        assertEquals(listOf(LocalNetworkPermission.PERMISSION), results.single().granted)
    }

    @Test
    @Config(sdk = [37])
    fun neg06LocalNetworkPermissionRespectsTargetSdkAndFullLifecycleOnAndroid17() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()

        // 1. 目标版本三十六保持旧兼容直通语义
        activity.customTargetSdk = 36
        val results = mutableListOf<PermissionResult>()
        var rationaleHandle: PermissionRationaleRequest? = null
        val requester = activity.registerPermissionRequester(
            onRationale = { rationaleHandle = it },
            onResult = { results += it },
        )
        controller.start().resume()

        assertEquals(
            PermissionLaunchStatus.ALREADY_GRANTED,
            requester.request(LocalNetworkPermission.PERMISSION),
        )
        assertTrue(activity.checkedPermissions.isEmpty())
        assertEquals(0, harness.launchCount)

        // 2. 目标版本三十七走真实局域网权限请求、理由、拒绝、授予与撤销重检
        activity.customTargetSdk = 37
        assertEquals(
            PermissionLaunchStatus.LAUNCHED,
            requester.request(LocalNetworkPermission.PERMISSION),
        )
        assertTrue(LocalNetworkPermission.PERMISSION in activity.checkedPermissions)

        // 首次拒绝且系统允许继续提示理由，只归入可重试拒绝
        activity.rationalePermissions += LocalNetworkPermission.PERMISSION
        harness.dispatchGrants(activity, mapOf(LocalNetworkPermission.PERMISSION to false))
        assertEquals(listOf(LocalNetworkPermission.PERMISSION), results.last().denied)
        assertFalse(results.last().hasPermanentlyDenied)

        // 二次请求先回调理由说明，确认后允许授权
        assertEquals(
            PermissionLaunchStatus.AWAITING_RATIONALE,
            requester.request(LocalNetworkPermission.PERMISSION),
        )
        assertEquals(PermissionLaunchStatus.LAUNCHED, rationaleHandle!!.proceed())
        activity.grantedPermissions += LocalNetworkPermission.PERMISSION
        activity.rationalePermissions.clear()
        harness.dispatchGrants(activity, mapOf(LocalNetworkPermission.PERMISSION to true))
        assertTrue(results.last().allGranted)

        // 模拟权限被用户撤销后再次请求，重新拉起请求并落入永久拒绝
        activity.grantedPermissions.clear()
        assertEquals(
            PermissionLaunchStatus.LAUNCHED,
            requester.request(LocalNetworkPermission.PERMISSION),
        )
        harness.dispatchGrants(activity, mapOf(LocalNetworkPermission.PERMISSION to false))
        assertTrue(results.last().hasPermanentlyDenied)
        assertEquals(listOf(LocalNetworkPermission.PERMISSION), results.last().permanentlyDenied)
    }

    @Test fun neg07FirstDenialStaysRetryableWhileNoLongerShowRationaleMarksPermanentlyDenied() {
        val controller = Robolectric.buildActivity(TestPermissionActivity::class.java).create()
        val activity = controller.get()
        val results = mutableListOf<PermissionResult>()
        val requester = activity.registerPermissionRequester(onResult = { results += it })
        controller.start().resume()

        // 首次弹窗被拒但仍允许理由提示
        requester.request(Manifest.permission.CAMERA)
        activity.rationalePermissions += Manifest.permission.CAMERA
        harness.dispatchGrants(activity, mapOf(Manifest.permission.CAMERA to false))

        assertEquals(listOf(Manifest.permission.CAMERA), results.last().denied)
        assertTrue(results.last().permanentlyDenied.isEmpty())
        assertFalse(results.last().hasPermanentlyDenied)

        // 再次被拒且不再允许展示理由，落入永久拒绝
        requester.request(Manifest.permission.CAMERA)
        activity.rationalePermissions.clear()
        harness.dispatchGrants(activity, mapOf(Manifest.permission.CAMERA to false))

        assertTrue(results.last().denied.isEmpty())
        assertEquals(listOf(Manifest.permission.CAMERA), results.last().permanentlyDenied)
        assertTrue(results.last().hasPermanentlyDenied)
    }

    @Test fun neg08PermissionSettingsIntentFlagsAndLaunchFailuresAreSafe() {
        val activity = Robolectric.buildActivity(TestPermissionActivity::class.java).get()
        val application = RuntimeEnvironment.getApplication()

        val activityIntent = PermissionSettings.createAppDetailsIntent(activity)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, activityIntent.action)
        assertEquals("package:${activity.packageName}", activityIntent.data.toString())
        assertEquals(0, activityIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)

        val appIntent = PermissionSettings.createAppDetailsIntent(application)
        assertNotNull(appIntent.data)
        assertTrue((appIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        var startedIntent: Intent? = null
        val successContext = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent?) {
                startedIntent = intent
            }
        }
        assertTrue(PermissionSettings.openAppDetails(successContext))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, startedIntent?.action)

        val blankPackageContext = object : ContextWrapper(activity) {
            override fun getPackageName(): String = "  "
        }
        assertFalse(PermissionSettings.openAppDetails(blankPackageContext))

        val missingActivityContext = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent?) {
                throw ActivityNotFoundException("无匹配设置页面")
            }
        }
        assertFalse(PermissionSettings.openAppDetails(missingActivityContext))

        val securityDeniedContext = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent?) {
                throw SecurityException("禁止跨进程跳转")
            }
        }
        assertFalse(PermissionSettings.openAppDetails(securityDeniedContext))
    }

    private class PermissionDispatchHarness : ActivityCompat.PermissionCompatDelegate {
        var lastRequestCode: Int? = null
        var lastInput: Array<String>? = null
        var launchCount: Int = 0

        override fun requestPermissions(
            activity: Activity,
            permissions: Array<String>,
            requestCode: Int,
        ): Boolean {
            lastRequestCode = requestCode
            lastInput = permissions.copyOf()
            launchCount++
            return true
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onActivityResult(
            activity: Activity,
            requestCode: Int,
            resultCode: Int,
            data: Intent?,
        ): Boolean = false

        fun dispatchGrants(activity: FragmentActivity, grants: Map<String, Boolean>) {
            val code = checkNotNull(lastRequestCode) { "尚未发起系统权限请求" }
            val permissions = lastInput ?: grants.keys.toTypedArray()
            lastRequestCode = null
            val grantResults = IntArray(permissions.size) { index ->
                if (grants[permissions[index]] == true) {
                    PackageManager.PERMISSION_GRANTED
                } else {
                    PackageManager.PERMISSION_DENIED
                }
            }
            @Suppress("DEPRECATION")
            activity.onRequestPermissionsResult(code, permissions, grantResults)
        }
    }

    class TestPermissionActivity : FragmentActivity() {
        val grantedPermissions = mutableSetOf<String>()
        val rationalePermissions = mutableSetOf<String>()
        val checkedPermissions = mutableListOf<String>()
        var customTargetSdk: Int? = null

        override fun getApplicationInfo(): ApplicationInfo {
            val base = super.getApplicationInfo()
            val overrideSdk = customTargetSdk ?: return base
            return ApplicationInfo(base).apply { targetSdkVersion = overrideSdk }
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            onCreateAction?.invoke(this)
        }

        override fun checkPermission(permission: String, pid: Int, uid: Int): Int {
            checkedPermissions += permission
            return if (permission in grantedPermissions) {
                PackageManager.PERMISSION_GRANTED
            } else {
                PackageManager.PERMISSION_DENIED
            }
        }

        override fun shouldShowRequestPermissionRationale(permission: String): Boolean {
            return permission in rationalePermissions
        }

        companion object {
            var onCreateAction: ((TestPermissionActivity) -> Unit)? = null
        }
    }

    class TestPermissionFragment : Fragment() {
        lateinit var requester: PermissionRequester
            private set
        var onRationale: ((PermissionRationaleRequest) -> Unit)? = null
        var onResult: (PermissionResult) -> Unit = {}

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            requester = registerPermissionRequester(
                onRationale = { request -> onRationale?.invoke(request) ?: request.proceed() },
                onResult = { result -> onResult(result) },
            )
        }
    }
}
