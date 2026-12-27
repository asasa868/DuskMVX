/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 相机验证页设备用例
 *
 * 虚拟相机上覆盖前后摄切换、闪光/缩放/对焦、拍照与录像落 MediaStore、Exif 方向、
 * 权限拒绝映射、零 SDK 帧分析计数，以及相机实验室页面的入口冒烟。
 */
package com.example.duskmvx.wanandroid

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class CameraLabDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val device get() = UiDevice.getInstance(instrumentation)
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity
    private var camera: DuskCamera? = null

    private fun await(timeoutMs: Long = 20000, description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(150)
        }
        throw AssertionError("等待超时：$description")
    }

    private fun stateOf(camera: DuskCamera): DuskCameraState = camera.state.value

    private fun setPermission(permission: String, granted: Boolean) {
        val action = if (granted) "grant" else "revoke"
        val descriptor = instrumentation.uiAutomation.executeShellCommand("pm " + action + " " + context.packageName + " " + permission)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { val _ = it.readBytes() }
    }

    private fun openCameraLab() {
        compose.waitUntilEvidence(15000) {
            compose.onAllNodesWithTag(WanTestTags.NAV + 0).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("更多").performClick()
        compose.onNodeWithText("相机实验室").performClick()
        compose.waitUntilEvidence(15000) {
            compose.onAllNodesWithTag(WanTestTags.CAMERA_STATE).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun permissionButton(vararg resourceIds: String) {
        val button = resourceIds.firstNotNullOfOrNull { id ->
            val selector = By.res(".*:id/" + id)
            if (device.wait(Until.hasObject(selector), 10000)) device.findObject(selector) else null
        } ?: throw AssertionError("系统权限弹窗按钮未出现：" + resourceIds.joinToString())
        button.click()
    }

    private fun allowPermission() = permissionButton("permission_allow_button", "permission_allow_foreground_only_button")
    private fun denyPermission() = permissionButton("permission_deny_button", "permission_deny_and_dont_ask_again_button")

    /** CameraX 的绑定/解绑与 LiveData 观察者必须在主线程，设备用例统一经主线程访问。 */
    private fun <T> onMain(block: () -> T): T {
        val holder = arrayOfNulls<Any?>(1)
        val failure = arrayOfNulls<Throwable>(1)
        instrumentation.runOnMainSync {
            try {
                holder[0] = block()
            } catch (error: Throwable) {
                failure[0] = error
            }
        }
        failure[0]?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return holder[0] as T
    }

    @Before fun setup() {
        try {
            // 界面自动化授权接口在低版本不存在，统一走命令行授权并排空输出流以等待退出，再轮询确认权限对目标进程生效。
            val requiredPermissions = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            requiredPermissions.forEach { permission ->
                val descriptor = instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} $permission")
                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { val _ = it.readBytes() }
            }
            await(10000, "相机与录音权限生效") {
                requiredPermissions.all { permission ->
                    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                }
            }
            scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            scenario.onActivity { activity = it }
        } catch (error: Throwable) {
            throw AssertionError("相机用例初始化失败：" + error, error)
        }
    }

    @After fun cleanup() {
        camera?.let { released -> onMain { released.release() } }
        camera = null
        if (this::scenario.isInitialized) closeScenario(compose, scenario)
    }

    private fun startCamera(): DuskCamera {
        val created = onMain { Dusk.camera().createCamera() }
        camera = created
        runBlocking { created.start(activity, DuskLens.BACK) }
        await(30000, "相机进入 READY") { stateOf(created) is DuskCameraState.Ready }
        return created
    }

    @Test
    fun photoWritesMediaStoreWithExifOrientation() {
        val current = startCamera()
        val captured = runBlocking { current.takePhoto() }
        val uri = captured.uri
        // API 29+ 走 MediaStore 的 content://；API 26–28 走应用专属目录，可能以 file:// 暴露。
        assertTrue("照片 uri 必须可读，实际 " + uri, uri.scheme == "content" || uri.scheme == "file")
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertTrue("照片应写入非空内容", bytes.size > 1024)
        val orientation = context.contentResolver.openInputStream(uri)!!.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        }
        assertTrue("Exif 方向必须已定义，实际 $orientation", orientation != ExifInterface.ORIENTATION_UNDEFINED)
    }

    @Test
    fun videoRecordsTwoSecondsToMediaStore() {
        val current = startCamera()
        onMain { current.startRecording() }
        // 等待录像状态推进到有效进度后再停录，避免模拟器冷启动或连续切镜后首帧慢于固定休眠触发无有效数据错误；
        // 低版本编码器不可用时可能永不回调进度，此处超时不抛错，统一交给结束录像暴露错误或走低版本回退。
        val waitTimeoutMs = if (Build.VERSION.SDK_INT <= 26) 6000L else 15000L
        val deadline = SystemClock.elapsedRealtime() + waitTimeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val state = stateOf(current)
            if (state is DuskCameraState.Recording && state.elapsedMs >= 1500L) break
            if (state is DuskCameraState.Error) break
            SystemClock.sleep(150L)
        }
        if (((stateOf(current) as? DuskCameraState.Recording)?.elapsedMs ?: 0L) >= 1500L) {
            SystemClock.sleep(500L)
        }
        val recorded = runCatching { runBlocking { current.stopRecording() } }
        if (Build.VERSION.SDK_INT <= 26 && recorded.isFailure) {
            // API 26 模拟器编码器可能不可用，按任务书以照片用例为准。
            return
        }
        val uri = recorded.getOrThrow().uri
        assertTrue("录像 uri 必须可读，实际 " + uri, uri.scheme == "content" || uri.scheme == "file")
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertTrue("录像应写入非空内容", bytes.size > 4096)
    }

    @Test
    fun lensFlashZoomAndFocusStayHealthy() {
        val current = startCamera()
        current.setFlash(DuskFlashMode.AUTO)
        current.setZoom(2f)
        current.focus(0.5f, 0.5f)
        current.setLens(DuskLens.FRONT)
        await(30000, "切前置后仍 READY") { stateOf(current) is DuskCameraState.Ready }
        current.setLens(DuskLens.BACK)
        await(30000, "切回后置后 READY") { stateOf(current) is DuskCameraState.Ready }
        // 缩放夹取：远超设备上限的倍率不得让状态机进入错误。
        current.setZoom(100f)
        SystemClock.sleep(300L)
        assertTrue("缩放夹取后状态应保持 READY", stateOf(current) is DuskCameraState.Ready)
    }

    @Test
    fun permissionDeniedMapsToErrorWithoutCrash() {
        val current = startCamera()
        onMain { runBlocking { current.stop() } }
        runBlocking {
            current.startWithPermission(
                requester = object : PermissionRequester {
                    override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) =
                        onResult(permissions.associateWith { PermissionStatus.DENIED })
                },
                lifecycleOwner = activity,
                lens = DuskLens.BACK,
            )
        }
        await(10000, "拒绝权限映射为 PERMISSION_DENIED") {
            (stateOf(current) as? DuskCameraState.Error)?.error == DuskCameraError.PERMISSION_DENIED
        }
    }

    @Test
    fun frameAnalyzerReceivesFramesAndStops() {
        val current = startCamera()
        val frames = AtomicInteger()
        current.setFrameAnalyzer(DuskFrameAnalyzer { frames.incrementAndGet() })
        await(15000, "收到至少一帧") { frames.get() >= 1 }
        current.setFrameAnalyzer(null)
        SystemClock.sleep(600L)
        val settled = frames.get()
        SystemClock.sleep(800L)
        assertTrue("停用后不应继续回调：$settled -> ${frames.get()}", frames.get() - settled <= 1)
    }

    @Test
    fun firstCameraPermissionGrantStartsPreview() {
        setPermission(Manifest.permission.CAMERA, false)
        openCameraLab()
        allowPermission()
        compose.waitUntilEvidence(30000) {
            compose.onAllNodes(hasText("状态：READY")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun cameraOnlyGrantRequestsAudioAndReportsDenial() {
        setPermission(Manifest.permission.RECORD_AUDIO, false)
        openCameraLab()
        compose.waitUntilEvidence(30000) {
            compose.onAllNodes(hasText("状态：READY")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("录 2 秒").performClick()
        denyPermission()
        compose.waitUntilEvidence(15000) {
            compose.onAllNodes(hasText("录音权限未获准")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun deniedCameraPermissionCanBeRetried() {
        setPermission(Manifest.permission.CAMERA, false)
        openCameraLab()
        denyPermission()
        compose.waitUntilEvidence(15000) {
            compose.onAllNodes(hasText("重试相机授权")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("重试相机授权").performClick()
        allowPermission()
        compose.waitUntilEvidence(30000) {
            compose.onAllNodes(hasText("状态：READY")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun leavingCameraPageWhilePermissionDialogIsOpenDoesNotStartPreview() {
        setPermission(Manifest.permission.CAMERA, false)
        openCameraLab()
        val allow = By.res(".*:id/permission_allow_button")
        assertTrue("相机权限弹窗应已显示", device.wait(Until.hasObject(allow), 10000))
        device.pressBack()
        device.pressBack()
        compose.waitUntilEvidence(15000) {
            compose.onAllNodesWithTag(WanTestTags.CAMERA_STATE).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun cameraLabPageOpensFromMenu() = openCameraLab()
}
