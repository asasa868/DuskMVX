/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 录像终结事件测试
 *
 * 录像失败终结时除了让 stopRecording 抛出异常，还必须通过监听器把错误回报给状态机；
 * 同一次终结只处理一次，成功路径不产生错误通知，失败回调也不会覆盖之后新开的录像。
 * 另外覆盖分析器异常的非致命处理，以及取景控件重复绑定不重建相机会话。
 */
package com.lzq.dusk.camera.capture

import android.app.Application
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Looper
import android.view.Display
import android.view.Surface
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.support.TestPluginContext
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CameraXDuskCameraEngineTest {
    private val errors = mutableListOf<DuskCameraError>()
    private val savedUri = Uri.parse("content://dusk/video.mp4")
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private val engine = CameraXDuskCameraEngine(
        context = context,
        options = DuskCameraOptions(
            photoQuality = 95,
            videoQuality = DuskVideoQuality.HD,
            analyzerExecutor = Executor { it.run() },
        ),
    )

    @Before
    fun setUp() {
        engine.setListener(
            object : DuskCameraEngine.Listener {
                override fun onError(error: DuskCameraError, cause: Throwable?) {
                    errors += error
                }

                override fun onZoomChanged(ratio: Float) = Unit

                override fun onRecordingProgress(elapsedMs: Long) = Unit
            },
        )
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    /** 安装捕获日志的日志插件，返回收到的「级别 → 异常」列表。 */
    private fun captureLogs(): List<Pair<LogLevel, Throwable?>> {
        val container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        val entries = mutableListOf<Pair<LogLevel, Throwable?>>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { level, _, _, throwable -> entries += level to throwable }
        }
        LoggingPlugin.install(TestPluginContext(context, container), config)
        return entries
    }

    @Test
    fun finalizeErrorReportsOnceAndFailsPendingRecording() {
        val deferred = CompletableDeferred<DuskCapturedVideo>()
        markRecording(deferred)

        engine.handleVideoFinalize(deferred, uri = null, errorCode = 7)

        val failure = runCatching { deferred.getCompleted() }.exceptionOrNull()
        assertTrue("录像失败必须让等待方收到异常", failure is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (failure as DuskCameraException).error)
        assertEquals("错误必须回报给状态机，界面才能离开录像中", listOf(DuskCameraError.RECORDING_FAILED), errors)

        engine.handleVideoFinalize(deferred, uri = null, errorCode = 7)
        assertEquals("同一次终结只能通知一次", 1, errors.size)
    }

    @Test
    fun finalizeSuccessDeliversVideoWithoutError() {
        val deferred = CompletableDeferred<DuskCapturedVideo>()
        val uri = Uri.parse("content://dusk/video.mp4")

        engine.handleVideoFinalize(deferred, uri = uri, errorCode = null)

        assertEquals(uri, deferred.getCompleted().uri)
        assertTrue("成功路径不得回报错误", errors.isEmpty())
    }

    @Test
    fun repeatedSuccessFinalizeDoesNotChangeResult() {
        val deferred = CompletableDeferred<DuskCapturedVideo>()
        val first = Uri.parse("content://dusk/first.mp4")
        val second = Uri.parse("content://dusk/second.mp4")

        engine.handleVideoFinalize(deferred, uri = first, errorCode = null)
        engine.handleVideoFinalize(deferred, uri = second, errorCode = null)

        assertEquals(first, deferred.getCompleted().uri)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun focusCoordinatesConvertNormalizedValuesToViewPixels() {
        val center = DuskFocusCoordinates.toViewPoint(0.5f, 0.5f, 1000, 2000)
        assertNotNull(center)
        assertEquals(500f, center!!.x, 0.001f)
        assertEquals(1000f, center.y, 0.001f)

        val offset = DuskFocusCoordinates.toViewPoint(0.25f, 0.75f, 1080, 1920)
        assertEquals(270f, offset!!.x, 0.001f)
        assertEquals(1440f, offset.y, 0.001f)
    }

    @Test
    fun focusCoordinatesClampOutOfRangeAndRejectUnlaidOutView() {
        val corner = DuskFocusCoordinates.toViewPoint(2f, -1f, 1000, 2000)
        assertEquals(1000f, corner!!.x, 0.001f)
        assertEquals(0f, corner.y, 0.001f)

        assertNull("控件宽度为零时不能把归一化坐标当作像素", DuskFocusCoordinates.toViewPoint(0.5f, 0.5f, 0, 2000))
        assertNull("控件高度为零时不能把归一化坐标当作像素", DuskFocusCoordinates.toViewPoint(0.5f, 0.5f, 1000, 0))
    }

    @Test
    fun focusPointUsesLaidOutPreviewViewSize() {
        val view = PreviewView(context)
        assertNull("尚未布局时不得生成对焦坐标", engine.focusPointFor(view, 0.5f, 0.5f))

        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1000, 2000)

        assertNotNull("布局完成后应生成测光点", engine.focusPointFor(view, 0.5f, 0.5f))
    }

    @Test
    fun attachPreviewDetachAndReleaseDropPreviewReference() {
        val first = PreviewView(context)
        val second = PreviewView(context)

        engine.attachPreview(first)
        assertSame(first, engine.privateField("previewView"))
        engine.attachPreview(second)
        assertSame(second, engine.privateField("previewView"))

        engine.detachPreview(first)
        assertSame("过期取景控件离场不得解绑新绑定", second, engine.privateField("previewView"))
        engine.detachPreview(second)
        assertNull(engine.privateField("previewView"))

        engine.attachPreview(first)
        engine.release()
        assertNull("释放后不得继续持有取景控件", engine.privateField("previewView"))
    }

    @Test
    fun repeatedAttachWithSamePreviewViewDoesNotResetSurfaceProvider() {
        val notifications = PreviewNotifications()
        val previewUseCase = Preview.Builder().build()
        previewUseCase.observe(notifications)
        engine.boundPreview = previewUseCase
        val view = PreviewView(context)

        // 首次组合时 factory 与 update 会连续绑定两次，之后每次重组还会再来一次。
        engine.attachPreview(view)
        engine.attachPreview(view)
        engine.attachPreview(view)

        assertEquals("同一取景控件重复绑定只能设置一次 SurfaceProvider", 1, notifications.active)
        assertSame(view.surfaceProvider, previewUseCase.surfaceProviderOrNull)
    }

    @Test
    fun attachingAnotherPreviewViewReplacesSurfaceProvider() {
        val notifications = PreviewNotifications()
        val previewUseCase = Preview.Builder().build()
        previewUseCase.observe(notifications)
        engine.boundPreview = previewUseCase
        engine.attachPreview(PreviewView(context))
        val second = PreviewView(context)

        engine.attachPreview(second)

        assertEquals("更换取景控件必须重新设置 SurfaceProvider", 2, notifications.active)
        assertSame(second.surfaceProvider, previewUseCase.surfaceProviderOrNull)
    }

    @Test
    fun recompositionDuringRecordingDoesNotResetCameraSession() {
        val notifications = PreviewNotifications()
        val previewUseCase = Preview.Builder().build()
        previewUseCase.observe(notifications)
        engine.boundPreview = previewUseCase
        val view = PreviewView(context)
        engine.attachPreview(view)
        engine.setPrivateField("recordingActive", true)

        // 录像期间界面重组：取景控件与 Preview 用例都没有变化。
        engine.attachPreview(view)

        assertEquals("录像期间仅重组界面不得再次设置 SurfaceProvider", 1, notifications.active)
        assertEquals(true, engine.privateField("recordingActive"))
    }

    @Test
    fun detachingPreviewClearsSurfaceProviderSoReattachReapplies() {
        val notifications = PreviewNotifications()
        val previewUseCase = Preview.Builder().build()
        previewUseCase.observe(notifications)
        engine.boundPreview = previewUseCase
        val view = PreviewView(context)
        engine.attachPreview(view)

        engine.detachPreview(view)

        assertNull("解绑时必须摘除 SurfaceProvider", previewUseCase.surfaceProviderOrNull)
        engine.attachPreview(view)
        assertEquals("解绑后重新绑定要再设置一次", 2, notifications.active)
        assertSame(view.surfaceProvider, previewUseCase.surfaceProviderOrNull)
    }

    @Test
    fun stoppingOrReleasingResetsSurfaceProvider() {
        val notifications = PreviewNotifications()
        val view = PreviewView(context)
        val firstUseCase = Preview.Builder().build()
        firstUseCase.observe(notifications)
        engine.boundPreview = firstUseCase
        engine.attachPreview(view)

        runBlocking { engine.stop() }
        // 重绑会产生新的 Preview 用例，这里模拟绑定完成后取景控件再次被交给内核。
        val nextUseCase = Preview.Builder().build()
        nextUseCase.observe(notifications)
        engine.boundPreview = nextUseCase
        engine.attachPreview(view)

        assertEquals("停止后必须复位，新的 Preview 用例要重新设置", 2, notifications.active)
        assertSame(view.surfaceProvider, nextUseCase.surfaceProviderOrNull)

        engine.release()

        assertEquals("释放时必须摘除 SurfaceProvider", 1, notifications.inactive)
        assertNull(nextUseCase.surfaceProviderOrNull)
    }

    @Test
    fun targetRotationTracksDisplayRotationChanges() {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        shadowOf(display).setRotation(Surface.ROTATION_0)
        engine.attachPreview(PreviewView(context))
        assertEquals(Surface.ROTATION_0, engine.privateField("targetRotation"))

        shadowOf(display).setRotation(Surface.ROTATION_90)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("显示旋转变化后必须同步目标旋转", Surface.ROTATION_90, engine.privateField("targetRotation"))
    }

    @Test
    fun frameAnalysisRotationFollowsDisplayRotation() {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        shadowOf(display).setRotation(Surface.ROTATION_0)
        engine.setFrameAnalyzer(DuskFrameAnalyzer { })
        engine.attachPreview(PreviewView(context))
        val analysis = engine.privateField("imageAnalysis") as ImageAnalysis
        assertEquals(Surface.ROTATION_0, analysis.targetRotation)

        shadowOf(display).setRotation(Surface.ROTATION_90)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("分析帧的 rotationDegrees 依赖用例目标旋转，必须同步", Surface.ROTATION_90, analysis.targetRotation)
    }

    @Test
    fun setLensDuringRecordingDefersRebindUntilRecordingFinishes() {
        engine.setPrivateField("recordingActive", true)

        engine.setLens(DuskLens.FRONT)

        assertEquals(DuskLens.FRONT, engine.privateField("lens"))
        assertEquals("录像期间切镜头只能标记待重绑", true, engine.privateField("pendingLensRebind"))

        engine.handleRecordingFinished(success = true)

        assertEquals(false, engine.privateField("pendingLensRebind"))
    }

    @Test
    fun setFrameAnalyzerDuringRecordingDefersRebindAndCancelsWhenCleared() {
        engine.setPrivateField("recordingActive", true)
        val analyzer = DuskFrameAnalyzer { }

        engine.setFrameAnalyzer(analyzer)
        assertSame(analyzer, engine.privateField("analyzer"))
        assertEquals("录像中新增分析用例必须延后绑定", true, engine.privateField("pendingAnalyzerRebind"))

        engine.setFrameAnalyzer(null)
        assertNull(engine.privateField("analyzer"))
        assertEquals("录像中没有已绑定分析用例时取消无需重绑", false, engine.privateField("pendingAnalyzerRebind"))
    }

    @Test
    fun failedRecordingDropsDeferredRebinds() {
        engine.setPrivateField("recordingActive", true)
        engine.setLens(DuskLens.FRONT)

        engine.handleRecordingFinished(success = false)

        assertEquals(false, engine.privateField("pendingLensRebind"))
    }

    @Test
    fun prepareFailureCleansPendingRecordingAndCancelsDeferred() = runBlocking {
        val deferred = CompletableDeferred<DuskCapturedVideo>()

        val error = runCatching {
            engine.beginRecording(deferred) { throw IllegalStateException("prepareRecording 失败") }
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue("启动失败后必须取消未完成的 deferred", deferred.isCancelled)
        val stopError = runCatching { engine.stopRecording() }.exceptionOrNull()
        assertTrue("失败清理后不得残留可等待的录像", stopError is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (stopError as DuskCameraException).error)
    }

    @Test
    fun staleFinalizeDoesNotFinishRecordingStartedLater() {
        val stale = CompletableDeferred<DuskCapturedVideo>()
        val current = CompletableDeferred<DuskCapturedVideo>()
        markRecording(current)
        engine.setLens(DuskLens.FRONT)

        engine.handleFinalized(
            deferred = stale,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("迟到的旧终结事件不得结束新开始的录像", true, engine.privateField("recordingActive"))
        assertEquals("新录像期间挂起的切镜头不得被旧事件丢弃", true, engine.privateField("pendingLensRebind"))
        assertSame("旧事件不得改写新录像的等待", current, engine.privateField("pendingVideo"))
        assertTrue("旧事件不得替别的录像完成等待", !stale.isCompleted)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun finalizeLeavesRecordingStartedByCallerUntouched() {
        val finishing = CompletableDeferred<DuskCapturedVideo>()
        val restarted = CompletableDeferred<DuskCapturedVideo>()
        markRecording(finishing)
        // 等待方在 complete 内同步恢复（主线程立即调度下 stopRecording 就是如此）：
        // 一恢复就开始下一段录像，并在新录像里切换镜头。
        finishing.invokeOnCompletion {
            markRecording(restarted)
            engine.setLens(DuskLens.FRONT)
        }

        engine.handleFinalized(
            deferred = finishing,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("调用方已开始新录像时旧录像不得再做收尾", true, engine.privateField("recordingActive"))
        assertEquals("新录像期间挂起的切镜头不得被旧录像的收尾丢弃", true, engine.privateField("pendingLensRebind"))
        assertTrue(errors.isEmpty())
    }

    @Test
    fun finalizeStillEndsRecordingWhenCallerStoppedWaiting() {
        val finishing = CompletableDeferred<DuskCapturedVideo>()
        markRecording(finishing)
        // 调用方取消等待时，stopRecording 的 finally 会清空等待句柄。
        engine.setPrivateField("pendingVideo", null)

        engine.handleFinalized(
            deferred = finishing,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("等待方已取消也必须结束录像状态，否则之后的切镜头会一直被延后", false, engine.privateField("recordingActive"))
        assertTrue(errors.isEmpty())
    }

    @Test
    fun failedFinalizeDoesNotReportErrorOverRecordingRestartedByCaller() {
        val finishing = CompletableDeferred<DuskCapturedVideo>()
        val restarted = CompletableDeferred<DuskCapturedVideo>()
        markRecording(finishing)
        // 调用方在 completeExceptionally 内同步恢复：拿到失败后立刻开始下一段录像。
        finishing.invokeOnCompletion { cause -> if (cause != null) markRecording(restarted) }

        engine.handleFinalized(
            deferred = finishing,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertSame(restarted, engine.privateField("pendingVideo"))
        assertEquals(true, engine.privateField("recordingActive"))
        assertTrue("新录像开始后不得再回报上一段录像的失败", errors.isEmpty())
    }

    @Test
    fun failedFinalizeDoesNotReportErrorAfterCallerStoppedCamera() {
        val finishing = CompletableDeferred<DuskCapturedVideo>()
        markRecording(finishing)
        finishing.invokeOnCompletion { cause -> if (cause != null) runBlocking { engine.stop() } }

        engine.handleFinalized(
            deferred = finishing,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("相机已被调用方停止，不再回报上一段录像的失败", errors.isEmpty())
        assertEquals(false, engine.privateField("recordingActive"))
    }

    @Test
    fun analyzerFailureLogsOnceClosesFrameOnceAndStopsDelivery() {
        val logs = captureLogs()
        var analyzed = 0
        val failure = IllegalStateException("分析失败")
        val analyzer = DuskFrameAnalyzer {
            analyzed++
            throw failure
        }
        engine.setFrameAnalyzer(analyzer)
        val boundAnalysis = requireNotNull(engine.boundImageAnalysis)
        val adapter = requireNotNull(boundAnalysis.installedAnalyzer)
        val frames = List(3) { FakeImageProxy() }

        frames.forEach { adapter.analyze(it) }

        assertEquals("分析器抛异常后不得再向它投递", 1, analyzed)
        assertTrue("每帧缓冲只能关闭一次", frames.all { it.closeCount == 1 })
        assertEquals(listOf(LogLevel.WARN), logs.map { it.first })
        assertSame("日志必须带上原始异常", failure, logs.single().second)
        assertTrue("分析器异常不得回报错误", errors.isEmpty())
        assertNull("抛异常的分析器必须被摘除", engine.privateField("analyzer"))
        assertNull("已绑定的分析用例不得继续向它投递", boundAnalysis.installedAnalyzer)
    }

    @Test
    fun analyzerFailureDuringRecordingKeepsRecordingState() {
        captureLogs()
        val analyzer = DuskFrameAnalyzer { throw IllegalStateException("分析失败") }
        engine.setFrameAnalyzer(analyzer)
        val adapter = requireNotNull(engine.boundImageAnalysis?.installedAnalyzer)
        engine.setPrivateField("recordingActive", true)
        engine.setPrivateField("pendingLensRebind", true)

        adapter.analyze(FakeImageProxy())

        assertEquals("录像状态不得被分析器异常改写", true, engine.privateField("recordingActive"))
        assertEquals("录像中已挂起的切镜头标记不受影响", true, engine.privateField("pendingLensRebind"))
        assertEquals("摘除分析器不得安排用例重绑", false, engine.privateField("pendingAnalyzerRebind"))
        assertTrue(errors.isEmpty())
    }

    @Test
    fun sameAnalyzerInstanceIsLoggedOnlyOnce() {
        val logs = captureLogs()
        val analyzer = DuskFrameAnalyzer { throw IllegalStateException("分析失败") }

        // 宿主重新注册同一个分析器实例：会再尝试投递，但不会重复记录日志。
        repeat(2) {
            engine.setFrameAnalyzer(analyzer)
            requireNotNull(engine.boundImageAnalysis?.installedAnalyzer).analyze(FakeImageProxy())
        }

        assertEquals(1, logs.size)

        engine.setFrameAnalyzer(DuskFrameAnalyzer { throw IllegalStateException("另一个分析器失败") })
        requireNotNull(engine.boundImageAnalysis?.installedAnalyzer).analyze(FakeImageProxy())

        assertEquals("不同的分析器实例失败时各记录一次", 2, logs.size)
    }

    @Test
    fun failureOfReplacedAnalyzerDoesNotTouchTheNewOne() {
        val logs = captureLogs()
        val analyzer = DuskFrameAnalyzer { throw IllegalStateException("分析失败") }
        val replacement = DuskFrameAnalyzer { }
        engine.setFrameAnalyzer(analyzer)
        val staleAdapter = requireNotNull(engine.boundImageAnalysis?.installedAnalyzer)

        // 失败处理执行前宿主已经换上新分析器，旧回调此时才报出异常。
        engine.setFrameAnalyzer(replacement)
        val currentAnalysis = engine.boundImageAnalysis
        staleAdapter.analyze(FakeImageProxy())

        assertEquals(1, logs.size)
        assertSame(replacement, engine.privateField("analyzer"))
        assertSame("新分析器的用例不得被旧回调摘除", currentAnalysis, engine.boundImageAnalysis)
        assertNotNull(requireNotNull(currentAnalysis).installedAnalyzer)
        assertTrue(errors.isEmpty())
    }

    /** 把引擎置为“某段录像进行中”：单元测试拿不到 CameraX 的 Recording，只能直接写入内部状态。 */
    private fun markRecording(deferred: CompletableDeferred<DuskCapturedVideo>) {
        engine.setPrivateField("trackedRecording", deferred)
        engine.setPrivateField("pendingVideo", deferred)
        engine.setPrivateField("recordingActive", true)
    }

    private fun CameraXDuskCameraEngine.privateField(name: String): Any? =
        CameraXDuskCameraEngine::class.java.getDeclaredField(name).apply { isAccessible = true }.get(this)

    private fun CameraXDuskCameraEngine.setPrivateField(name: String, value: Any?) {
        CameraXDuskCameraEngine::class.java.getDeclaredField(name).apply { isAccessible = true }.set(this, value)
    }
}
