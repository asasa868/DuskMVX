/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27
 * @version 2.11.3
 * @description: 录像状态机测试
 *
 * 直接驱动 [RecordingSession]，核对内核在单元测试里观察不到的那部分决定：录像期间被延后的重绑请求
 * 由终结结果决定去向——成功才交给宿主补做，失败丢弃；等待方在恢复期间另起新录像或停止相机时不再收尾。
 * 经内核入口的状态迁移（stop、release、stopRecording、迟到回调）由 [CameraXDuskCameraEngineTest] 覆盖。
 */
package com.lzq.dusk.camera.capture

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CameraXRecordingSessionTest {
    /** 记录状态机出口的宿主替身。 */
    private class HostSpy : RecordingSession.Host {
        /** 每次收尾给出的重绑决定：是否补做切镜头、是否补做更换分析用例。 */
        val rebinds = mutableListOf<Pair<Boolean, Boolean>>()

        /** 每次收尾回报的失败。 */
        val failures = mutableListOf<DuskCameraException>()

        override fun onRecordingFinished(rebindLens: Boolean, rebindAnalyzer: Boolean, failure: DuskCameraException?) {
            rebinds += rebindLens to rebindAnalyzer
            if (failure != null) failures += failure
        }
    }

    private val host = HostSpy()
    private val session = RecordingSession(host)
    private val saved = RecordingSession.Result.Saved(DuskCapturedVideo(Uri.parse("content://dusk/video.mp4")))

    /** 读取已终结录像交给等待方的结果。 */
    private fun RecordingSession.Ticket.awaitResult(): DuskCapturedVideo = runBlocking { result.await() }

    @Test
    fun successfulFinishHandsDeferredRebindsToHost() {
        val handle = FakeRecordingHandle()
        val ticket = session.start { handle }
        session.requestLensRebind()
        session.requestAnalyzerRebind()
        assertTrue(session.isRecording)
        assertTrue(session.pendingLensRebind)
        assertTrue(session.pendingAnalyzerRebind)

        session.finish(ticket, saved)

        assertEquals("等待方拿到已保存的录像", saved.video, ticket.awaitResult())
        assertFalse("录像结束后回到空闲", session.isRecording)
        assertFalse(session.pendingLensRebind)
        assertFalse(session.pendingAnalyzerRebind)
        assertEquals("成功才补做被延后的重绑，且只交接一次", listOf(true to true), host.rebinds)
        assertTrue("成功路径不回报失败", host.failures.isEmpty())
        assertEquals("收尾不替等待方请求停止", 0, handle.stopCount)
        assertEquals("收尾不关闭已正常结束的录像", 0, handle.closeCount)
    }

    @Test
    fun successfulFinishWithoutDeferredRequestsAsksForNoRebind() {
        val ticket = session.start { FakeRecordingHandle() }

        session.finish(ticket, saved)

        assertEquals("录像期间没有重绑请求时不得触发重绑", listOf(false to false), host.rebinds)
        assertTrue(host.failures.isEmpty())
    }

    @Test
    fun failedFinishDropsDeferredRebindsAndReportsSameFailureAsWaiter() {
        val ticket = session.start { FakeRecordingHandle() }
        session.requestLensRebind()
        session.requestAnalyzerRebind()

        session.finish(ticket, RecordingSession.Result.Failed("录像失败，错误码 7"))

        val failure = runCatching { ticket.awaitResult() }.exceptionOrNull()
        assertTrue("等待方必须收到录像失败", failure is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (failure as DuskCameraException).error)
        assertEquals("录像失败，错误码 7", failure.message)
        assertEquals("失败时丢弃被延后的重绑，避免错误态被二次重绑覆盖", listOf(false to false), host.rebinds)
        assertSame("回报给宿主的必须是与等待方相同的失败", failure, host.failures.single())
        assertFalse("丢弃后的请求不得留给下一段录像", session.pendingLensRebind)
        assertFalse(session.pendingAnalyzerRebind)
    }

    @Test
    fun finishSupersededByNewRecordingCarriesDeferredRebindsOver() {
        val ticket = session.start { FakeRecordingHandle() }
        session.requestLensRebind()
        var restarted: RecordingSession.Ticket? = null
        // 等待方在交付内同步恢复，立刻开始下一段录像。
        ticket.result.invokeOnCompletion { restarted = session.start { FakeRecordingHandle() } }

        session.finish(ticket, saved)

        assertTrue("等待方已另起新录像时不得补做重绑，否则会打断新录像", host.rebinds.isEmpty())
        assertTrue("延后的请求留给新录像", session.pendingLensRebind)
        assertSame(restarted, session.active)

        session.finish(checkNotNull(restarted), saved)

        assertEquals("新录像成功结束后才补做上一段留下的请求", listOf(true to false), host.rebinds)
        assertFalse(session.pendingLensRebind)
    }

    @Test
    fun failedFinishSupersededByStopReportsNothing() {
        val ticket = session.start { FakeRecordingHandle() }
        session.requestLensRebind()
        // 等待方在交付内同步恢复，得知失败后停止相机。
        ticket.result.invokeOnCompletion { session.abort(released = false) }

        session.finish(ticket, RecordingSession.Result.Failed("录像失败，错误码 5"))

        assertTrue("相机已停止，不再回报上一段录像的失败", host.failures.isEmpty())
        assertTrue(host.rebinds.isEmpty())
        assertFalse(session.isRecording)
        assertFalse(session.pendingLensRebind)
    }

    @Test
    fun releaseIsTerminal() {
        val handle = FakeRecordingHandle()
        val ticket = session.start { handle }

        session.abort(released = true)

        assertEquals(1, handle.closeCount)
        assertTrue(ticket.result.isCancelled)
        val restartError = runCatching { session.start { throw AssertionError("已释放的状态机不得触达开录动作") } }.exceptionOrNull()
        assertTrue("释放后不能再开录", restartError is DuskCameraException)
        assertEquals(DuskCameraError.RECORDING_FAILED, (restartError as DuskCameraException).error)

        session.finish(ticket, saved)
        session.finish(ticket, RecordingSession.Result.Failed("录像失败，错误码 1"))
        session.abort(released = true)

        assertTrue("释放后迟到的终结事件不触发任何收尾", host.rebinds.isEmpty())
        assertTrue(host.failures.isEmpty())
    }
}
