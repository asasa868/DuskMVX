/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:36
 * @version 2.3.0
 * @description: 相机状态机
 *
 * 公开 API 不暴露 CameraX 类型：调用方只通过 [state] 观察状态，用
 * start/stop/setLens/setFlash/setZoom/focus/takePhoto/startRecording/stopRecording
 * 驱动相机。所有方法都要求在主线程调用；权限缺失一律进入
 * [DuskCameraError.PERMISSION_DENIED]，框架不自行弹出权限对话框。
 */
package com.lzq.dusk.camera

import android.Manifest
import androidx.annotation.MainThread
import androidx.camera.core.CameraUnavailableException
import androidx.camera.core.InitializationException
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.camera.capture.DuskCameraPermissionChecker
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.capture.DuskCapturedPhoto
import com.lzq.dusk.camera.capture.DuskCapturedVideo
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.core.system.requestAwait
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/**
 * 框架相机。
 *
 * 由 [DuskCameraProvider.createCamera] 创建，每个实例独占一个相机内核；
 * 同一实例可以反复 [start]/[stop]，但一旦 [release] 就不能再复用。
 */
@MainThread
class DuskCamera internal constructor(
    private val engine: DuskCameraEngine,
    private val permissions: DuskCameraPermissionChecker,
) {
    private val stateFlow = MutableStateFlow<DuskCameraState>(DuskCameraState.Idle)

    /** 持续发布的相机状态，界面直接订阅即可。 */
    val state: StateFlow<DuskCameraState> = stateFlow.asStateFlow()

    private var lens: DuskLens = DuskLens.BACK
    private var flash: DuskFlashMode = DuskFlashMode.OFF
    private var zoomRatio: Float = 1f
    private var desiredZoomRatio: Float = DEFAULT_ZOOM_RATIO
    private var started: Boolean = false
    // 每次启动拥有独立的协程任务。只有当前任务可以发布启动结果或清理绑定。
    private var startup: Job? = null
    private var pendingLens: DuskLens? = null

    private val releaseRequested = AtomicBoolean(false)
    private val released: Boolean get() = releaseRequested.get()

    private val engineListener = object : DuskCameraEngine.Listener {
        override fun onError(error: DuskCameraError, cause: Throwable?) {
            if (released || (!started && startup == null)) return
            stateFlow.value = DuskCameraState.Error(error, cause)
        }

        override fun onZoomChanged(ratio: Float) {
            // 绑定期间内核会立刻回报当前倍率（通常为 1.0），此时尚未下发用户期望倍率，必须忽略。
            if (!started || startup != null) return
            zoomRatio = ratio
            desiredZoomRatio = ratio
            val current = stateFlow.value
            if (current is DuskCameraState.Ready) stateFlow.value = current.copy(zoomRatio = ratio)
        }

        override fun onRecordingProgress(elapsedMs: Long) {
            if (stateFlow.value is DuskCameraState.Recording) {
                stateFlow.value = DuskCameraState.Recording(elapsedMs)
            }
        }
    }

    init {
        engine.setListener(engineListener)
    }

    /**
     * 绑定取景控件，供预览画面与对焦坐标换算使用。
     *
     * 由 [DuskCameraPreview] 自动调用，通常无需宿主手动调用。
     *
     * @param previewView CameraX 取景控件。
     */
    internal fun attachPreview(previewView: PreviewView) {
        engine.attachPreview(previewView)
    }

    /**
     * 解绑取景控件，供 [DuskCameraPreview] 离开组合时调用。
     *
     * @param previewView 离开组合的取景控件；仅当与当前绑定一致时才会解绑。
     */
    internal fun detachPreview(previewView: PreviewView?) {
        engine.detachPreview(previewView)
    }

    /**
     * 启动相机。
     *
     * 缺少相机权限时进入 [DuskCameraState.Error] 并直接返回，不抛异常、不弹窗。
     *
     * @param lifecycleOwner 生命周期宿主，相机随其销毁自动解绑。
     * @param lens 期望的镜头方向，默认沿用最近一次 [setLens] 的选择。
     */
    suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens = this.lens) {
        startAttempt(lifecycleOwner, lens) { true }
    }

    /**
     * 申请相机权限后启动相机。
     *
     * 与 [PermissionRequester] 联动：宿主传入自己的请求器，拒绝时同样只进入
     * [DuskCameraError.PERMISSION_DENIED] 状态。
     *
     * @param requester 宿主实现的权限请求器。
     * @param lifecycleOwner 生命周期宿主。
     * @param lens 期望的镜头方向，默认沿用最近一次 [setLens] 的选择，与 [start] 一致。
     */
    suspend fun startWithPermission(
        requester: PermissionRequester,
        lifecycleOwner: LifecycleOwner,
        lens: DuskLens = this.lens,
    ) {
        startAttempt(lifecycleOwner, lens) {
            requester.requestAwait(listOf(Manifest.permission.CAMERA))[Manifest.permission.CAMERA] ==
                PermissionStatus.GRANTED
        }
    }

    private suspend fun startAttempt(
        lifecycleOwner: LifecycleOwner,
        lens: DuskLens,
        requestPermission: suspend () -> Boolean,
    ) = withContext(Dispatchers.Main.immediate) {
        requireUsable()
        val attempt = coroutineContext.job
        val previous = startup
        startup = attempt
        previous?.cancel()
        try {
            val granted = requestPermission()
            ensureCurrentStartup(attempt)
            if (!granted || !permissions.isGranted(Manifest.permission.CAMERA)) {
                stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
                return@withContext
            }
            this@DuskCamera.lens = lens
            pendingLens = null
            stateFlow.value = DuskCameraState.Starting
            ensureCurrentStartup(attempt)
            try {
                engine.start(lifecycleOwner, lens)
                ensureCurrentStartup(attempt)
                if (this@DuskCamera.lens != lens) engine.setLens(this@DuskCamera.lens)
                val desiredZoom = clampZoom(desiredZoomRatio)
                engine.setFlash(flash)
                val _ = runCatching { engine.setZoom(desiredZoom) }
                zoomRatio = desiredZoom
                desiredZoomRatio = desiredZoom
                ensureCurrentStartup(attempt)
                started = true
                if (stateFlow.value == DuskCameraState.Starting) publishReady()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (startup === attempt) {
                    stopSession(DuskCameraState.Error(mapStartError(error), error), cancelStartup = false)
                }
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                if (startup === attempt) stopSession(DuskCameraState.Idle, cancelStartup = false)
            }
            throw cancelled
        } finally {
            if (startup === attempt) startup = null
        }
    }

    private fun ensureCurrentStartup(attempt: Job) {
        attempt.ensureActive()
        if (released || startup !== attempt) {
            throw CancellationException(
                DuskErrorText.resolveKey("dusk_error_camera_startup_was_cancelled"),
            )
        }
    }

    /** 停止相机并回到 [DuskCameraState.Idle]；未启动时调用安全。 */
    suspend fun stop() {
        withContext(Dispatchers.Main.immediate + NonCancellable) {
            requireUsable()
            stopSession(DuskCameraState.Idle, cancelStartup = true)
        }
    }

    private suspend fun stopSession(state: DuskCameraState, cancelStartup: Boolean) {
        val attempt = startup
        val shouldStop = started || attempt != null
        clearSession()
        try {
            if (shouldStop) engine.stop()
        } finally {
            if (startup == null && !started && !released) stateFlow.value = state
            if (cancelStartup) attempt?.cancel()
        }
    }

    private fun clearSession() {
        startup = null
        started = false
        pendingLens = null
    }

    /**
     * 切换镜头方向。
     *
     * 相机未启动时只记录选择，下次启动生效；录像进行中切换会延后到录像结束后再生效，
     * 避免重绑用例打断正在进行的录像。
     */
    fun setLens(lens: DuskLens) {
        requireUsable()
        if (this.lens == lens && pendingLens == null) return
        this.lens = lens
        if (stateFlow.value is DuskCameraState.Recording) {
            pendingLens = lens
            return
        }
        pendingLens = null
        if (started) engine.setLens(lens)
        updateReady()
    }

    /**
     * 设置闪光灯模式。
     *
     * 相机未启动时只记录选择，下次启动生效。
     */
    fun setFlash(mode: DuskFlashMode) {
        requireUsable()
        flash = mode
        if (started) engine.setFlash(mode)
        updateReady()
    }

    /**
     * 设置缩放倍率。
     *
     * @param ratio 目标倍率，非有限值回退到 1.0，其余夹取到设备支持范围。
     */
    fun setZoom(ratio: Float) {
        requireUsable()
        val raw = if (ratio.isFinite()) ratio else DEFAULT_ZOOM_RATIO
        if (!started) {
            // 未启动时内核还没有真实倍率范围，先保留用户期望值，启动后再按设备范围夹取。
            desiredZoomRatio = raw
            return
        }
        val target = clampZoom(raw)
        desiredZoomRatio = target
        zoomRatio = target
        engine.setZoom(target)
        updateReady()
    }

    /**
     * 在归一化坐标处对焦。
     *
     * @param x 横向位置，0 为左边缘、1 为右边缘。
     * @param y 纵向位置，0 为上边缘、1 为下边缘。
     */
    fun focus(x: Float, y: Float) {
        requireUsable()
        if (!started) return
        engine.focus(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    /**
     * 拍照并保存到系统媒体库。
     *
     * @return 已保存照片的可读地址。
     * @throws DuskCameraException 权限缺失、录像中或保存失败时抛出，同时状态转为错误。
     */
    suspend fun takePhoto(): DuskCapturedPhoto {
        requireUsable()
        requirePermission(Manifest.permission.CAMERA)
        check(started) {
            DuskErrorText.resolveKey("dusk_error_camera_duskcamera_not_started_call_start_first")
        }
        if (stateFlow.value is DuskCameraState.Recording) {
            throw DuskCameraException.fromKey(
                DuskCameraError.CAPTURE_FAILED,
                DuskErrorKey("dusk_error_camera_cannot_take_photo_while_recording"),
            )
        }
        return try {
            engine.takePhoto()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            stateFlow.value = DuskCameraState.Error(DuskCameraError.CAPTURE_FAILED, error)
            throw DuskCameraException.fromKey(
                DuskCameraError.CAPTURE_FAILED,
                DuskErrorKey("dusk_error_camera_failed_take_photo"),
                cause = error,
            )
        }
    }

    /**
     * 开始录像。
     *
     * 需要相机与录音权限；缺少其一时进入 [DuskCameraError.PERMISSION_DENIED]。
     *
     * @throws DuskCameraException 权限缺失、相机未就绪或开始失败时抛出。
     */
    fun startRecording() {
        requireUsable()
        if (!permissions.isGranted(Manifest.permission.CAMERA) || !permissions.isGranted(Manifest.permission.RECORD_AUDIO)) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
            throw DuskCameraException.fromKey(
                DuskCameraError.PERMISSION_DENIED,
                DuskErrorKey("dusk_error_camera_recording_requires_camera_audio_permissions"),
            )
        }
        if (stateFlow.value !is DuskCameraState.Ready) {
            throw DuskCameraException.fromKey(
                DuskCameraError.RECORDING_FAILED,
                DuskErrorKey("dusk_error_camera_not_ready_cannot_start_recording"),
            )
        }
        try {
            engine.startRecording()
        } catch (error: Throwable) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.RECORDING_FAILED, error)
            throw DuskCameraException.fromKey(
                DuskCameraError.RECORDING_FAILED,
                DuskErrorKey("dusk_error_camera_failed_start_recording"),
                cause = error,
            )
        }
        stateFlow.value = DuskCameraState.Recording(0L)
    }

    /**
     * 结束录像并保存到系统媒体库。
     *
     * @return 已保存录像的可读地址。
     * @throws DuskCameraException 当前没有录像或保存失败时抛出。
     */
    suspend fun stopRecording(): DuskCapturedVideo {
        requireUsable()
        if (stateFlow.value !is DuskCameraState.Recording) {
            throw DuskCameraException.fromKey(
                DuskCameraError.RECORDING_FAILED,
                DuskErrorKey("dusk_error_camera_there_no_active_recording"),
            )
        }
        val video = try {
            engine.stopRecording()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            stateFlow.value = DuskCameraState.Error(DuskCameraError.RECORDING_FAILED, error)
            throw DuskCameraException.fromKey(
                DuskCameraError.RECORDING_FAILED,
                DuskErrorKey("dusk_error_camera_failed_stop_recording"),
                cause = error,
            )
        }
        pendingLens?.let { target ->
            pendingLens = null
            engine.setLens(target)
        }
        // 录像结束后补切镜头可能重绑失败并上报错误，此时必须保留错误态而不是覆盖成就绪。
        if (stateFlow.value is DuskCameraState.Recording) publishReady()
        return video
    }

    /**
     * 注册帧分析器。
     *
     * 分析器抛出异常不会让相机进入错误态：框架记录一条警告后停止向该分析器投递帧，
     * 预览、拍照、录像不受影响，排查后重新注册即可恢复。
     *
     * @param analyzer 分析实现，传空值即立即停止分析并释放分析用例；
     * 录像进行中只原地切换或清空分析器，需要重绑的用例变更延后到录像结束后生效。
     */
    fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) {
        requireUsable()
        engine.setFrameAnalyzer(analyzer)
    }

    /**
     * 释放相机、分析线程与取景绑定。
     *
     * 幂等。调用后本实例立即停用，资源在主线程释放。
     */
    fun release() {
        if (!releaseRequested.compareAndSet(false, true)) return
        val main = Dispatchers.Main.immediate
        if (main.isDispatchNeeded(EmptyCoroutineContext)) {
            main.dispatch(EmptyCoroutineContext, Runnable(::releaseOnMain))
        } else {
            releaseOnMain()
        }
    }

    private fun releaseOnMain() {
        val attempt = startup
        clearSession()
        try {
            engine.setListener(null)
            engine.release()
        } finally {
            attempt?.cancel()
            stateFlow.value = DuskCameraState.Idle
        }
    }

    private fun requirePermission(permission: String) {
        if (!permissions.isGranted(permission)) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
            throw DuskCameraException.fromKey(
                DuskCameraError.PERMISSION_DENIED,
                DuskErrorKey("dusk_error_camera_missing_permission"),
                permission,
            )
        }
    }

    private fun requireUsable() {
        check(!released) {
            DuskErrorText.resolveKey("dusk_error_camera_released")
        }
    }

    private fun clampZoom(ratio: Float): Float {
        val raw = if (ratio.isFinite()) ratio else DEFAULT_ZOOM_RATIO
        val min = engine.minZoomRatio
        val max = engine.maxZoomRatio.coerceAtLeast(min)
        return raw.coerceIn(min, max)
    }

    private fun updateReady() {
        if (stateFlow.value is DuskCameraState.Ready) publishReady()
    }

    private fun publishReady() {
        stateFlow.value = DuskCameraState.Ready(lens, zoomRatio, flash)
    }

    private fun mapStartError(error: Throwable): DuskCameraError = when (error) {
        is CameraUnavailableException, is InitializationException -> DuskCameraError.UNAVAILABLE
        else -> DuskCameraError.UNKNOWN
    }
}

/** 默认缩放倍率。 */
internal const val DEFAULT_ZOOM_RATIO: Float = 1f

/** 释放后复用实例的提示，按当前语言解析。 */
internal val CAMERA_RELEASED_MESSAGE: String
    get() = DuskErrorText.resolveKey("dusk_error_camera_released")
