/**
 * @projectName com.lzq.dusk.camera.scan
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:36
 * @version 2.8.0
 * @description: 扫码专用相机内核
 *
 * 只绑定取景和帧分析，避免额外的拍照与录像用例超出设备支持的组合。
 */
package com.lzq.dusk.camera.scan

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.lzq.dusk.camera.analyzer.DuskFrame
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskYuvPacker
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.suspendCancellableCoroutine

/** 未找到可用镜头，区别于解码失败。 */
internal class NoScanCamera : IllegalStateException()

/** 仅由扫码页持有，每轮扫描结束时连同相机一起释放。 */
internal class ScanCameraEngine(
    private val context: Context,
    executor: Executor?,
    private val onTorch: (Boolean?) -> Unit,
) : DuskCameraEngine {
    private val ownedExecutor = if (executor == null) Executors.newSingleThreadExecutor() else null
    private val worker = executor ?: checkNotNull(ownedExecutor)
    private val main = ContextCompat.getMainExecutor(context)
    private val preview = Preview.Builder().build()
    private val analysis = ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var listener: DuskCameraEngine.Listener? = null
    private val torchObserver = Observer<Int> { onTorch(it == TorchState.ON) }
    private val stateObserver = Observer<CameraState> { state ->
        state.error?.let { listener?.onError(DuskCameraError.UNAVAILABLE, it.cause) }
    }

    override fun attachPreview(previewView: PreviewView) {
        preview.setSurfaceProvider(previewView.surfaceProvider)
    }

    override fun detachPreview(previewView: PreviewView?) {
        preview.setSurfaceProvider(null)
    }

    override suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens) {
        val source = suspendCancellableCoroutine<ProcessCameraProvider> { continuation ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({ continuation.resumeWith(runCatching { future.get() }) }, main)
        }
        val selector = when {
            source.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
            source.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
            else -> throw NoScanCamera()
        }
        provider = source
        val bound = source.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
        camera = bound
        bound.cameraInfo.cameraState.observe(lifecycleOwner, stateObserver)
        if (bound.cameraInfo.hasFlashUnit()) {
            bound.cameraInfo.torchState.observe(lifecycleOwner, torchObserver)
        }
    }

    /** 等待硬件回报实际灯态，失败时保留错误提示和重试入口。 */
    fun setTorch(enabled: Boolean) {
        val bound = camera ?: return
        val operation = bound.cameraControl.enableTorch(enabled)
        operation.addListener({
            if (camera === bound) {
                try {
                    operation.get()
                } catch (error: Exception) {
                    listener?.onError(DuskCameraError.UNKNOWN, error)
                }
            }
        }, main)
    }

    override fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) {
        if (analyzer == null) {
            analysis.clearAnalyzer()
            return
        }
        analysis.setAnalyzer(worker) { image ->
            try {
                val planes = image.planes.map { DuskYuvPacker.Plane(it.buffer, it.rowStride, it.pixelStride) }
                val data = DuskYuvPacker.pack(planes, image.width, image.height)
                analyzer.analyze(DuskFrame(data, image.format, image.width, image.height, image.imageInfo.rotationDegrees))
            } catch (error: Exception) {
                main.execute { listener?.onError(DuskCameraError.UNKNOWN, error) }
            } finally {
                image.close()
            }
        }
    }

    override fun setListener(listener: DuskCameraEngine.Listener?) {
        this.listener = listener
    }

    private fun unbind() {
        camera?.let { bound ->
            bound.cameraInfo.cameraState.removeObserver(stateObserver)
            bound.cameraInfo.torchState.removeObserver(torchObserver)
            if (bound.cameraInfo.torchState.value == TorchState.ON) bound.cameraControl.enableTorch(false)
        }
        camera = null
        provider?.unbind(preview, analysis)
        provider = null
    }

    override suspend fun stop() = unbind()

    override fun release() {
        try {
            unbind()
        } finally {
            analysis.clearAnalyzer()
            ownedExecutor?.shutdown()
        }
    }

    // 扫码页固定镜头和倍率，拍照闪光模式与持续照明分别处理。
    override val minZoomRatio = 1f
    override val maxZoomRatio = 1f
    override val currentZoomRatio = 1f
    override fun setZoom(ratio: Float) = Unit
    override fun setFlash(mode: DuskFlashMode) = Unit
    override fun setLens(lens: DuskLens) = Unit
    override fun focus(x: Float, y: Float) = Unit
    override suspend fun takePhoto(): Nothing = error("扫码页不支持拍照")
    override fun startRecording(): Nothing = error("扫码页不支持录像")
    override suspend fun stopRecording(): Nothing = error("扫码页不支持录像")
}
