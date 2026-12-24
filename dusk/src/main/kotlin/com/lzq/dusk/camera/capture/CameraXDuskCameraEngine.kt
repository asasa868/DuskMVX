/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:48
 * @version 2.3.0
 * @description: CameraX 相机内核实现
 *
 * 取景使用 Preview + PreviewView，拍照使用 ImageCapture，录像使用 Recorder，
 * 帧分析使用 ImageAnalysis（单帧背压）。API 29 起写入系统 MediaStore 的
 * `Pictures/Dusk`、`Movies/Dusk`；更低版本写入应用专属外部目录并经 FileProvider
 * 暴露 `content://`，全程不申请旧存储权限。
 */
package com.lzq.dusk.camera.capture

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Display
import android.view.Surface
import android.view.View
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.lzq.dusk.Dusk
import com.lzq.dusk.camera.DEFAULT_ZOOM_RATIO
import com.lzq.dusk.camera.analyzer.DuskFrame
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.core.plugin.builtin.DuskLog
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** 基于 CameraX 的相机内核。 */
internal class CameraXDuskCameraEngine(
    private val context: Context,
    private val options: DuskCameraOptions,
) : DuskCameraEngine {
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(context)
    private val contentResolver: ContentResolver = context.contentResolver
    private val analysisExecutor: Executor = options.analyzerExecutor ?: Executors.newSingleThreadExecutor()
    private val ownsAnalysisExecutor: Boolean = options.analyzerExecutor == null
    private val fileProviderAuthority: String = context.packageName + FILE_PROVIDER_SUFFIX

    private var listener: DuskCameraEngine.Listener? = null
    private var provider: ProcessCameraProvider? = null
    private var lifecycleOwner: LifecycleOwner? = null
    private var previewView: PreviewView? = null
    // 当前 Preview 用例上已设置的取景控件。已绑定的 Preview 重复设置 SurfaceProvider 会让 CameraX
    // 解绑并重建整个会话（录像中还会打断录像），所以只在取景控件或 Preview 用例变化后才重新设置。
    private var surfacedPreviewView: PreviewView? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var analyzer: DuskFrameAnalyzer? = null
    // 已记录过失败日志的分析器，按实例身份去重：宿主反复注册同一个实现时不会重复刷日志。
    private val failedAnalyzers: MutableSet<DuskFrameAnalyzer> =
        Collections.newSetFromMap(IdentityHashMap())
    private var camera: Camera? = null
    private var lens: DuskLens = DuskLens.BACK
    private var boundLens: DuskLens? = null
    private var flash: DuskFlashMode = DuskFlashMode.OFF
    private var zoom: Float = DEFAULT_ZOOM_RATIO
    private var activeRecording: Recording? = null
    @Volatile
    private var recordingActive: Boolean = false
    private var pendingVideo: CompletableDeferred<DuskCapturedVideo>? = null
    // 当前这段录像的等待句柄，用作终结事件的归属标记：只被下一段录像、stop 或 release 改写，
    // 不随 stopRecording 返回或取消而清空，迟到的旧终结事件因此不会误改新录像的状态。
    private var trackedRecording: CompletableDeferred<DuskCapturedVideo>? = null
    private var pendingLensRebind: Boolean = false
    private var pendingAnalyzerRebind: Boolean = false
    private var targetRotation: Int = Surface.ROTATION_0
    private var attachListener: View.OnAttachStateChangeListener? = null
    private var layoutListener: View.OnLayoutChangeListener? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private val displayManager: DisplayManager? = context.getSystemService(DisplayManager::class.java)
    // 只解绑本引擎绑定的用例：unbindAll 会连进程内另一个 DuskCamera 的绑定一起摘掉。
    private val bindings = DuskUseCaseBinding<UseCase> { useCases ->
        provider?.unbind(*useCases.toTypedArray())
    }

    private val zoomObserver = Observer<ZoomState> { state ->
        listener?.onZoomChanged(state.zoomRatio)
    }

    override val minZoomRatio: Float
        get() = camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: DEFAULT_ZOOM_RATIO

    override val maxZoomRatio: Float
        get() = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: DEFAULT_ZOOM_RATIO

    override val currentZoomRatio: Float
        get() = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: DEFAULT_ZOOM_RATIO

    override fun attachPreview(previewView: PreviewView) {
        runOnMain {
            if (this.previewView !== previewView) {
                detachPreviewListeners()
                this.previewView = previewView
                attachPreviewListeners(previewView)
            }
            val previewUseCase = preview
            if (previewUseCase != null && surfacedPreviewView !== previewView) {
                previewUseCase.setSurfaceProvider(previewView.surfaceProvider)
                surfacedPreviewView = previewView
            }
            syncTargetRotation()
        }
    }

    override fun detachPreview(previewView: PreviewView?) {
        runOnMain {
            if (previewView != null && this.previewView !== previewView) return@runOnMain
            detachPreviewListeners()
            this.previewView = null
            preview?.setSurfaceProvider(null)
            surfacedPreviewView = null
        }
    }

    override suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens) {
        val cameraProvider = awaitProvider()
        withContext(Dispatchers.Main.immediate) {
            provider = cameraProvider
            this@CameraXDuskCameraEngine.lifecycleOwner = lifecycleOwner
            this@CameraXDuskCameraEngine.lens = lens
            pendingLensRebind = false
            pendingAnalyzerRebind = false
            bindUseCases()
        }
    }

    override suspend fun stop() {
        withContext(Dispatchers.Main.immediate) {
            recordingActive = false
            pendingLensRebind = false
            pendingAnalyzerRebind = false
            val _ = runCatching { activeRecording?.close() }
            trackedRecording = null
            activeRecording = null
            pendingVideo?.cancel()
            pendingVideo = null
            camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
            bindings.release()
            preview = null
            surfacedPreviewView = null
            imageCapture = null
            videoCapture = null
            camera = null
            boundLens = null
        }
    }

    override fun setLens(lens: DuskLens) {
        if (this.lens == lens && boundLens == lens) return
        this.lens = lens
        if (recordingActive) {
            // 录像期间重绑会解绑正在录制的 VideoCapture，延后到录像结束再应用。
            pendingLensRebind = true
            return
        }
        runOnMain {
            if (boundLens != lens) rebindSafely()
        }
    }

    override fun setFlash(mode: DuskFlashMode) {
        flash = mode
        imageCapture?.flashMode = mode.toCameraX()
    }

    override fun setZoom(ratio: Float) {
        zoom = ratio
        runOnMain {
            val _ = runCatching { camera?.cameraControl?.setZoomRatio(ratio) }
        }
    }

    override fun focus(x: Float, y: Float) {
        val view = previewView ?: return
        runOnMain {
            val _ = runCatching {
                val point = focusPointFor(view, x, y) ?: return@runOnMain
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
            }
        }
    }

    /**
     * 把归一化对焦坐标换算为 [PreviewView] 像素坐标；控件尚未完成布局时返回空值。
     */
    internal fun focusPointFor(view: PreviewView, x: Float, y: Float): MeteringPoint? {
        val point = DuskFocusCoordinates.toViewPoint(x, y, view.width, view.height) ?: return null
        return view.meteringPointFactory.createPoint(point.x, point.y)
    }

    override suspend fun takePhoto(): DuskCapturedPhoto {
        val capture = imageCapture
            ?: throw DuskCameraException(DuskCameraError.CAPTURE_FAILED, "相机尚未就绪，无法拍照")
        val output = photoOutput()
        val expectedOrientation = expectedOrientationDegrees()
        val uri = suspendCancellableCoroutine<Uri> { continuation ->
            capture.takePicture(
                output.options,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        val saved = outputFileResults.savedUri
                            ?: output.legacyFile?.let { FileProvider.getUriForFile(context, fileProviderAuthority, it) }
                        if (saved == null) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    DuskCameraException(DuskCameraError.CAPTURE_FAILED, "拍照结果缺少保存地址"),
                                )
                            }
                        } else if (continuation.isActive) {
                            continuation.resume(saved)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (continuation.isActive) continuation.resumeWithException(exception)
                    }
                },
            )
        }
        fixMissingOrientation(uri, expectedOrientation)
        return DuskCapturedPhoto(uri)
    }

    override fun startRecording() {
        val capture = videoCapture
            ?: throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "相机尚未就绪，无法录像")
        val deferred = CompletableDeferred<DuskCapturedVideo>()
        val output = videoOutput()
        val legacyFile = (output as? VideoOutput.LegacyFileOutput)?.file
        activeRecording = beginRecording(deferred) {
            val pending = when (output) {
                is VideoOutput.MediaStoreOutput -> capture.output.prepareRecording(context, output.options)
                is VideoOutput.LegacyFileOutput -> capture.output.prepareRecording(context, output.options)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                pending.withAudioEnabled()
            }
            pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Status -> listener?.onRecordingProgress(event.recordingStats.recordedDurationNanos / NANOS_PER_MILLI)
                    is VideoRecordEvent.Finalize -> handleFinalized(
                        deferred = deferred,
                        failed = event.hasError(),
                        error = event.error,
                        outputUri = event.outputResults.outputUri,
                        legacyFile = legacyFile,
                    )
                }
            }
        }
    }

    /**
     * 执行录像启动流程，并在 `prepareRecording`、音频启用或 `start` 抛异常时清理未完成的等待状态。
     *
     * 清理后 [stopRecording] 不会拿到陈旧的 deferred 永久挂起，调用方可以直接重试。
     */
    internal fun beginRecording(
        deferred: CompletableDeferred<DuskCapturedVideo>,
        start: () -> Recording,
    ): Recording {
        pendingVideo = deferred
        recordingActive = true
        trackedRecording = deferred
        return try {
            start()
        } catch (error: Throwable) {
            recordingActive = false
            pendingLensRebind = false
            pendingAnalyzerRebind = false
            if (pendingVideo === deferred) pendingVideo = null
            deferred.cancel()
            throw error
        }
    }

    /**
     * 处理录像终结事件，并收尾录像期间被延后的镜头/分析用例重绑。
     *
     * 只处理当前登记在办的录像：相机停止后或下一段录像开始后才送达的旧事件直接忽略，
     * 避免把新录像误标为已结束。完成等待会让 [stopRecording] 的调用方同步恢复，
     * 期间若已经开始下一段录像，同样不再收尾，挂起的重绑留到新录像结束后再生效。
     *
     * @param deferred 录像开始时创建的等待句柄。
     * @param failed CameraX 是否以错误终结本次录像。
     * @param error CameraX 给出的错误码，未失败时无意义。
     * @param outputUri CameraX 给出的输出地址。
     * @param legacyFile 低版本回退文件，转成 content:// 地址后优先使用。
     */
    internal fun handleFinalized(
        deferred: CompletableDeferred<DuskCapturedVideo>,
        failed: Boolean,
        error: Int,
        outputUri: Uri,
        legacyFile: File?,
    ) {
        if (trackedRecording !== deferred) return
        activeRecording = null
        // 低版本回退文件转 content:// 可能因路径配置失败，此时退回系统给的输出地址。
        val legacyUri = legacyFile?.let {
            runCatching { FileProvider.getUriForFile(context, fileProviderAuthority, it) }.getOrNull()
        }
        val uri = if (failed) null else legacyUri ?: outputUri
        handleVideoFinalize(deferred, uri, if (failed) error else null)
        if (trackedRecording === deferred) handleRecordingFinished(success = !failed && uri != null)
    }

    /**
     * 录像终结后应用录像期间被延后的镜头/分析用例重绑。
     *
     * 只有录像正常结束才重绑；录像失败时保留当前绑定，避免错误态被二次重绑失败覆盖。
     */
    internal fun handleRecordingFinished(success: Boolean) {
        recordingActive = false
        if (!success) {
            pendingLensRebind = false
            pendingAnalyzerRebind = false
            return
        }
        val needLensRebind = pendingLensRebind && boundLens != lens
        val needAnalyzerRebind = pendingAnalyzerRebind
        pendingLensRebind = false
        pendingAnalyzerRebind = false
        if ((needLensRebind || needAnalyzerRebind) && camera != null) rebindSafely()
    }

    /**
     * 处理录像终结事件。
     *
     * 成功时把产物交付给等待方；失败时除了让 [stopRecording] 抛出异常，还必须
     * 通过 [DuskCameraEngine.Listener.onError] 通知状态机，否则界面会一直停在录像中。
     * 同一次终结只处理一次：重复事件不会再完成或通知。失败回报只作用于当前这段录像：
     * 交付结果会让调用方同步恢复，期间若已经开始下一段录像或停止相机，就不再回报。
     */
    internal fun handleVideoFinalize(
        deferred: CompletableDeferred<DuskCapturedVideo>,
        uri: Uri?,
        errorCode: Int?,
    ) {
        if (errorCode != null || uri == null) {
            val failure = DuskCameraException(
                DuskCameraError.RECORDING_FAILED,
                if (errorCode != null) "录像失败，错误码 $errorCode" else "录像结果缺少保存地址",
            )
            if (deferred.completeExceptionally(failure)) {
                // 完成等待会让调用方同步恢复，期间可能已经开始下一段录像或停止相机：
                // 只有这段录像仍是当前录像时才回报失败，避免覆盖之后新开录像的状态。
                if (trackedRecording === deferred) {
                    pendingVideo = null
                    listener?.onError(DuskCameraError.RECORDING_FAILED, failure)
                }
            }
            return
        }
        deferred.complete(DuskCapturedVideo(uri))
    }

    override suspend fun stopRecording(): DuskCapturedVideo {
        val deferred = pendingVideo
            ?: throw DuskCameraException(DuskCameraError.RECORDING_FAILED, "当前没有进行中的录像")
        activeRecording?.stop()
        return try {
            deferred.await()
        } finally {
            pendingVideo = null
        }
    }

    override fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) {
        this.analyzer = analyzer
        if (recordingActive) {
            // 录像期间不解绑/重绑用例，只原地切换或清空已绑定的分析器。
            val boundAnalysis = imageAnalysis
            when {
                analyzer == null -> {
                    boundAnalysis?.clearAnalyzer()
                    imageAnalysis = null
                    pendingAnalyzerRebind = boundAnalysis != null
                }
                boundAnalysis != null -> {
                    runOnMain { boundAnalysis.setAnalyzer(analysisExecutor, analyzerAdapter(analyzer)) }
                }
                else -> pendingAnalyzerRebind = true
            }
            return
        }
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = analyzer?.let { createImageAnalysis(it) }
        if (camera != null) runOnMain { rebindSafely() }
    }

    override fun setListener(listener: DuskCameraEngine.Listener?) {
        this.listener = listener
    }

    override fun release() {
        recordingActive = false
        pendingLensRebind = false
        pendingAnalyzerRebind = false
        val _ = runCatching { activeRecording?.close() }
        trackedRecording = null
        activeRecording = null
        pendingVideo?.cancel()
        pendingVideo = null
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        analyzer = null
        failedAnalyzers.clear()
        camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
        bindings.release()
        detachPreviewListeners()
        previewView = null
        preview?.setSurfaceProvider(null)
        surfacedPreviewView = null
        camera = null
        preview = null
        imageCapture = null
        videoCapture = null
        boundLens = null
        if (ownsAnalysisExecutor) (analysisExecutor as? java.util.concurrent.ExecutorService)?.shutdown()
    }

    /** 绑定（或重新绑定）全部用例；调用方保证在主线程。 */
    private fun bindUseCases() {
        val cameraProvider = provider ?: return
        val owner = lifecycleOwner ?: return
        camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
        bindings.release()
        val previewUseCase = Preview.Builder().build()
        previewView?.let { previewUseCase.setSurfaceProvider(it.surfaceProvider) }
        val rotation = resolveTargetRotation()
        val captureUseCase = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setJpegQuality(options.photoQuality)
            .build()
        val quality = options.videoQuality.toQuality()
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
            .build()
        val videoUseCase = VideoCapture.withOutput(recorder)
        if (rotation != null) {
            targetRotation = rotation
            captureUseCase.targetRotation = rotation
            videoUseCase.targetRotation = rotation
        }
        // 录像期间被延后的分析用例变更在这里补齐。
        val analysisUseCase = imageAnalysis ?: analyzer?.let { analyze ->
            createImageAnalysis(analyze).also { created -> imageAnalysis = created }
        }
        if (rotation != null) analysisUseCase?.targetRotation = rotation
        val useCases = buildList {
            add(previewUseCase)
            add(captureUseCase)
            add(videoUseCase)
            analysisUseCase?.let { add(it) }
        }
        val selector = if (lens == DuskLens.FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val bound = cameraProvider.bindToLifecycle(owner, selector, *useCases.toTypedArray())
        bindings.record(useCases)
        preview = previewUseCase
        // 每次重绑都会新建 Preview 用例并设置一次取景控件，这里同步登记。
        surfacedPreviewView = previewView
        imageCapture = captureUseCase
        videoCapture = videoUseCase
        camera = bound
        boundLens = lens
        pendingLensRebind = false
        pendingAnalyzerRebind = false
        captureUseCase.flashMode = flash.toCameraX()
        bound.cameraInfo.zoomState.observe(owner, zoomObserver)
        val _ = runCatching { bound.cameraControl.setZoomRatio(zoom.coerceIn(minZoomRatio, maxZoomRatio)) }
    }

    /** 重新绑定并回报失败，避免镜头切换等非关键路径抛到调用方。 */
    private fun rebindSafely() {
        if (camera == null) return
        runCatching { bindUseCases() }.onFailure { listener?.onError(DuskCameraError.UNAVAILABLE, it) }
    }

    /** 创建单帧背压的帧分析用例。 */
    private fun createImageAnalysis(analyzer: DuskFrameAnalyzer): ImageAnalysis =
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
            .apply {
                setAnalyzer(analysisExecutor, analyzerAdapter(analyzer))
            }

    /**
     * 把宿主分析器包装为 CameraX 回调，保证帧缓冲只关闭一次、分析器异常不外抛。
     *
     * CameraX 1.7 会在分析器抛异常后自行再关闭一次图像，这里捕获异常并保证只关闭一次。
     * 分析器一旦抛异常就不再向它投递：分析线程上先用原子标记挡住后续帧，再交由主线程善后。
     */
    internal fun analyzerAdapter(analyzer: DuskFrameAnalyzer): ImageAnalysis.Analyzer =
        object : ImageAnalysis.Analyzer {
            private val failed = AtomicBoolean(false)

            override fun analyze(proxy: ImageProxy) {
                try {
                    if (!failed.get()) analyzer.analyze(proxy.toDuskFrame())
                } catch (error: Exception) {
                    failed.set(true)
                    handleAnalyzerFailure(analyzer, error)
                } finally {
                    proxy.close()
                }
            }
        }

    /**
     * 分析器抛异常后的非致命处理：记录一次警告并停止向该分析器投递。
     *
     * 相机状态保持不变，预览、拍照、录像不受影响，也不通过 [DuskCameraEngine.Listener.onError] 回报；
     * Error 只有停止再启动才能恢复，宿主的一帧分析偶发异常不值得付出这个代价。这里只清空已绑定的
     * 分析器而不解绑用例：解绑会重建相机会话，录像中还会打断录像。
     */
    private fun handleAnalyzerFailure(analyzer: DuskFrameAnalyzer, error: Exception) {
        runOnMain {
            // 日志只带异常不带帧数据；同一分析器实例只记录一次。
            if (failedAnalyzers.add(analyzer)) {
                DuskLog.w(LOG_TAG, "帧分析器抛出异常，已停止向它投递帧：${analyzer.javaClass.name}", error)
            }
            // 分析器已被替换或清空时，旧用例已由 setFrameAnalyzer 处理，这里不再触碰。
            if (this.analyzer !== analyzer) return@runOnMain
            this.analyzer = null
            imageAnalysis?.clearAnalyzer()
            imageAnalysis = null
        }
    }

    /** 注册取景控件相关监听：挂载、布局与显示旋转变化都会同步目标旋转。 */
    private fun attachPreviewListeners(view: PreviewView) {
        val attach = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = syncTargetRotation()

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncTargetRotation() }
        view.addOnAttachStateChangeListener(attach)
        view.addOnLayoutChangeListener(layout)
        attachListener = attach
        layoutListener = layout
        if (displayListener == null) {
            val manager = displayManager ?: return
            val displayCallback = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit

                override fun onDisplayChanged(displayId: Int) {
                    val current = previewView?.display?.displayId ?: Display.DEFAULT_DISPLAY
                    if (displayId == current) syncTargetRotation()
                }
            }
            manager.registerDisplayListener(displayCallback, Handler(Looper.getMainLooper()))
            displayListener = displayCallback
        }
    }

    /** 移除取景控件监听，避免预览离场或相机释放后继续持有旧 View。 */
    private fun detachPreviewListeners() {
        val view = previewView
        attachListener?.let { view?.removeOnAttachStateChangeListener(it) }
        layoutListener?.let { view?.removeOnLayoutChangeListener(it) }
        attachListener = null
        layoutListener = null
        displayListener?.let { displayManager?.unregisterDisplayListener(it) }
        displayListener = null
    }

    /** 读取当前显示方向：预览已挂载时以控件所在显示为准，否则回退到默认显示。 */
    private fun resolveTargetRotation(): Int? =
        previewView?.display?.rotation ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation

    /**
     * 同步拍照、录像与帧分析用例的目标旋转。
     *
     * CameraX 支持绑定后动态更新 targetRotation，因此旋转变化只需重新配置用例，
     * 不必整包重绑（重绑会打断进行中的录像）。
     */
    private fun syncTargetRotation() {
        val rotation = resolveTargetRotation() ?: return
        targetRotation = rotation
        imageCapture?.let { if (it.targetRotation != rotation) it.targetRotation = rotation }
        videoCapture?.let { if (it.targetRotation != rotation) it.targetRotation = rotation }
        imageAnalysis?.let { if (it.targetRotation != rotation) it.targetRotation = rotation }
    }

    /** 把相机帧整理成连续内存的 YUV 数据。 */
    private fun ImageProxy.toDuskFrame(): DuskFrame {
        val packedPlanes = planes.map { plane ->
            DuskYuvPacker.Plane(plane.buffer, plane.rowStride, plane.pixelStride)
        }
        return DuskFrame(
            data = DuskYuvPacker.pack(packedPlanes, width, height),
            format = format,
            width = width,
            height = height,
            rotationDegrees = imageInfo.rotationDegrees,
        )
    }

    /** 等待相机提供方初始化完成。 */
    private suspend fun awaitProvider(): ProcessCameraProvider {
        provider?.let { return it }
        return suspendCancellableCoroutine { continuation ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener(
                {
                    try {
                        continuation.resume(future.get())
                    } catch (error: Throwable) {
                        continuation.resumeWithException(error)
                    }
                },
                mainExecutor,
            )
        }
    }

    /** 构造拍照输出选项；API 29 起写 MediaStore，更低版本写应用专属目录。 */
    private fun photoOutput(): PhotoOutput {
        val name = "Dusk_" + System.currentTimeMillis() + ".jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Dusk")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val options = ImageCapture.OutputFileOptions.Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values,
            ).build()
            return PhotoOutput(options, legacyFile = null)
        }
        val file = File(mediaDirectory(Environment.DIRECTORY_PICTURES), name)
        return PhotoOutput(ImageCapture.OutputFileOptions.Builder(file).build(), legacyFile = file)
    }

    /** 构造录像输出选项；API 29 起写 MediaStore，更低版本写应用专属目录。 */
    private fun videoOutput(): VideoOutput {
        val name = "Dusk_" + System.currentTimeMillis() + ".mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Dusk")
            }
            val options = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                .setContentValues(values)
                .build()
            return VideoOutput.MediaStoreOutput(options)
        }
        val file = File(mediaDirectory(Environment.DIRECTORY_MOVIES), name)
        return VideoOutput.LegacyFileOutput(FileOutputOptions.Builder(file).build(), file)
    }

    /** 应用专属外部目录下的 Dusk 子目录，无存储权限也能写入。 */
    private fun mediaDirectory(kind: String): File {
        val base = context.getExternalFilesDir(kind) ?: File(context.filesDir, kind)
        return File(base, "Dusk").apply { mkdirs() }
    }

    /** 计算照片应有的 EXIF 方向。 */
    private fun expectedOrientationDegrees(): Int {
        val sensor = camera?.cameraInfo?.sensorRotationDegrees ?: 0
        val target = imageCapture?.targetRotation ?: targetRotation
        return DuskExifOrientation.rotationDegrees(sensor, target, lens == DuskLens.FRONT)
    }

    /** 仅在照片缺少 EXIF 方向时补齐，避免对已正确写入的文件重复旋转。 */
    private suspend fun fixMissingOrientation(uri: Uri, expectedDegrees: Int) {
        if (expectedDegrees == 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.openFileDescriptor(uri, "rw")?.use { descriptor ->
                    val exif = ExifInterface(descriptor.fileDescriptor)
                    val current = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                    if (current == ExifInterface.ORIENTATION_UNDEFINED) {
                        exif.setAttribute(ExifInterface.TAG_ORIENTATION, DuskExifOrientation.exifValue(expectedDegrees).toString())
                        exif.saveAttributes()
                    }
                }
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainExecutor.execute(block)
    }

    private fun DuskFlashMode.toCameraX(): Int = when (this) {
        DuskFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        DuskFlashMode.ON -> ImageCapture.FLASH_MODE_ON
        DuskFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    }

    private fun DuskVideoQuality.toQuality(): Quality = when (this) {
        DuskVideoQuality.SD -> Quality.SD
        DuskVideoQuality.HD -> Quality.HD
        DuskVideoQuality.FHD -> Quality.FHD
        DuskVideoQuality.UHD -> Quality.UHD
    }

    /** 录像输出选项，API 29 前后分别使用 MediaStore 与应用专属文件。 */
    private sealed interface VideoOutput {
        class MediaStoreOutput(val options: MediaStoreOutputOptions) : VideoOutput
        class LegacyFileOutput(val options: FileOutputOptions, val file: File) : VideoOutput
    }

    /** 拍照输出选项与低版本回退文件。 */
    private class PhotoOutput(
        val options: ImageCapture.OutputFileOptions,
        val legacyFile: File?,
    )

    private companion object {
        /** FileProvider 授权后缀，与库清单中的 `${applicationId}.dusk.media` 对应。 */
        const val FILE_PROVIDER_SUFFIX: String = ".dusk.media"

        /** 一毫秒对应的纳秒数。 */
        const val NANOS_PER_MILLI: Long = 1_000_000L

        /** 日志标签。 */
        const val LOG_TAG: String = "DuskCamera"
    }
}

/**
 * 按引擎实例记录已绑定的用例。
 *
 * `ProcessCameraProvider.unbindAll()` 会解绑整个进程在该 Provider 上的全部用例，
 * 两个 [com.lzq.dusk.camera.DuskCamera] 同时存在时互相关闭。这里只记住本次成功绑定的
 * 用例，解绑时只摘除自己的部分；没有绑定记录时不触发任何解绑。
 */
internal class DuskUseCaseBinding<T>(private val unbind: (List<T>) -> Unit) {
    private var bound: List<T> = emptyList()

    /** 记录一次成功绑定，覆盖上一次的登记。 */
    fun record(useCases: List<T>) {
        bound = useCases
    }

    /** 解绑当前登记的用例；无登记或重复调用都不会再次解绑。 */
    fun release() {
        if (bound.isEmpty()) return
        val own = bound
        bound = emptyList()
        unbind(own)
    }

    /** 当前登记的用例快照。 */
    fun current(): List<T> = bound
}
