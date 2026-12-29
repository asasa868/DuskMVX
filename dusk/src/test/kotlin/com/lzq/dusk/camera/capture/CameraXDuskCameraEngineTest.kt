/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 录像终结事件测试
 *
 * 录像失败终结时除了让 stopRecording 抛出异常，还必须通过监听器把错误回报给状态机；
 * 同一次终结只处理一次，成功路径不产生错误通知，失败回调也不会覆盖之后新开的录像。
 * 录像由 [RecordingSession] 状态机处理，这里沿内核的开录入口驱动真实的 startRecording 与 stopRecording，
 * 覆盖旧录像的迟到回调、快速停启、相机 stop / release 之后的收尾与输出地址的有效性。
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
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.ResolvableFuture
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.support.TestPluginContext
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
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
    private val progress = mutableListOf<Long>()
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

                override fun onRecordingProgress(elapsedMs: Long) {
                    progress += elapsedMs
                }
            },
        )
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun lateProviderCannotBindAfterStopOrRelease() = runBlocking<Unit> {
        // 取尚未初始化的进程级提供方，不启动真实相机。若代码尝试绑定，测试会观察到异常或残留引用。
        val provider = ProcessCameraProvider::class.java.getDeclaredField("sAppInstance")
            .apply { isAccessible = true }.get(null) as ProcessCameraProvider
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        for (release in listOf(false, true)) {
            val pending = ResolvableFuture.create<ProcessCameraProvider>()
            val options = DuskCameraOptions(95, DuskVideoQuality.HD, Executor { it.run() })
            val waiting = CameraXDuskCameraEngine(context, options) { pending }
            val startup = async(start = CoroutineStart.UNDISPATCHED) { waiting.start(owner, DuskLens.BACK) }
            assertTrue("提供方尚未返回，启动应处于等待中", startup.isActive)

            if (release) waiting.release() else waiting.stop()
            assertFalse("终止本实例不能取消进程共享的提供方", pending.isCancelled)
            pending.set(provider)
            shadowOf(Looper.getMainLooper()).idle()
            startup.await()

            assertNull(waiting.privateField("provider"))
            assertNull(waiting.privateField("lifecycleOwner"))
            assertNull(waiting.privateField("camera"))
            waiting.release()
        }
    }

    private class CapturedLogs(
        val entries: List<Pair<LogLevel, Throwable?>>,
        private val drainAction: () -> Unit,
    ) {
        fun drain() = drainAction()
    }

    /** 安装捕获日志的日志插件，返回可显式排空的「级别 → 异常」列表。 */
    private fun captureLogs(): CapturedLogs {
        val container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        val entries = CopyOnWriteArrayList<Pair<LogLevel, Throwable?>>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { level, _, _, throwable -> entries += level to throwable }
        }
        LoggingPlugin.install(TestPluginContext(context, container), config)
        val state = requireNotNull(container.logState)
        return CapturedLogs(entries) {
            state.close()
            runBlocking { state.awaitClosed() }
        }
    }

    @Test
    fun finalizeErrorReportsOnceAndFailsPendingRecording() {
        val ticket = startFakeRecording()

        engine.handleFinalized(
            ticket = ticket,
            failed = true,
            error = 7,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        val failure = runCatching { ticket.result.getCompleted() }.exceptionOrNull()
        assertTrue("录像失败必须让等待方收到异常", failure is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (failure as DuskCameraException).error)
        assertEquals("错误必须回报给状态机，界面才能离开录像中", listOf(DuskCameraError.RECORDING_FAILED), errors)

        engine.handleFinalized(
            ticket = ticket,
            failed = true,
            error = 7,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )
        assertEquals("同一次终结只能通知一次", 1, errors.size)
    }

    @Test
    fun finalizeSuccessDeliversVideoWithoutError() {
        val ticket = startFakeRecording()
        val uri = Uri.parse("content://dusk/video.mp4")

        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = uri,
            legacyFile = null,
        )

        assertEquals(uri, ticket.result.getCompleted().uri)
        assertTrue("成功路径不得回报错误", errors.isEmpty())
    }

    @Test
    fun repeatedSuccessFinalizeDoesNotChangeResult() {
        val ticket = startFakeRecording()
        val first = Uri.parse("content://dusk/first.mp4")
        val second = Uri.parse("content://dusk/second.mp4")

        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = first,
            legacyFile = null,
        )
        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = second,
            legacyFile = null,
        )

        assertEquals(first, ticket.result.getCompleted().uri)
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
        startFakeRecording()

        // 录像期间界面重组：取景控件与 Preview 用例都没有变化。
        engine.attachPreview(view)

        assertEquals("录像期间仅重组界面不得再次设置 SurfaceProvider", 1, notifications.active)
        assertEquals(true, engine.recordingSession.isRecording)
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
        val ticket = startFakeRecording()

        engine.setLens(DuskLens.FRONT)

        assertEquals(DuskLens.FRONT, engine.privateField("lens"))
        assertEquals("录像期间切镜头只能标记待重绑", true, engine.recordingSession.pendingLensRebind)

        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals(false, engine.recordingSession.pendingLensRebind)
    }

    @Test
    fun setFrameAnalyzerDuringRecordingDefersRebindAndCancelsWhenCleared() {
        startFakeRecording()
        val analyzer = DuskFrameAnalyzer { }

        engine.setFrameAnalyzer(analyzer)
        assertSame(analyzer, engine.privateField("analyzer"))
        assertEquals("录像中新增分析用例必须延后绑定", true, engine.recordingSession.pendingAnalyzerRebind)

        engine.setFrameAnalyzer(null)
        assertNull(engine.privateField("analyzer"))
        assertEquals("录像中没有已绑定分析用例时取消无需重绑", false, engine.recordingSession.pendingAnalyzerRebind)
    }

    @Test
    fun failedRecordingDropsDeferredRebinds() {
        val ticket = startFakeRecording()
        engine.setLens(DuskLens.FRONT)

        engine.handleFinalized(
            ticket = ticket,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertEquals(false, engine.recordingSession.pendingLensRebind)
    }

    @Test
    fun prepareFailureCleansPendingRecordingAndCancelsDeferred() = runBlocking {
        var issued: RecordingSession.Ticket? = null

        val error = runCatching {
            startFakeRecording { ticket ->
                issued = ticket
                throw IllegalStateException("prepareRecording 失败")
            }
        }.exceptionOrNull()
        val ticket = checkNotNull(issued)

        assertTrue(error is IllegalStateException)
        assertTrue("启动失败后必须取消未完成的 deferred", ticket.result.isCancelled)
        assertEquals(false, engine.recordingSession.isRecording)
        val stopError = runCatching { engine.stopRecording() }.exceptionOrNull()
        assertTrue("失败清理后不得残留可等待的录像", stopError is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (stopError as DuskCameraException).error)

        // 清理之后调用方可以直接重试，新录像拿到新的凭据。
        val retried = startFakeRecording()
        assertNotSame(ticket, retried)
        assertEquals(true, engine.recordingSession.isRecording)
    }

    @Test
    fun staleFinalizeDoesNotFinishRecordingStartedLater() {
        val stale = startFakeRecording()
        runBlocking { engine.stop() }
        val current = startFakeRecording()
        engine.setLens(DuskLens.FRONT)

        engine.handleFinalized(
            ticket = stale,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("迟到的旧终结事件不得结束新开始的录像", true, engine.recordingSession.isRecording)
        assertEquals("新录像期间挂起的切镜头不得被旧事件丢弃", true, engine.recordingSession.pendingLensRebind)
        assertSame("旧事件不得改写新录像的等待", current, engine.recordingSession.active)
        assertTrue("旧事件不得替别的录像完成等待", stale.result.isCancelled)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun finalizeLeavesRecordingStartedByCallerUntouched() {
        val finishing = startFakeRecording()
        // 等待方在 complete 内同步恢复（主线程立即调度下 stopRecording 就是如此）：
        // 一恢复就开始下一段录像，并在新录像里切换镜头。
        finishing.result.invokeOnCompletion {
            startFakeRecording()
            engine.setLens(DuskLens.FRONT)
        }

        engine.handleFinalized(
            ticket = finishing,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("调用方已开始新录像时旧录像不得再做收尾", true, engine.recordingSession.isRecording)
        assertEquals("新录像期间挂起的切镜头不得被旧录像的收尾丢弃", true, engine.recordingSession.pendingLensRebind)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun finalizeStillEndsRecordingWhenCallerStoppedWaiting() {
        val finishing = startFakeRecording()
        // 调用方取消等待后离开，录像仍在收尾：之后送达的终结事件必须照常结束录像。
        runBlocking {
            val waiter = recordingWaiter()
            assertTrue("前提：等待方已挂起", waiter.isActive)
            waiter.cancelAndJoin()
        }
        assertTrue("前提：等待方取消后录像仍在收尾", engine.recordingSession.isRecording)

        engine.handleFinalized(
            ticket = finishing,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals("等待方已取消也必须结束录像状态，否则之后的切镜头会一直被延后", false, engine.recordingSession.isRecording)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun failedFinalizeDoesNotReportErrorOverRecordingRestartedByCaller() {
        val finishing = startFakeRecording()
        var restarted: RecordingSession.Ticket? = null
        // 调用方在 completeExceptionally 内同步恢复：拿到失败后立刻开始下一段录像。
        finishing.result.invokeOnCompletion { cause -> if (cause != null) restarted = startFakeRecording() }

        engine.handleFinalized(
            ticket = finishing,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertSame(restarted, engine.recordingSession.active)
        assertEquals(true, engine.recordingSession.isRecording)
        assertTrue("新录像开始后不得再回报上一段录像的失败", errors.isEmpty())
    }

    @Test
    fun failedFinalizeDoesNotReportErrorAfterCallerStoppedCamera() {
        val finishing = startFakeRecording()
        finishing.result.invokeOnCompletion { cause -> if (cause != null) runBlocking { engine.stop() } }

        engine.handleFinalized(
            ticket = finishing,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("相机已被调用方停止，不再回报上一段录像的失败", errors.isEmpty())
        assertEquals(false, engine.recordingSession.isRecording)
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
        logs.drain()

        assertEquals("分析器抛异常后不得再向它投递", 1, analyzed)
        assertTrue("每帧缓冲只能关闭一次", frames.all { it.closeCount == 1 })
        assertEquals(listOf(LogLevel.WARN), logs.entries.map { it.first })
        assertSame("日志必须带上原始异常", failure, logs.entries.single().second)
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
        startFakeRecording()
        engine.setLens(DuskLens.FRONT)

        adapter.analyze(FakeImageProxy())

        assertEquals("录像状态不得被分析器异常改写", true, engine.recordingSession.isRecording)
        assertEquals("录像中已挂起的切镜头标记不受影响", true, engine.recordingSession.pendingLensRebind)
        assertEquals("摘除分析器不得安排用例重绑", false, engine.recordingSession.pendingAnalyzerRebind)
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

        engine.setFrameAnalyzer(DuskFrameAnalyzer { throw IllegalStateException("另一个分析器失败") })
        requireNotNull(engine.boundImageAnalysis?.installedAnalyzer).analyze(FakeImageProxy())
        logs.drain()

        assertEquals("同一分析器实例只记一次，不同实例各记一次", 2, logs.entries.size)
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
        logs.drain()

        assertEquals(1, logs.entries.size)
        assertSame(replacement, engine.privateField("analyzer"))
        assertSame("新分析器的用例不得被旧回调摘除", currentAnalysis, engine.boundImageAnalysis)
        assertNotNull(requireNotNull(currentAnalysis).installedAnalyzer)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun stopRecordingWaiterLeavesRecordingStartedOnResumeUntouched() = runBlocking<Unit> {
        val first = startFakeRecording()
        val secondUri = Uri.parse("content://dusk/second.mp4")
        val firstWaiter = recordingWaiter()
        assertTrue("前提：等待方已挂起等待第一段录像", firstWaiter.isActive)
        // 等待方在 complete 内同步恢复，拿到结果后立刻开始第二段录像。
        var second: RecordingSession.Ticket? = null
        first.result.invokeOnCompletion { second = startFakeRecording() }

        engine.handleFinalized(
            ticket = first,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals(savedUri, firstWaiter.await().uri)
        assertSame("等待方恢复后已开始第二段录像", second, engine.recordingSession.active)
        val secondWaiter = recordingWaiter()
        assertTrue("第一段录像的等待方返回后不得清掉第二段录像的等待", secondWaiter.isActive)
        engine.handleFinalized(
            ticket = checkNotNull(second),
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = secondUri,
            legacyFile = null,
        )
        assertEquals(secondUri, secondWaiter.await().uri)
    }

    @Test
    fun stopDropsAnalysisUseCaseAndKeepsRegisteredAnalyzer() {
        val analyzer = DuskFrameAnalyzer { }
        engine.setFrameAnalyzer(analyzer)
        assertNotNull("前提：分析用例已创建", engine.boundImageAnalysis)

        runBlocking { engine.stop() }

        assertNull("停止后不得继续持有带订阅的分析用例", engine.boundImageAnalysis)
        assertSame("已注册的帧分析器必须保留，重启时据此重建", analyzer, engine.privateField("analyzer"))
    }

    @Test
    fun rejectedStartLeavesInFlightRecordingUntouched() {
        val inFlight = startFakeRecording()

        val error = runCatching { startFakeRecording() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (error as DuskCameraException).error)
        assertTrue("被拒绝的开录不得结束仍在进行的录像", engine.recordingSession.isRecording)
        assertSame("被拒绝的开录不得顶替在办录像", inFlight, engine.recordingSession.active)
        val video = runBlocking {
            val waiter = recordingWaiter()
            assertTrue("在办录像的等待不得丢失", waiter.isActive)
            engine.handleFinalized(
                ticket = inFlight,
                failed = false,
                error = VideoRecordEvent.Finalize.ERROR_NONE,
                outputUri = savedUri,
                legacyFile = null,
            )
            waiter.await()
        }
        assertEquals("被拒绝的开录之后，在办录像仍能正常结束", savedUri, video.uri)
    }

    @Test
    fun lateCallbacksOfStoppedRecordingDoNotTouchRestartedRecording() = runBlocking<Unit> {
        val stoppedHandle = FakeRecordingHandle()
        val stopped = startFakeRecording { stoppedHandle }
        engine.stop()
        assertEquals("停止相机必须立即关闭在办录像", 1, stoppedHandle.closeCount)

        val restarted = startFakeRecording()
        val waiter = recordingWaiter()
        assertTrue("前提：新录像的等待方已挂起", waiter.isActive)
        engine.setLens(DuskLens.FRONT)

        // 旧录像的终结与进度事件在相机重启之后才送达，成功与失败各来一次。
        engine.handleRecordingStatus(ticket = stopped, elapsedMs = 900L)
        engine.handleFinalized(
            ticket = stopped,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = Uri.parse("content://dusk/old.mp4"),
            legacyFile = null,
        )
        engine.handleFinalized(
            ticket = stopped,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("旧录像的迟到回调不得结束新录像", engine.recordingSession.isRecording)
        assertSame(restarted, engine.recordingSession.active)
        assertTrue("新录像期间挂起的切镜头不得被旧事件丢弃", engine.recordingSession.pendingLensRebind)
        assertTrue("旧事件不得替别的录像完成等待", waiter.isActive)
        assertTrue("旧录像的迟到进度不得上报", progress.isEmpty())
        assertTrue("旧录像的迟到失败不得回报", errors.isEmpty())

        engine.handleRecordingStatus(ticket = restarted, elapsedMs = 300L)
        engine.handleFinalized(
            ticket = restarted,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )
        assertEquals(savedUri, waiter.await().uri)
        assertEquals(listOf(300L), progress)
    }

    @Test
    fun lateFailureOfStoppedRecordingIsNotReported() = runBlocking<Unit> {
        val stopped = startFakeRecording()
        engine.stop()

        engine.handleFinalized(
            ticket = stopped,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("相机已停止，旧录像的迟到失败不得回报", errors.isEmpty())
        assertEquals(false, engine.recordingSession.isRecording)
        val stopError = runCatching { engine.stopRecording() }.exceptionOrNull()
        assertTrue("相机停止后没有可等待的录像", stopError is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (stopError as DuskCameraException).error)
    }

    @Test
    fun finalizeAndProgressAfterReleaseNeverReachListener() = runBlocking<Unit> {
        val handle = FakeRecordingHandle()
        val ticket = startFakeRecording { handle }
        val waiter = recordingWaiter()
        assertTrue("前提：等待方已挂起", waiter.isActive)

        engine.release()

        assertEquals("释放必须立即关闭在办录像", 1, handle.closeCount)
        // 等待方的恢复排在本协程的事件循环里，等它跑完再核对它收到的是取消。
        waiter.join()
        assertTrue("等待方必须收到取消", waiter.isCancelled)

        engine.handleRecordingStatus(ticket = ticket, elapsedMs = 500L)
        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )
        engine.handleFinalized(
            ticket = ticket,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("释放后不得再上报录像进度", progress.isEmpty())
        assertTrue("释放后迟到的终结事件不得回报错误", errors.isEmpty())
        val restartError = runCatching { engine.startRecording() }.exceptionOrNull()
        assertTrue("释放后不能开录", restartError is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (restartError as DuskCameraException).error)
        val stopError = runCatching { engine.stopRecording() }.exceptionOrNull()
        assertTrue("释放后没有可等待的录像", stopError is DuskCameraException)
    }

    @Test
    fun stoppedCameraAcceptsNewRecordingWithFreshTicket() = runBlocking<Unit> {
        val first = startFakeRecording()
        engine.stop()
        assertTrue("相机停止后旧录像的等待已被取消", first.result.isCancelled)

        // 相机重新启动并绑定用例之后，开录入口再次就位。
        val second = startFakeRecording()

        assertNotSame("重启后的录像必须持有新的凭据", first, second)
        assertEquals(true, engine.recordingSession.isRecording)
        val waiter = recordingWaiter()
        assertTrue("前提：等待方已挂起", waiter.isActive)
        engine.handleFinalized(
            ticket = second,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )
        assertEquals(savedUri, waiter.await().uri)
        assertEquals("录像结束后回到空闲", false, engine.recordingSession.isRecording)
    }

    @Test
    fun quickStopAndRestartGivesEachRecordingItsOwnResult() = runBlocking<Unit> {
        val secondUri = Uri.parse("content://dusk/second.mp4")
        val first = startFakeRecording()
        val firstWaiter = recordingWaiter()
        assertTrue("前提：第一段录像的等待方已挂起", firstWaiter.isActive)
        engine.handleFinalized(
            ticket = first,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = null,
        )

        assertEquals(savedUri, firstWaiter.await().uri)
        // 拿到结果后立刻开始下一段录像，此时旧录像的重复终结事件才到。
        val second = startFakeRecording()
        val secondWaiter = recordingWaiter()
        assertTrue("前提：第二段录像的等待方已挂起", secondWaiter.isActive)
        engine.handleFinalized(
            ticket = first,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = Uri.parse("content://dusk/duplicate.mp4"),
            legacyFile = null,
        )
        engine.handleFinalized(
            ticket = first,
            failed = true,
            error = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        assertTrue("旧录像的重复终结不得改写新录像", engine.recordingSession.isRecording)
        assertSame(second, engine.recordingSession.active)
        assertTrue("旧录像的重复终结不得替新录像完成等待", secondWaiter.isActive)
        assertTrue("旧录像的重复终结不得回报错误", errors.isEmpty())

        engine.handleFinalized(
            ticket = second,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = secondUri,
            legacyFile = null,
        )
        assertEquals(secondUri, secondWaiter.await().uri)
    }

    @Test
    fun releaseClosesOnlyEngineOwnedAnalysisExecutor() {
        val owned = CameraXDuskCameraEngine(
            context = context,
            options = DuskCameraOptions(photoQuality = 95, videoQuality = DuskVideoQuality.HD, analyzerExecutor = null),
        )
        val ownedExecutor = owned.privateField("analysisExecutor") as java.util.concurrent.ExecutorService
        val hostExecutor = Executors.newSingleThreadExecutor()
        val borrowed = CameraXDuskCameraEngine(
            context = context,
            options = DuskCameraOptions(photoQuality = 95, videoQuality = DuskVideoQuality.HD, analyzerExecutor = hostExecutor),
        )
        try {
            runBlocking { owned.stop() }

            assertFalse("相机停止只是解绑，内核自己的执行器要留给重启", ownedExecutor.isShutdown)

            borrowed.release()

            assertFalse("宿主自带的执行器不归内核处置", hostExecutor.isShutdown)
            owned.release()
            assertTrue("释放时必须关闭内核自己创建的执行器", ownedExecutor.isShutdown)
        } finally {
            hostExecutor.shutdownNow()
        }
    }

    @Test
    fun finalizeWithoutOutputFailsInsteadOfDeliveringEmptyUri() {
        val ticket = startFakeRecording()

        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = Uri.EMPTY,
            legacyFile = null,
        )

        val failure = runCatching { ticket.result.getCompleted() }.exceptionOrNull()
        assertTrue("没有输出地址的录像不得当作成功", failure is DuskCameraException)
        failure as DuskCameraException
        assertEquals(DuskCameraError.RECORDING_FAILED, failure.error)
        assertEquals("dusk_error_camera_recording_result_missing_saved_uri", failure.errorKey.value)
        assertEquals(
            DuskErrorText.resolve(
                context,
                DuskErrorKey("dusk_error_camera_recording_result_missing_saved_uri"),
            ),
            failure.message,
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals("录像结果缺少保存地址", failure.localizedMessage(context))
        assertEquals("录像失败必须回报给状态机", listOf(DuskCameraError.RECORDING_FAILED), errors)
        assertEquals(false, engine.recordingSession.isRecording)
    }

    @Test
    fun legacyFileOutsideProviderRootsFallsBackToCameraXOutputUri() {
        val ticket = startFakeRecording()
        // 回退文件不在 FileProvider 登记的目录里，转不成 content:// 地址。
        val legacyFile = File(context.cacheDir, "outside/Dusk_outside.mp4")

        engine.handleFinalized(
            ticket = ticket,
            failed = false,
            error = VideoRecordEvent.Finalize.ERROR_NONE,
            outputUri = savedUri,
            legacyFile = legacyFile,
        )

        assertEquals("回退文件转不成 content:// 时必须退回 CameraX 给出的地址", savedUri, ticket.result.getCompleted().uri)
        assertTrue(errors.isEmpty())
    }

    /**
     * 让内核经开录入口开始一段假录像，返回状态机签发的凭据。
     *
     * 单元测试没有真实相机，录像用例不会绑定，这里直接登记开录入口；终结事件由用例手动送达。
     *
     * @param launch 假的开录动作，默认交出一个可计数的句柄；抛异常即模拟 CameraX 拒绝开录或启动失败。
     */
    private fun startFakeRecording(
        launch: (RecordingSession.Ticket) -> RecordingHandle = { FakeRecordingHandle() },
    ): RecordingSession.Ticket {
        var issued: RecordingSession.Ticket? = null
        engine.boundRecordingStarter = RecordingStarter { ticket ->
            issued = ticket
            launch(ticket)
        }
        engine.startRecording()
        return checkNotNull(issued) { "状态机没有为这段录像签发凭据" }
    }

    /** 挂起一个等待结束录像的调用方：立刻执行到挂起点，之后由用例送达终结事件再唤醒。 */
    private fun CoroutineScope.recordingWaiter(): Deferred<DuskCapturedVideo> =
        async(start = CoroutineStart.UNDISPATCHED) { engine.stopRecording() }

    private fun CameraXDuskCameraEngine.privateField(name: String): Any? =
        CameraXDuskCameraEngine::class.java.getDeclaredField(name).apply { isAccessible = true }.get(this)
}
