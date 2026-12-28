/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:15
 * @version 2.3.0
 * @description: 相机内核测试替身
 *
 * 记录状态机下达的每条指令，并允许测试主动触发录像进度与失败回调，
 * 因此不需要真实相机即可覆盖状态迁移、权限、缩放与释放路径。
 */
package com.lzq.dusk.camera

import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCapturedPhoto
import com.lzq.dusk.camera.capture.DuskCapturedVideo
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens

/** 可编程的相机内核替身。 */
internal class FakeDuskCameraEngine : DuskCameraEngine {
    private var listener: DuskCameraEngine.Listener? = null

    /** 启动后生效的设备缩放范围；未启动时与真实内核一致退回 1..1。 */
    var deviceMinZoomRatio: Float = 1f
    var deviceMaxZoomRatio: Float = 8f

    private var started: Boolean = false

    override val minZoomRatio: Float
        get() = if (started) deviceMinZoomRatio else 1f

    override val maxZoomRatio: Float
        get() = if (started) deviceMaxZoomRatio else 1f

    override var currentZoomRatio: Float = 1f

    var startCalls: Int = 0
        private set

    var stopCalls: Int = 0
        private set

    var photoCalls: Int = 0
        private set

    var recordingStarts: Int = 0
        private set

    var lensChanges: MutableList<DuskLens> = mutableListOf()
        private set

    var startedLenses: MutableList<DuskLens> = mutableListOf()
        private set

    var attachedPreviews: MutableList<PreviewView> = mutableListOf()
        private set

    var detachedPreviews: MutableList<PreviewView?> = mutableListOf()
        private set

    var lastFlash: DuskFlashMode? = null
        private set

    var lastZoom: Float? = null
        private set

    var focusPoints: MutableList<Pair<Float, Float>> = mutableListOf()
        private set

    var analyzer: DuskFrameAnalyzer? = null
        private set

    var released: Boolean = false
        private set

    var lifecycleOwner: LifecycleOwner? = null
        private set

    var startError: Throwable? = null
    var beforeStart: suspend () -> Unit = {}

    /** 启动绑定期间模拟内核立即回报的当前缩放倍率。 */
    var zoomCallbackOnStart: Float? = null

    var photo: DuskCapturedPhoto = DuskCapturedPhoto(Uri.parse("content://dusk/photo.jpg"))

    var photoError: Throwable? = null

    var video: DuskCapturedVideo = DuskCapturedVideo(Uri.parse("content://dusk/video.mp4"))

    var videoError: Throwable? = null

    private var lens: DuskLens = DuskLens.BACK

    override fun attachPreview(previewView: PreviewView) {
        attachedPreviews += previewView
    }

    override fun detachPreview(previewView: PreviewView?) {
        detachedPreviews += previewView
    }

    override suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens) {
        startCalls++
        beforeStart()
        startError?.let { throw it }
        this.lifecycleOwner = lifecycleOwner
        this.lens = lens
        started = true
        startedLenses += lens
        zoomCallbackOnStart?.let { listener?.onZoomChanged(it) }
    }

    override suspend fun stop() {
        stopCalls++
        started = false
    }

    override fun setLens(lens: DuskLens) {
        this.lens = lens
        lensChanges += lens
    }

    override fun setFlash(mode: DuskFlashMode) {
        lastFlash = mode
    }

    override fun setZoom(ratio: Float) {
        lastZoom = ratio
        currentZoomRatio = ratio
    }

    override fun focus(x: Float, y: Float) {
        focusPoints += x to y
    }

    override suspend fun takePhoto(): DuskCapturedPhoto {
        photoCalls++
        photoError?.let { throw it }
        return photo
    }

    override fun startRecording() {
        recordingStarts++
    }

    override suspend fun stopRecording(): DuskCapturedVideo {
        videoError?.let { throw it }
        return video
    }

    override fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) {
        this.analyzer = analyzer
    }

    override fun setListener(listener: DuskCameraEngine.Listener?) {
        this.listener = listener
    }

    override fun release() {
        released = true
        started = false
        analyzer = null
    }

    /** 模拟录像进度回报。 */
    fun emitRecordingProgress(elapsedMs: Long) {
        listener?.onRecordingProgress(elapsedMs)
    }

    /** 模拟运行期失败。 */
    fun emitError(error: DuskCameraError, cause: Throwable? = null) {
        listener?.onError(error, cause)
    }
}
