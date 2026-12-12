/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 录像终结事件测试
 *
 * 录像失败终结时除了让 stopRecording 抛出异常，还必须通过监听器把错误回报给状态机；
 * 同一次终结只处理一次，成功路径不产生错误通知。
 */
package com.lzq.dusk.camera.capture

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskVideoQuality
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CameraXDuskCameraEngineTest {
    private val errors = mutableListOf<DuskCameraError>()

    private val engine = CameraXDuskCameraEngine(
        context = ApplicationProvider.getApplicationContext<Application>(),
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

    @Test
    fun finalizeErrorReportsOnceAndFailsPendingRecording() {
        val deferred = CompletableDeferred<DuskCapturedVideo>()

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
}
