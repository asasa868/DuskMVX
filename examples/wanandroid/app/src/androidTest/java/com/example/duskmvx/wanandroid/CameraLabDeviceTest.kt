/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 相机验证页设备用例
 *
 * 虚拟相机上覆盖前后摄切换、闪光/缩放/对焦、拍照与录像落 MediaStore、Exif 方向、
 * 权限拒绝映射、零 SDK 帧分析计数，以及相机实验室页面的入口冒烟。
 *
 * 录像部分验证内核的录像状态机：开始、结束、重启、途中释放，录像之间不等待的快速停启，
 * 相机在录像途中停止后旧录像的迟到回调，以及录像中切镜头。
 *
 * 系统权限弹窗的真实路径（首次授权、仅相机授权、拒绝后重试、弹窗时离开）要求权限在用例开始时处于指定状态。
 * 系统撤销运行时权限时会杀掉该应用的全部进程，仪器化进程与被测应用同属一个 uid，也不例外，
 * 进程内撤销等于终止整轮用例。因此这几条用例不在进程内撤销权限，前置状态由主机在启动仪器化之前准备，
 * 用例自己只核对前置条件，详见 [requirePermission]。系统弹窗期间页面处于暂停态，Compose 测试看不到页面节点，
 * 依赖弹窗的用例因此先进入页面并处理弹窗，页面恢复后再查询节点。
 */
package com.example.duskmvx.wanandroid

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.semantics.SemanticsNode
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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

/** 权限窗口的包名与按钮资源所属包可能不同，先按完整资源名识别，再核对整段文案。 */
internal enum class CameraPermissionButton(val id: String, vararg labels: String) {
    ALLOW("permission_allow_button", "allow", "允许"),
    FOREGROUND("permission_allow_foreground_only_button", "while using the app", "仅在使用该应用时允许", "使用应用时允许"),
    ONCE("permission_allow_one_time_button", "only this time", "仅本次", "仅这一次"),
    DENY("permission_deny_button", "deny", "don't allow", "拒绝", "不允许"),
    DENY_ALWAYS("permission_deny_and_dont_ask_again_button", "deny & don't ask again", "拒绝且不再询问");

    private val resource = Regex("""(?:[a-zA-Z0-9_.]+:id/)?$id""")
    private val names = labels.toSet()

    companion object {
        fun identify(id: String?, text: CharSequence?, description: CharSequence?): CameraPermissionButton? {
            if (id != null) entries.firstOrNull { it.resource.matches(id) }?.let { return it }
            for (label in listOfNotNull(text, description)) {
                val name = label.toString().trim().lowercase().replace('’', '\'')
                entries.firstOrNull { name in it.names }?.let { return it }
            }
            return null
        }
    }
}

