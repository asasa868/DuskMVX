/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:58
 * @version 2.3.0
 * @description: 播放器状态机测试
 *
 * 用假内核覆盖状态迁移、倍速与 seek 边界、错误映射入口、释放后行为、
 * 后台自动暂停/恢复以及进度轮询；不依赖设备、解码器或真实网络。
 */
package com.lzq.dusk.media

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.media.player.DuskEngineState
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlaybackState
import com.lzq.dusk.media.player.DuskPlayer
import com.lzq.dusk.media.player.PROGRESS_POLL_INTERVAL_MS
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskPlayerTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val item = DuskMediaItem(uri = "https://example.com/video.m3u8", title = "示例", headers = mapOf("Authorization" to "Bearer token"))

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
    fun preparePlayPauseAndStopTransitionThroughPublicStates() {
        val engine = fakeEngine()
        val player = newPlayer(engine)

        player.prepare(item)
        assertSame("装载必须把请求头与地址原样交给内核", item, engine.lastItem)
        assertTrue(engine.prepared)
        assertEquals(DuskPlaybackState.Idle, player.snapshot.value.state)

        engine.emitState(DuskEngineState.BUFFERING)
        assertEquals(DuskPlaybackState.Buffering, player.snapshot.value.state)

        engine.emitState(DuskEngineState.READY)
        assertEquals(DuskPlaybackState.Ready, player.snapshot.value.state)

        player.play()
        assertEquals(1, engine.playCalls)
        engine.emitPlaying(true)
        assertTrue(player.snapshot.value.isPlaying)

        player.pause()
        assertEquals(1, engine.pauseCalls)
        engine.emitPlaying(false)
        assertFalse(player.snapshot.value.isPlaying)

        engine.emitState(DuskEngineState.ENDED)
        assertEquals(DuskPlaybackState.Ended, player.snapshot.value.state)

        player.stop()
        assertEquals(1, engine.stopCalls)
        assertEquals(DuskPlaybackState.Idle, player.snapshot.value.state)
        assertEquals(0L, player.snapshot.value.positionMs)
    }

    @Test
    fun prepareResetsPositionButKeepsSpeed() {
        val engine = fakeEngine()
        val player = newPlayer(engine)
        engine.emitDuration(10_000L)
        engine.positionMs = 4_000L
        player.setSpeed(1.5f)

        player.prepare(item)

        assertEquals(0L, player.snapshot.value.positionMs)
        assertEquals(0L, player.snapshot.value.durationMs)
        assertEquals(1.5f, player.snapshot.value.speed, 0.0001f)
    }

    @Test
    fun speedIsClampedToSupportedRange() {
        val engine = fakeEngine()
        val player = newPlayer(engine)

        player.setSpeed(0.1f)
        assertEquals(0.5f, player.snapshot.value.speed, 0.0001f)
        assertEquals(0.5f, engine.lastSpeed ?: 0f, 0.0001f)

        player.setSpeed(9f)
        assertEquals(3.0f, player.snapshot.value.speed, 0.0001f)

        player.setSpeed(Float.NaN)
        assertEquals(1.0f, player.snapshot.value.speed, 0.0001f)
    }

    @Test
    fun seekIsClampedToMediaBounds() {
        val engine = fakeEngine()
        val player = newPlayer(engine)
        engine.emitDuration(10_000L)

        player.seekTo(-500L)
        assertEquals(0L, engine.lastSeekMs)
        assertEquals(0L, player.snapshot.value.positionMs)

        player.seekTo(25_000L)
        assertEquals(10_000L, engine.lastSeekMs)
        assertEquals(10_000L, player.snapshot.value.positionMs)

        player.seekTo(3_000L)
        assertEquals(3_000L, engine.lastSeekMs)
    }

    @Test
    fun errorStateSurvivesEngineStateCallbacksUntilReset() {
        val engine = FakeDuskPlayerEngine()
        val player = newPlayer(engine)
        player.prepare(DuskMediaItem("https://example.com/a.mp4"))

        engine.emitError(DuskMediaError.NETWORK, IllegalStateException("断网"))
        engine.emitState(DuskEngineState.IDLE)
        engine.emitState(DuskEngineState.BUFFERING)

        assertEquals(DuskMediaError.NETWORK, (player.snapshot.value.state as DuskPlaybackState.Error).error)
        player.stop()
        assertEquals(DuskPlaybackState.Idle, player.snapshot.value.state)
    }

    @Test
    fun engineErrorBecomesPublicErrorStateAndStopsPlaybackFlag() {
        val engine = fakeEngine()
        val player = newPlayer(engine)
        val cause = IllegalStateException("底层失败")

        player.play()
        engine.emitPlaying(true)
        engine.emitError(DuskMediaError.DECODER, cause)

        val state = player.snapshot.value.state
        assertTrue(state is DuskPlaybackState.Error)
        assertEquals(DuskMediaError.DECODER, (state as DuskPlaybackState.Error).error)
        assertSame(cause, state.cause)
        assertFalse(player.snapshot.value.isPlaying)
    }

    @Test
    fun releasedPlayerRejectsEveryPlaybackCall() {
        val engine = fakeEngine()
        val player = newPlayer(engine)

        player.release()

        assertTrue(engine.released)
        listOf<() -> Unit>(
            { player.prepare(item) },
            { player.play() },
            { player.pause() },
            { player.seekTo(100L) },
            { player.setSpeed(2f) },
            { player.stop() },
        ).forEach { action ->
            val error = runCatching { action() }.exceptionOrNull()
            assertTrue("释放后必须抛出显式异常", error is IllegalStateException)
            assertEquals(
                "释放后必须给出明确提示",
                DuskErrorText.resolve(application, DuskErrorKey("dusk_error_player_released")),
                error?.message,
            )
        }

        // 幂等释放不应抛异常，也不应重复释放内核。
        player.release()
    }

    @Test
    fun backgroundStopPausesAndForegroundResumes() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitPlaying(true)
        assertEquals(1, engine.playCalls)

        owner.registry.currentState = Lifecycle.State.CREATED
        assertEquals("退到后台必须自动暂停", 1, engine.pauseCalls)
        engine.emitPlaying(false)

        owner.registry.currentState = Lifecycle.State.STARTED
        assertEquals("回到前台必须自动恢复", 2, engine.playCalls)
    }

    @Test
    fun foregroundReturnDoesNotResumeWhenNothingWasAutoPaused() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        owner.registry.currentState = Lifecycle.State.CREATED
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals("没有播放过就不应凭空恢复", 0, engine.playCalls)
    }

    @Test
    fun bufferingStateAlsoPausesInBackgroundAndResumesInForeground() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitState(DuskEngineState.BUFFERING)
        assertFalse("缓冲期间尚未出声", player.snapshot.value.isPlaying)

        owner.registry.currentState = Lifecycle.State.CREATED
        assertEquals("缓冲态退后台也必须暂停，避免缓冲完成后后台出声", 1, engine.pauseCalls)

        owner.registry.currentState = Lifecycle.State.STARTED
        assertEquals("回到前台必须恢复缓冲中的播放", 2, engine.playCalls)
    }

    @Test
    fun explicitPauseInBackgroundPreventsAutoResume() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitPlaying(true)
        owner.registry.currentState = Lifecycle.State.CREATED
        assertEquals("退后台自动暂停", 1, engine.pauseCalls)

        player.pause()
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals("后台期间显式暂停不得被自动恢复", 1, engine.playCalls)
    }

    @Test
    fun explicitStopInBackgroundPreventsAutoResume() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitPlaying(true)
        owner.registry.currentState = Lifecycle.State.CREATED
        assertEquals("退后台自动暂停", 1, engine.pauseCalls)

        player.stop()
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals("后台期间显式停止后回到前台不得重新播放", 1, engine.playCalls)
        assertEquals(1, engine.stopCalls)
    }

    @Test
    fun explicitPlayInBackgroundIsNotRepeatedOnForeground() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitPlaying(true)
        owner.registry.currentState = Lifecycle.State.CREATED

        player.play()
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals("后台显式播放已清除自动暂停标记，回前台不应重复播放", 2, engine.playCalls)
    }

    @Test
    fun endedPlaybackIsNeitherPausedNorResumedOnBackgroundCycle() {
        val engine = fakeEngine()
        val owner = TestLifecycleOwner()
        val player = DuskPlayer(engine, null, null, owner.lifecycle)
        owner.registry.currentState = Lifecycle.State.STARTED

        player.prepare(item)
        player.play()
        engine.emitPlaying(true)
        engine.emitPlaying(false)
        engine.emitState(DuskEngineState.ENDED)

        owner.registry.currentState = Lifecycle.State.CREATED
        owner.registry.currentState = Lifecycle.State.STARTED

        assertEquals("播放自然结束后退后台不应再暂停", 0, engine.pauseCalls)
        assertEquals("播放自然结束后回前台不应从头重播", 1, engine.playCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun progressTickerPublishesEnginePositionWhilePlaying() {
        val engine = fakeEngine()
        val scheduler = TestCoroutineScheduler()
        val player = DuskPlayer(engine, null, StandardTestDispatcher(scheduler), null)

        player.play()
        engine.emitPlaying(true)
        engine.positionMs = 1_500L
        engine.bufferedMs = 2_000L
        scheduler.advanceTimeBy(PROGRESS_POLL_INTERVAL_MS + 100L)
        scheduler.runCurrent()

        assertEquals(1_500L, player.snapshot.value.positionMs)
        assertEquals(2_000L, player.snapshot.value.bufferedMs)
    }

    private fun fakeEngine(): FakeDuskPlayerEngine = FakeDuskPlayerEngine()

    private fun newPlayer(engine: FakeDuskPlayerEngine): DuskPlayer = DuskPlayer(engine, null, null, null)

    private class TestLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry(this)

        override val lifecycle: Lifecycle
            get() = registry
    }
}
