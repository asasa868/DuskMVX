/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:18
 * @version 2.3.0
 * @description: 相机状态机测试
 *
 * 用假内核覆盖启动/停止、镜头切换、闪光、缩放夹取、拍照与录像、
 * 权限拒绝映射、帧分析器启停以及释放后行为；不依赖设备或真实相机。
 * 分析器异常的两个用例把帧分析交给真实 CameraX 内核处理，其余指令仍走替身。
 */
package com.lzq.dusk.camera

import android.Manifest
import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.CameraXDuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.camera.capture.DuskCameraPermissionChecker
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.capture.FakeImageProxy
import com.lzq.dusk.camera.capture.boundImageAnalysis
import com.lzq.dusk.camera.capture.installedAnalyzer
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskCameraTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val owner = TestLifecycleOwner()

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun startWithoutCameraPermissionStopsAtPermissionDenied() = runTest {
        val (camera, engine) = newCamera(permissions = emptySet())

        camera.start(owner)

        assertEquals(DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED), camera.state.value)
        assertEquals("权限缺失时不得绑定相机", 0, engine.startCalls)
    }

    @Test
    fun startAndStopPublishReadyAndIdle() = runTest {
        val (camera, engine) = newCamera()

        camera.start(owner, DuskLens.BACK)

        assertEquals(
            DuskCameraState.Ready(DuskLens.BACK, 1f, DuskFlashMode.OFF),
            camera.state.value,
        )
        assertEquals(1, engine.startCalls)
        assertSame(owner, engine.lifecycleOwner)

        camera.stop()

        assertEquals(DuskCameraState.Idle, camera.state.value)
        assertEquals(1, engine.stopCalls)
    }

    @Test
    fun stopWhenNotStartedIsSafe() = runTest {
        val (camera, engine) = newCamera()

        camera.stop()

        assertEquals(DuskCameraState.Idle, camera.state.value)
        assertEquals(0, engine.stopCalls)
    }

    @Test
    fun stopDuringStartupTerminatesEngineAndKeepsIdleAfterLateReturn() = runTest {
        val (camera, engine) = newCamera()
        val gate = CompletableDeferred<Unit>()
        engine.beforeStart = { gate.await() }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) { camera.start(owner) }

        camera.stop()
        gate.complete(Unit)
        startup.join()

        assertEquals(1, engine.stopCalls)
        assertEquals(DuskCameraState.Idle, camera.state.value)
        assertNull(engine.lastZoom)
    }

    @Test
    fun releaseDuringStartupKeepsResourcesReleasedAndIgnoresLateReturn() = runTest {
        val (camera, engine) = newCamera()
        val gate = CompletableDeferred<Unit>()
        engine.beforeStart = { gate.await() }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) { camera.start(owner) }
        camera.setFrameAnalyzer { }

        camera.release()
        gate.complete(Unit)
        startup.join()

        assertTrue(engine.released)
        assertNull(engine.analyzer)
        assertEquals(DuskCameraState.Idle, camera.state.value)
        assertNull(engine.lastZoom)
    }

    @Test
    fun callerCancellationDuringStartupStopsEngineAndAllowsRestart() = runTest {
        val (camera, engine) = newCamera()
        val gate = CompletableDeferred<Unit>()
        engine.beforeStart = { gate.await() }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) { camera.start(owner) }

        startup.cancelAndJoin()

        assertTrue(startup.isCancelled)
        assertEquals(1, engine.stopCalls)
        assertEquals(DuskCameraState.Idle, camera.state.value)
        engine.beforeStart = {}
        camera.start(owner, DuskLens.FRONT)
        assertEquals(DuskCameraState.Ready(DuskLens.FRONT, 1f, DuskFlashMode.OFF), camera.state.value)
    }

    @Test
    fun stopDuringPermissionRequestCancelsStartupBeforeBinding() = runTest {
        val (camera, engine) = newCamera()
        val callback = CompletableDeferred<(Map<String, PermissionStatus>) -> Unit>()
        val requester = object : PermissionRequester {
            override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
                callback.complete(onResult)
            }
        }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) {
            camera.startWithPermission(requester, owner)
        }

        val deliverPermission = callback.await()
        camera.stop()
        deliverPermission(mapOf(Manifest.permission.CAMERA to PermissionStatus.GRANTED))
        startup.join()

        assertEquals("权限回调迟到不能再启动相机", 0, engine.startCalls)
        assertEquals(DuskCameraState.Idle, camera.state.value)
        assertEquals("挂起启动被终止时应清理内核", 1, engine.stopCalls)
    }

    @Test
    fun lateStartupFailureDoesNotChangeReadyStateAfterRapidRestart() = runTest {
        val (camera, engine) = newCamera()
        val gate = CompletableDeferred<Unit>()
        var lateFailureDelivered = false
        engine.beforeStart = {
            withContext(NonCancellable) {
                gate.await()
                lateFailureDelivered = true
                error("旧启动失败")
            }
        }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) { camera.start(owner, DuskLens.BACK) }

        camera.stop()
        engine.beforeStart = {}
        camera.start(owner, DuskLens.FRONT)
        gate.complete(Unit)
        startup.join()

        assertTrue("旧启动必须实际返回失败", lateFailureDelivered)
        assertEquals(DuskCameraState.Ready(DuskLens.FRONT, 1f, DuskFlashMode.OFF), camera.state.value)
        assertEquals(listOf(DuskLens.FRONT), engine.startedLenses)
        assertEquals(1, engine.stopCalls)
    }

    @Test
    fun lensSelectedDuringStartupIsAppliedBeforeReady() = runTest {
        val (camera, engine) = newCamera()
        val gate = CompletableDeferred<Unit>()
        engine.beforeStart = { gate.await() }
        val startup = launch(start = CoroutineStart.UNDISPATCHED) { camera.start(owner, DuskLens.BACK) }

        assertEquals(DuskCameraState.Starting, camera.state.value)
        camera.setLens(DuskLens.FRONT)
        gate.complete(Unit)
        startup.join()

        assertEquals(listOf(DuskLens.FRONT), engine.lensChanges)
        assertEquals(DuskCameraState.Ready(DuskLens.FRONT, 1f, DuskFlashMode.OFF), camera.state.value)
    }

    @Test
    fun startFailureMapsToUnavailableOrUnknown() = runTest {
        val (camera, engine) = newCamera()
        engine.startError = IllegalStateException("相机被占用")

        camera.start(owner)

        val state = camera.state.value
        assertTrue(state is DuskCameraState.Error)
        assertEquals(DuskCameraError.UNKNOWN, (state as DuskCameraState.Error).error)
    }

    @Test
    fun switchingLensRebindsAndKeepsReadyState() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.setLens(DuskLens.FRONT)

        assertEquals(listOf(DuskLens.FRONT), engine.lensChanges)
        assertEquals(DuskLens.FRONT, (camera.state.value as DuskCameraState.Ready).lens)
    }

    @Test
    fun flashModeUpdatesStateAndEngine() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.setFlash(DuskFlashMode.AUTO)

        assertSame(DuskFlashMode.AUTO, engine.lastFlash)
        assertEquals(DuskFlashMode.AUTO, (camera.state.value as DuskCameraState.Ready).flash)
    }

    @Test
    fun zoomIsClampedToDeviceRange() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.setZoom(0.2f)
        assertEquals(1f, camera.state.value.readyZoom(), 0.0001f)
        assertEquals(1f, engine.lastZoom ?: 0f, 0.0001f)

        camera.setZoom(20f)
        assertEquals(8f, camera.state.value.readyZoom(), 0.0001f)
        assertEquals(8f, engine.lastZoom ?: 0f, 0.0001f)
    }

    @Test
    fun focusCoordinatesAreClamped() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.focus(-0.5f, 1.5f)

        assertEquals(listOf(0f to 1f), engine.focusPoints)
    }

    @Test
    fun takePhotoReturnsCapturedUri() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        val photo = camera.takePhoto()

        assertSame(engine.photo, photo)
        assertEquals(1, engine.photoCalls)
    }

    @Test
    fun takePhotoWithoutPermissionMapsToPermissionDenied() = runTest {
        val (camera, _) = newCamera(permissions = emptySet())
        camera.start(owner)

        val error = runCatching { camera.takePhoto() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.PERMISSION_DENIED, (error as DuskCameraException).error)
        assertEquals(DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED), camera.state.value)
    }

    @Test
    fun takePhotoFailureMapsToCaptureFailed() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        engine.photoError = IllegalStateException("写入失败")

        val error = runCatching { camera.takePhoto() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.CAPTURE_FAILED, (error as DuskCameraException).error)
        val state = camera.state.value
        assertTrue(state is DuskCameraState.Error)
        assertEquals(DuskCameraError.CAPTURE_FAILED, (state as DuskCameraState.Error).error)
    }

    @Test
    fun recordingRequiresAudioPermission() = runTest {
        val (camera, engine) = newCamera(permissions = setOf(Manifest.permission.CAMERA))
        camera.start(owner)

        val error = runCatching { camera.startRecording() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.PERMISSION_DENIED, (error as DuskCameraException).error)
        assertEquals(DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED), camera.state.value)
        assertEquals(0, engine.recordingStarts)
    }

    @Test
    fun recordingLifecyclePublishesProgressAndResult() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.startRecording()
        assertEquals(DuskCameraState.Recording(0L), camera.state.value)
        assertEquals(1, engine.recordingStarts)

        engine.emitRecordingProgress(1_500L)
        assertEquals(DuskCameraState.Recording(1_500L), camera.state.value)

        val video = camera.stopRecording()

        assertSame(engine.video, video)
        assertTrue(camera.state.value is DuskCameraState.Ready)
    }

    @Test
    fun stopRecordingWithoutActiveRecordingFails() = runTest {
        val (camera, _) = newCamera()
        camera.start(owner)

        val error = runCatching { camera.stopRecording() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (error as DuskCameraException).error)
    }

    @Test
    fun frameAnalyzerRegistrationAndRelease() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        val analyzer = DuskFrameAnalyzer { }

        camera.setFrameAnalyzer(analyzer)
        assertSame(analyzer, engine.analyzer)

        camera.setFrameAnalyzer(null)
        assertNull("停止分析必须释放分析用例", engine.analyzer)
    }

    @Test
    fun analyzerFailureKeepsReadyStateAndPhotoUsable() = runTest {
        val (camera, fake, realEngine) = newCameraWithRealAnalyzerEngine()
        camera.start(owner)

        // 宿主分析器在某一帧上抛出异常。
        camera.setFrameAnalyzer(DuskFrameAnalyzer { throw IllegalStateException("分析失败") })
        requireNotNull(realEngine.boundImageAnalysis?.installedAnalyzer).analyze(FakeImageProxy())

        assertEquals(DuskCameraState.Ready(DuskLens.BACK, 1f, DuskFlashMode.OFF), camera.state.value)

        assertSame(fake.photo, camera.takePhoto())
    }

    @Test
    fun analyzerFailureDuringRecordingKeepsRecordingAndStopWorks() = runTest {
        val (camera, fake, realEngine) = newCameraWithRealAnalyzerEngine()
        camera.start(owner)
        camera.startRecording()
        camera.setFrameAnalyzer(DuskFrameAnalyzer { throw IllegalStateException("分析失败") })

        requireNotNull(realEngine.boundImageAnalysis?.installedAnalyzer).analyze(FakeImageProxy())

        assertEquals(DuskCameraState.Recording(0L), camera.state.value)

        assertSame(fake.video, camera.stopRecording())
        assertTrue(camera.state.value is DuskCameraState.Ready)
    }

    @Test
    fun releasedCameraRejectsEveryCall() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)

        camera.release()

        assertTrue(engine.released)
        assertNull("释放时必须同时停止帧分析", engine.analyzer)
        val expectedReleased = DuskErrorText.resolve(
            application,
            DuskErrorKey("dusk_error_camera_released"),
        )
        listOf<suspend () -> Unit>(
            { camera.start(owner) },
            { camera.stop() },
        ).forEach { action ->
            val error = runCatching { action() }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertEquals(expectedReleased, error?.message)
        }
        listOf<() -> Unit>(
            { camera.setLens(DuskLens.FRONT) },
            { camera.setFlash(DuskFlashMode.ON) },
            { camera.setZoom(2f) },
            { camera.focus(0.5f, 0.5f) },
            { camera.startRecording() },
            { camera.setFrameAnalyzer(null) },
        ).forEach { action ->
            val error = runCatching { action() }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertEquals(expectedReleased, error?.message)
        }
        assertFalse(camera.state.value is DuskCameraState.Ready)

        // 幂等释放不应抛异常，也不应重复释放内核。
        camera.release()
    }

    @Test
    fun startWithPermissionKeepsPreviouslySelectedLensByDefault() = runTest {
        val (camera, engine) = newCamera()
        camera.setLens(DuskLens.FRONT)

        camera.startWithPermission(GrantingRequester, owner)

        assertEquals("默认镜头应与 start() 一致沿用 setLens 选择", listOf(DuskLens.FRONT), engine.startedLenses)
        assertEquals(DuskLens.FRONT, (camera.state.value as DuskCameraState.Ready).lens)
    }

    @Test
    fun startWithPermissionDefaultsToBackWhenNoLensSelected() = runTest {
        val (camera, engine) = newCamera()

        camera.startWithPermission(GrantingRequester, owner)

        assertEquals(listOf(DuskLens.BACK), engine.startedLenses)
    }

    @Test
    fun setZoomBeforeStartIsAppliedAfterDeviceRangeIsKnown() = runTest {
        val (camera, engine) = newCamera()

        camera.setZoom(2f)

        assertNull("未启动时不应把期望倍率下发给内核", engine.lastZoom)

        camera.start(owner)

        assertEquals(2f, engine.lastZoom ?: 0f, 0.0001f)
        assertEquals(2f, camera.state.value.readyZoom(), 0.0001f)
    }

    @Test
    fun initialZoomCallbackDuringStartDoesNotOverrideDesiredZoom() = runTest {
        val (camera, engine) = newCamera()
        engine.zoomCallbackOnStart = 1f
        camera.setZoom(2f)

        camera.start(owner)

        assertEquals("绑定期间的初始倍率回调不得覆盖用户期望", 2f, camera.state.value.readyZoom(), 0.0001f)
        assertEquals(2f, engine.lastZoom ?: 0f, 0.0001f)
    }

    @Test
    fun setZoomBeforeStartIsClampedToDeviceRangeAtStart() = runTest {
        val (camera, engine) = newCamera()
        camera.setZoom(20f)

        camera.start(owner)

        assertEquals(8f, engine.lastZoom ?: 0f, 0.0001f)
        assertEquals(8f, camera.state.value.readyZoom(), 0.0001f)
    }

    @Test
    fun nonFiniteZoomBeforeStartFallsBackToOne() = runTest {
        val (camera, engine) = newCamera()
        camera.setZoom(Float.NaN)

        camera.start(owner)

        assertEquals(1f, engine.lastZoom ?: 0f, 0.0001f)
        assertEquals(1f, camera.state.value.readyZoom(), 0.0001f)
    }

    @Test
    fun setZoomAfterStopKeepsDesiredRatioForNextStart() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        camera.setZoom(2f)
        camera.stop()

        camera.setZoom(3f)
        assertEquals("停止状态下不得被默认 1..1 范围夹回 1.0", 2f, engine.lastZoom ?: 0f, 0.0001f)

        camera.start(owner)

        assertEquals(3f, engine.lastZoom ?: 0f, 0.0001f)
        assertEquals(3f, camera.state.value.readyZoom(), 0.0001f)
    }

    @Test
    fun setLensDuringRecordingIsAppliedAfterRecordingStops() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        camera.startRecording()

        camera.setLens(DuskLens.FRONT)

        assertTrue("录像中不得立即重绑镜头", engine.lensChanges.isEmpty())
        assertEquals(DuskCameraState.Recording(0L), camera.state.value)

        camera.stopRecording()

        assertEquals("录像结束后补切镜头", listOf(DuskLens.FRONT), engine.lensChanges)
        assertEquals(DuskLens.FRONT, (camera.state.value as DuskCameraState.Ready).lens)
    }

    @Test
    fun frameAnalyzerDuringRecordingIsForwardedWithoutLeavingRecording() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        camera.startRecording()
        val analyzer = DuskFrameAnalyzer { }

        camera.setFrameAnalyzer(analyzer)

        assertSame(analyzer, engine.analyzer)
        assertEquals(DuskCameraState.Recording(0L), camera.state.value)

        camera.setFrameAnalyzer(null)

        assertNull(engine.analyzer)
        assertEquals(DuskCameraState.Recording(0L), camera.state.value)
    }

    @Test
    fun failedRecordingDoesNotApplyDeferredLens() = runTest {
        val (camera, engine) = newCamera()
        camera.start(owner)
        camera.startRecording()
        camera.setLens(DuskLens.FRONT)
        engine.videoError = IllegalStateException("录像失败")

        val error = runCatching { camera.stopRecording() }.exceptionOrNull()

        assertTrue(error is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (error as DuskCameraException).error)
        assertTrue(camera.state.value is DuskCameraState.Error)
        assertTrue("录像失败后不得在错误态里重绑镜头", engine.lensChanges.isEmpty())
    }

    private fun newCamera(
        permissions: Set<String> = setOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
        engine: FakeDuskCameraEngine = FakeDuskCameraEngine(),
    ): Pair<DuskCamera, FakeDuskCameraEngine> {
        val checker = DuskCameraPermissionChecker { permission -> permission in permissions }
        return DuskCamera(engine, checker) to engine
    }

    /**
     * 启停、拍照、录像仍走替身，帧分析与事件监听交给真实 CameraX 内核：
     * 用来验证分析器异常经真实内核处理后不会改动状态机。
     */
    private fun newCameraWithRealAnalyzerEngine(): Triple<DuskCamera, FakeDuskCameraEngine, CameraXDuskCameraEngine> {
        val realEngine = CameraXDuskCameraEngine(
            context = ApplicationProvider.getApplicationContext(),
            options = DuskCameraOptions(
                photoQuality = 95,
                videoQuality = DuskVideoQuality.HD,
                analyzerExecutor = Executor { it.run() },
            ),
        )
        val fake = FakeDuskCameraEngine()
        val engine = object : DuskCameraEngine by fake {
            override fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?) = realEngine.setFrameAnalyzer(analyzer)

            override fun setListener(listener: DuskCameraEngine.Listener?) {
                fake.setListener(listener)
                realEngine.setListener(listener)
            }

            override fun release() {
                fake.release()
                realEngine.release()
            }
        }
        return Triple(DuskCamera(engine, DuskCameraPermissionChecker { true }), fake, realEngine)
    }

    private fun DuskCameraState.readyZoom(): Float = (this as DuskCameraState.Ready).zoomRatio

    private object GrantingRequester : PermissionRequester {
        override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
            onResult(permissions.associateWith { PermissionStatus.GRANTED })
        }
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry(this)

        init {
            registry.currentState = Lifecycle.State.STARTED
        }

        override val lifecycle: Lifecycle
            get() = registry
    }
}
