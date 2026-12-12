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
import androidx.camera.core.CameraUnavailableException
import androidx.camera.core.InitializationException
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.Dusk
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
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.core.system.requestAwait
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 框架相机。
 *
 * 由 [DuskCameraProvider.createCamera] 创建，每个实例独占一个相机内核；
 * 同一实例可以反复 [start]/[stop]，但一旦 [release] 就不能再复用。
 */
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
    private var started: Boolean = false

    @Volatile
    private var released: Boolean = false

    private val engineListener = object : DuskCameraEngine.Listener {
        override fun onError(error: DuskCameraError, cause: Throwable?) {
            stateFlow.value = DuskCameraState.Error(error, cause)
        }

        override fun onZoomChanged(ratio: Float) {
            zoomRatio = ratio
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
     * 启动相机。
     *
     * 缺少相机权限时进入 [DuskCameraState.Error] 并直接返回，不抛异常、不弹窗。
     *
     * @param lifecycleOwner 生命周期宿主，相机随其销毁自动解绑。
     * @param lens 期望的镜头方向，默认沿用最近一次 [setLens] 的选择。
     */
    suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens = this.lens) {
        requireUsable()
        if (!permissions.isGranted(Manifest.permission.CAMERA)) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
            return
        }
        this.lens = lens
        stateFlow.value = DuskCameraState.Starting
        try {
            engine.start(lifecycleOwner, lens)
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            stateFlow.value = DuskCameraState.Error(mapStartError(error), error)
            return
        }
        started = true
        val desiredZoom = clampZoom(zoomRatio)
        engine.setFlash(flash)
        runCatching { engine.setZoom(desiredZoom) }
        zoomRatio = desiredZoom
        stateFlow.value = DuskCameraState.Ready(this.lens, zoomRatio, flash)
    }

    /**
     * 申请相机权限后启动相机。
     *
     * 与 [PermissionRequester] 联动：宿主传入自己的请求器，拒绝时同样只进入
     * [DuskCameraError.PERMISSION_DENIED] 状态。
     *
     * @param requester 宿主实现的权限请求器。
     * @param lifecycleOwner 生命周期宿主。
     * @param lens 期望的镜头方向。
     */
    suspend fun startWithPermission(
        requester: PermissionRequester,
        lifecycleOwner: LifecycleOwner,
        lens: DuskLens = DuskLens.BACK,
    ) {
        requireUsable()
        val result = requester.requestAwait(listOf(Manifest.permission.CAMERA))
        if (result[Manifest.permission.CAMERA] != PermissionStatus.GRANTED) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
            return
        }
        start(lifecycleOwner, lens)
    }

    /** 停止相机并回到 [DuskCameraState.Idle]；未启动时调用安全。 */
    suspend fun stop() {
        requireUsable()
        if (!started) {
            stateFlow.value = DuskCameraState.Idle
            return
        }
        engine.stop()
        started = false
        stateFlow.value = DuskCameraState.Idle
    }

    /**
     * 切换镜头方向。
     *
     * 相机未启动时只记录选择，下次启动生效。
     */
    fun setLens(lens: DuskLens) {
        requireUsable()
        if (this.lens == lens) return
        this.lens = lens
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
        val target = clampZoom(ratio)
        zoomRatio = target
        if (started) engine.setZoom(target)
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
        check(started) { "DuskCamera 尚未启动，请先调用 start" }
        if (stateFlow.value is DuskCameraState.Recording) {
            throw DuskCameraException(DuskCameraError.CAPTURE_FAILED, "录像过程中不能拍照")
        }
        return try {
            engine.takePhoto()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            stateFlow.value = DuskCameraState.Error(DuskCameraError.CAPTURE_FAILED, error)
            throw DuskCameraException(DuskCameraError.CAPTURE_FAILED, "拍照失败", error)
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
            throw DuskCameraException(DuskCameraError.PERMISSION_DENIED, "录像需要相机与录音权限")
        }
        if (stateFlow.value !is DuskCameraState.Ready) {
            throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "相机尚未就绪，无法开始录像")
        }
        try {
            engine.startRecording()
        } catch (error: Throwable) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.RECORDING_FAILED, error)
            throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "开始录像失败", error)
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
            throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "当前没有进行中的录像")
        }
        val video = try {
            engine.stopRecording()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            stateFlow.value = DuskCameraState.Error(DuskCameraError.RECORDING_FAILED, error)
            throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "结束录像失败", error)
        }
        publishReady()
        return video
    }

    /**
     * 注册帧分析器。
     *
     * @param analyzer 分析实现，传空值即停止分析并释放分析用例。
     */
    fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) {
        requireUsable()
        engine.setFrameAnalyzer(analyzer)
    }

    /**
     * 释放相机、分析线程与取景绑定。
     *
     * 幂等；释放后本实例的任何相机方法都会抛出异常。
     */
    fun release() {
        if (released) return
        released = true
        engine.setFrameAnalyzer(null)
        engine.setListener(null)
        engine.release()
        started = false
        stateFlow.value = DuskCameraState.Idle
    }

    private fun requirePermission(permission: String) {
        if (!permissions.isGranted(permission)) {
            stateFlow.value = DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)
            throw DuskCameraException(DuskCameraError.PERMISSION_DENIED, "缺少权限：$permission")
        }
    }

    private fun requireUsable() {
        check(!released) { CAMERA_RELEASED_MESSAGE }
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

/** 释放后复用实例的提示。 */
internal const val CAMERA_RELEASED_MESSAGE: String =
    "DuskCamera 已释放，不能重复使用；请重新调用 Dusk.camera().createCamera() 创建实例"