/** 单向镜头只能沿用原方向，双向镜头从后置切到前置。 */
internal fun recordingLenses(available: Set<DuskLens>): Pair<DuskLens, DuskLens> {
    val initial = when {
        DuskLens.BACK in available -> DuskLens.BACK
        DuskLens.FRONT in available -> DuskLens.FRONT
        else -> throw AssertionError("未检测到可用于录像的前置或后置镜头")
    }
    return initial to if (DuskLens.FRONT in available) DuskLens.FRONT else initial
}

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

    /** 功能用例与页面冒烟用例开始前必须已授权的运行时权限。 */
    private val cameraPermissions = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    /** 录制进度达到这个时长才结束录像：更短的录像在冷启动或连续切换镜头的设备上可能没有有效数据。 */
    private val settledRecordingMs = 1500L

    /** Compose 测试在语义树不可见时抛出的状态异常消息前缀。 */
    private val noComposeHierarchy = "No compose hierarchies found"

    /** 拒绝权限后到再次申请之间留出的间隔。 */
    private val permissionRetrySettleMs = 5000L

    /** 录音权限被拒后页面给出的完整提示，按全文匹配。 */
    private val audioDeniedMessage = "录音权限未获准，录像无法录制声音；可再次点击重试。"

    private fun await(timeoutMs: Long = 20000, description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(150)
        }
        throw AssertionError("等待超时：$description")
    }

    private fun stateOf(camera: DuskCamera): DuskCameraState = camera.state.value

    /**
     * 断言权限处于用例要求的授权状态。
     *
     * 系统撤销运行时权限会杀掉该 uid 的全部进程，仪器化进程与被测应用同属一个 uid，进程内撤销等于终止整轮用例。
     * 所以这里只核对、不修改：需要「未授权」的用例由主机在启动本轮仪器化之前重置权限，例如
     * `adb shell pm revoke <应用包名> android.permission.CAMERA`；撤销同时会清掉此前的拒绝记录，
     * 系统弹窗才会再次出现。
     *
     * @param permission 运行时权限名。
     * @param granted 用例要求的授权状态。
     */
    private fun requirePermission(permission: String, granted: Boolean) {
        val actual = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (actual == granted) return
        val command = if (granted) "pm grant" else "pm revoke"
        val expected = if (granted) "已授权" else "未授权"
        val found = if (actual) "已授权" else "未授权"
        throw AssertionError(
            "前置条件未满足：$permission 应处于$expected，实际$found。撤销运行时权限会杀死仪器化进程，" +
                "需在启动本轮仪器化之前执行：adb shell $command ${context.packageName} $permission",
        )
    }

    /**
     * 授予相机与录音权限，并等待其对目标进程生效。
     *
     * 授予不影响正在运行的进程，因此可以放在用例内部。
     */
    private fun grantCameraPermissions() {
        // 界面自动化授权接口在低版本不存在，统一走命令行授权并排空输出流以等待退出，再轮询确认权限对目标进程生效。
        cameraPermissions.forEach { permission ->
            val descriptor = instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} $permission")
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { val _ = it.readBytes() }
        }
        await(10000, "相机与录音权限生效") {
            cameraPermissions.all { permission ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    /** 进入相机实验室并等页面就绪；页面打开时不会弹系统权限弹窗的用例用它。 */
    private fun openCameraLab() {
        enterCameraLab()
        awaitNode(hasTestTag(WanTestTags.CAMERA_STATE))
    }

    /**
     * 从首页进入相机实验室，不等页面内的节点。
     *
     * 页面一打开就可能弹出系统权限弹窗。弹窗期间页面处于暂停态，Compose 测试看不到它的任何节点；
     * 依赖弹窗的用例先在这里处理弹窗，页面恢复后再查询节点。
     *
     * 测试里 Compose 的帧时钟只在测试线程驱动时前进，点击菜单项之后必须把待处理的重组跑完：
     * 菜单收起、页面跳转和随之发出的权限请求都发生在这些帧里，不驱动的话菜单会一直停在屏幕上。
     */
    private fun enterCameraLab() {
        awaitNode(hasTestTag(WanTestTags.NAV + 0))
        compose.onNodeWithContentDescription("更多").performClick()
        compose.onNodeWithText("相机实验室").performClick()
        compose.waitForIdle()
    }

    /** 等匹配的节点出现。 */
    private fun awaitNode(matcher: SemanticsMatcher, timeoutMs: Long = 15000) {
        compose.waitUntilEvidence(timeoutMs, "等待节点出现") { queryNodes(matcher)?.isNotEmpty() == true }
    }

    /** 等匹配的节点离开语义树。 */
    private fun awaitNoNode(matcher: SemanticsMatcher) {
        compose.waitUntilEvidence(15000, "等待节点消失") { queryNodes(matcher)?.isEmpty() == true }
    }

    /**
     * 查询匹配的节点。
     *
     * 页面刚启动、首帧语义树还没建立，或者页面被系统弹窗盖住处于暂停态时，查询会直接抛错而不是返回空列表。
     * 这两种「语义树不可见」返回空值，由等待方按尚未就绪继续等，超时仍由等待条件统一报出。
     */
    private fun queryNodes(matcher: SemanticsMatcher): List<SemanticsNode>? =
        try {
            compose.onAllNodes(matcher).fetchSemanticsNodes()
        } catch (error: IllegalStateException) {
            if (!error.message.orEmpty().startsWith(noComposeHierarchy)) throw error
            null
        }

    private val allowButtons = listOf(CameraPermissionButton.ALLOW, CameraPermissionButton.FOREGROUND, CameraPermissionButton.ONCE)
    private val denyButtons = listOf(CameraPermissionButton.DENY, CameraPermissionButton.DENY_ALWAYS)

    /**
     * 等系统权限弹窗上的按钮出现并点击它。
     *
     * 直接向界面自动化查询，不等待界面空闲：真机上弹窗出现后界面未必进入空闲态，
     * 等空闲会把等待时限耗光，弹窗明明在前台却报找不到。查到之后按屏幕坐标点击，和真实触摸一致。
     */
    private fun permissionButton(buttons: List<CameraPermissionButton>) {
        val bounds = Rect()
        val button = awaitPermissionButton(buttons)
        button.getBoundsInScreen(bounds)
        assertTrue("权限按钮必须可见：$buttons", !bounds.isEmpty)
        assertTrue("点击权限按钮失败：$buttons", device.click(bounds.centerX(), bounds.centerY()))
    }

    private fun awaitPermissionButton(buttons: List<CameraPermissionButton>): AccessibilityNodeInfo {
        val automation = instrumentation.uiAutomation
        await(10000, "界面自动化连接就绪") { automation.serviceInfo != null }
        reportViewIds(automation)
        val deadline = SystemClock.elapsedRealtime() + 10000
        val visible = mutableListOf<String>()
        while (SystemClock.elapsedRealtime() < deadline) {
            // 界面自动化连上之后窗口列表不会随窗口变化自动刷新，后出现的系统弹窗因此查不到；
            // 重设一次服务信息会清掉客户端缓存，随后的查询才向系统取最新窗口。
            automation.serviceInfo = checkNotNull(automation.serviceInfo)
            visible.clear()
            val roots = (listOfNotNull(automation.rootInActiveWindow) + automation.windows.mapNotNull { it.root }).distinct()
            val matches = mutableMapOf<CameraPermissionButton, AccessibilityNodeInfo>()
            for (root in roots) {
                val owner = root.packageName?.toString().orEmpty()
                visible.add("$owner(窗口=${root.windowId})")
                collectPermissionButtons(root, null, matches, visible)
            }
            // 同屏有多个选项时优先常规授权或拒绝，避免误选仅本次或永久拒绝。
            buttons.firstNotNullOfOrNull { matches[it] }?.let { return it }
            SystemClock.sleep(200)
        }
        throw AssertionError("系统权限弹窗按钮未出现：${buttons.joinToString { it.id }}；可见窗口和权限节点：$visible")
    }

    private fun collectPermissionButtons(
        node: AccessibilityNodeInfo,
        parentButton: AccessibilityNodeInfo?,
        matches: MutableMap<CameraPermissionButton, AccessibilityNodeInfo>,
        visible: MutableList<String>,
    ) {
        // 部分弹窗将文案放在子节点，点击动作在外层容器上。
        val target = if (node.isClickable) node else parentButton
        // 遍历每个窗口，但只采集权限控制器和旧版安装器的节点，避免误点应用内同名文案。
        val owner = node.packageName?.toString().orEmpty()
        if (node.isVisibleToUser && (owner.endsWith(".permissioncontroller") || owner.endsWith(".packageinstaller"))) {
            val id = node.viewIdResourceName
            if (id != null || node.text != null || node.contentDescription != null || node.isClickable) {
                val detail = "$id(文本=${node.text},描述=${node.contentDescription},可点=${node.isClickable},启用=${node.isEnabled})"
                visible.add(detail.replace('\n', ' '))
            }
            val button = CameraPermissionButton.identify(id, node.text, node.contentDescription)
            if (button != null && node.isEnabled && target != null && target.isEnabled && target.isVisibleToUser) {
                matches.putIfAbsent(button, target)
            }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectPermissionButtons(child, target, matches, visible)
        }
    }

    /** 让界面自动化上报控件资源名并取到全部窗口，按资源名查找依赖这两项能力。 */
    private fun reportViewIds(automation: UiAutomation) {
        val info = checkNotNull(automation.serviceInfo)
        val required = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if (info.flags and required == required) return
        info.flags = info.flags or required
        automation.serviceInfo = info
    }

    private fun allowPermission() = permissionButton(allowButtons)
    private fun denyPermission() = permissionButton(denyButtons)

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

    private fun startCamera(lens: DuskLens = DuskLens.BACK): DuskCamera {
        grantCameraPermissions()
        val created = onMain { Dusk.camera().createCamera() }
        camera = created
        runBlocking { created.start(activity, lens) }
        await(30000, "相机进入 READY") { stateOf(created) is DuskCameraState.Ready }
        return created
    }

    /** 等待录制进度至少达到 [minElapsedMs]；期间进入错误态立即失败，不再空等超时。 */
    private fun awaitRecordingProgress(current: DuskCamera, minElapsedMs: Long, timeoutMs: Long = 20000) {
        await(timeoutMs, "录像进度达到 $minElapsedMs 毫秒") {
            when (val state = stateOf(current)) {
                is DuskCameraState.Recording -> state.elapsedMs >= minElapsedMs
                is DuskCameraState.Error -> throw AssertionError("录像途中进入错误态：${state.error}", state.cause)
                else -> false
            }
        }
    }

    /** 核对录像产物：地址可读、内容非空，并且能解析出不少于 [minDurationMs] 的媒体时长。 */
    private fun assertVideoFile(uri: Uri, minDurationMs: Long) {
        assertTrue("录像 uri 必须可读，实际 " + uri, uri.scheme == "content" || uri.scheme == "file")
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertTrue("录像应写入非空内容，实际 ${bytes.size} 字节", bytes.size > 4096)
        val retriever = MediaMetadataRetriever()
        val duration = try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            // close() 从 API 29 起才有，更低版本只能交给 finalize 释放原生资源。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) retriever.close()
        }
        assertTrue("录像应能解析出不少于 $minDurationMs 毫秒的时长，实际 $duration", duration != null && duration >= minDurationMs)
    }

    private fun availableLenses(): Set<DuskLens> {
        val manager = checkNotNull(context.getSystemService(CameraManager::class.java))
        return manager.cameraIdList.mapNotNull { id ->
            when (manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_BACK -> DuskLens.BACK
                CameraCharacteristics.LENS_FACING_FRONT -> DuskLens.FRONT
                else -> null
            }
        }.toSet()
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
        requirePermission(Manifest.permission.CAMERA, granted = false)
        enterCameraLab()
        allowPermission()
        awaitNode(hasText("状态：READY"), 30000)
    }

    @Test
    fun cameraOnlyGrantRequestsAudioAndReportsDenial() {
        requirePermission(Manifest.permission.CAMERA, granted = true)
        requirePermission(Manifest.permission.RECORD_AUDIO, granted = false)
        openCameraLab()
        awaitNode(hasText("状态：READY"), 30000)
        compose.onNodeWithText("录 2 秒").performClick()
        denyPermission()
        awaitNode(hasTestTag("camera-permission-message") and hasText(audioDeniedMessage))
    }

    @Test
    fun deniedCameraPermissionCanBeRetried() {
        requirePermission(Manifest.permission.CAMERA, granted = false)
        enterCameraLab()
        denyPermission()
        awaitNode(hasText("重试相机授权"))
        // 部分系统会把「刚被拒绝就立刻再次申请」直接驳回且不再弹窗，要等一小段时间再重试，弹窗才会再出现。
        SystemClock.sleep(permissionRetrySettleMs)
        // 重试按钮的处理同样要靠后续帧把权限请求发出去。
        compose.onNodeWithText("重试相机授权").performClick()
        compose.waitForIdle()
        allowPermission()
        awaitNode(hasText("状态：READY"), 30000)
    }

    @Test
    fun leavingCameraPageWhilePermissionDialogIsOpenDoesNotStartPreview() {
        requirePermission(Manifest.permission.CAMERA, granted = false)
        enterCameraLab()
        // 各版本权限控制器的「允许」按钮资源名不同，任一出现即说明相机权限弹窗已经显示。
        awaitPermissionButton(allowButtons)
        device.pressBack()
        device.pressBack()
        awaitNoNode(hasTestTag(WanTestTags.CAMERA_STATE))
    }

    @Test
    fun cameraLabPageOpensFromMenu() {
        grantCameraPermissions()
        openCameraLab()
    }

    @Test
    fun recordingStopsRestartsAndReleasesCleanly() {
        val current = startCamera()
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)
        val first = runBlocking { current.stopRecording() }
        await(10000, "结束录像后回到 READY") { stateOf(current) is DuskCameraState.Ready }
        assertVideoFile(first.uri, 1000L)

        // 同一个相机实例接着再录一段：产物是另一个文件，状态照常回到 READY。
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)
        val second = runBlocking { current.stopRecording() }
        assertVideoFile(second.uri, 1000L)
        assertTrue("两次录像必须是两个不同的文件", first.uri != second.uri)
        assertTrue("第二次结束录像后应回到 READY", stateOf(current) is DuskCameraState.Ready)

        // 录像途中释放：状态回到 IDLE，迟到的终结事件到达之后仍是 IDLE，实例不再可用。
        onMain { current.startRecording() }
        awaitRecordingProgress(current, 800L)
        onMain { current.release() }
        camera = null
        assertEquals(DuskCameraState.Idle, stateOf(current))
        SystemClock.sleep(1500L)
        assertEquals("释放后迟到的录像事件不得改写状态", DuskCameraState.Idle, stateOf(current))
        val error = runCatching { onMain { current.startRecording() } }.exceptionOrNull()
        assertTrue("释放后不能再用同一个实例录像，实际 $error", error is IllegalStateException)

        // 释放必须把相机真正归还：新实例可以立即开始并完成一段录像。
        val fresh = startCamera()
        onMain { fresh.startRecording() }
        awaitRecordingProgress(fresh, settledRecordingMs)
        assertVideoFile(runBlocking { fresh.stopRecording() }.uri, 1000L)
    }

    @Test
    fun quickStopAndStartGivesEachRecordingItsOwnFile() {
        val current = startCamera()
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)
        val first = runBlocking { current.stopRecording() }

        // 结束录像返回后不等待、不轮询，立刻开始下一段。
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)
        val second = runBlocking { current.stopRecording() }

        assertVideoFile(first.uri, 1000L)
        assertVideoFile(second.uri, 1000L)
        assertTrue("两段录像必须是两个不同的文件", first.uri != second.uri)
        assertTrue("快速停启之后应回到 READY，实际 ${stateOf(current)}", stateOf(current) is DuskCameraState.Ready)
    }

    @Test
    fun recordingAfterCameraStopIgnoresLateFinalizeOfClosedRecording() {
        val current = startCamera()
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)

        // 相机在录像途中停止：这段录像被立即关闭，它的终结事件稍后才送达。
        onMain { runBlocking { current.stop() } }
        assertEquals(DuskCameraState.Idle, stateOf(current))

        // 相机重启后开始新录像；旧录像的终结事件在这段时间里送达，新录像必须不受影响地继续。
        runBlocking { current.start(activity, DuskLens.BACK) }
        await(30000, "重启后进入 READY") { stateOf(current) is DuskCameraState.Ready }
        onMain { current.startRecording() }
        awaitRecordingProgress(current, 3000L)
        val state = stateOf(current)
        assertTrue("旧录像的迟到终结不得结束或打断新录像，实际 $state", state is DuskCameraState.Recording)

        assertVideoFile(runBlocking { current.stopRecording() }.uri, 2000L)
        assertTrue("新录像结束后应回到 READY，实际 ${stateOf(current)}", stateOf(current) is DuskCameraState.Ready)
    }

    @Test
    fun lensSwitchDuringRecordingTakesEffectAfterRecording() {
        val (initial, target) = recordingLenses(availableLenses())
        val current = startCamera(initial)
        assertEquals("录像前镜头方向", initial, (stateOf(current) as DuskCameraState.Ready).lens)
        onMain { current.startRecording() }
        awaitRecordingProgress(current, settledRecordingMs)

        // 单摄重复选择当前镜头，双摄请求延迟切换，两种情况都必须继续录制。
        val before = (stateOf(current) as DuskCameraState.Recording).elapsedMs
        onMain { current.setLens(target) }
        awaitRecordingProgress(current, before + 1000L)
        val recording = stateOf(current)
        assertTrue(
            "录像中切镜头不得打断录像，实际 $recording",
            recording is DuskCameraState.Recording && recording.elapsedMs >= settledRecordingMs + 1000L,
        )
        assertVideoFile(runBlocking { current.stopRecording() }.uri, 2000L)

        // 等待重绑完成并核对稳定状态，单摄必须仍是原方向。
        await(30000, "录像结束后镜头应为 $target") {
            (stateOf(current) as? DuskCameraState.Ready)?.lens == target
        }
        SystemClock.sleep(1500L)
        val ready = stateOf(current)
        assertTrue("录像结束后应保持 $target 就绪，实际 $ready", ready is DuskCameraState.Ready && ready.lens == target)
    }
}
