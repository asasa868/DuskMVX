/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:36
 * @version 2.3.0
 * @description: 播放器状态机
 *
 * 公开 API 完全不暴露 Media3 类型：调用方只通过 [snapshot] 观察状态、用
 * prepare/play/pause/seekTo/setSpeed/stop 驱动播放。所有方法都要求在主线程调用，
 * 与播放内核的线程约束一致；对外发布的状态一律经不可变快照。
 */
package com.lzq.dusk.media.player

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import com.lzq.dusk.Dusk
import com.lzq.dusk.media.audio.DuskAudioFocusController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 框架播放器。
 *
 * 由 [DuskMedia.createPlayer] 创建，每个实例独占一个播放内核；同一实例可以反复
 * [prepare] 切换媒体，但一旦 [release] 就不能再复用。
 */
class DuskPlayer internal constructor(
    private val engine: DuskPlayerEngine,
    private val audioFocusController: DuskAudioFocusController?,
    tickerDispatcher: CoroutineDispatcher?,
    backgroundLifecycle: Lifecycle?,
) {
    private val snapshotFlow = MutableStateFlow(DuskPlaybackSnapshot())

    /** 持续发布的播放快照，界面直接订阅即可。 */
    val snapshot: StateFlow<DuskPlaybackSnapshot> = snapshotFlow.asStateFlow()

    private val volumeFlow = MutableStateFlow(1f)

    /** 当前实例的音量，独立于系统媒体音量。 */
    val volume: StateFlow<Float> = volumeFlow.asStateFlow()

    /** 设置线性音量，零表示静音。 */
    fun setVolume(value: Float) {
        requireUsable()
        require(value.isFinite()) { "音量必须为有限值" }
        val target = value.coerceIn(0f, 1f)
        engine.player?.volume = target
        volumeFlow.value = target
    }

    private val tickerScope = tickerDispatcher?.let { CoroutineScope(SupervisorJob() + it) }
    private var tickerJob: Job? = null
    private var observedLifecycle: Lifecycle? = backgroundLifecycle
    private var backgroundPaused = false

    @Volatile
    private var released = false

    private val backgroundObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            if (released) return
            if (snapshotFlow.value.isPlaying) {
                backgroundPaused = true
                pauseIfActive()
            }
        }

        override fun onStart(owner: LifecycleOwner) {
            if (released) return
            if (backgroundPaused) {
                backgroundPaused = false
                play()
            }
        }
    }

    private val engineListener = object : DuskPlayerEngine.Listener {
        override fun onStateChanged(state: DuskEngineState) {
            snapshotFlow.update { current ->
                // 内核在报错后仍会回调 IDLE/BUFFERING，错误状态必须保持到下一次 prepare/stop。
                if (current.state is DuskPlaybackState.Error) current else current.copy(state = state.toPlaybackState())
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            snapshotFlow.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPositionChanged(positionMs: Long) {
            snapshotFlow.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }

        override fun onDurationChanged(durationMs: Long) {
            snapshotFlow.update { it.copy(durationMs = durationMs.coerceAtLeast(0L)) }
        }

        override fun onBufferedChanged(bufferedMs: Long) {
            snapshotFlow.update { it.copy(bufferedMs = bufferedMs.coerceAtLeast(0L)) }
        }

        override fun onError(error: DuskMediaError, cause: Throwable?) {
            stopTicker()
            snapshotFlow.update {
                it.copy(state = DuskPlaybackState.Error(error, cause), isPlaying = false)
            }
        }
    }

    init {
        engine.addListener(engineListener)
        observedLifecycle?.addObserver(backgroundObserver)
    }

    /**
     * 装载媒体，可重复调用切换媒体。
     *
     * 装载后回到 [DuskPlaybackState.Idle]，并清零位置、时长与缓冲；倍速保持不变。
     *
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun prepare(item: DuskMediaItem) {
        requireUsable()
        engine.setItem(item)
        snapshotFlow.update {
            it.copy(
                state = DuskPlaybackState.Idle,
                positionMs = 0L,
                durationMs = 0L,
                bufferedMs = 0L,
            )
        }
        engine.prepare()
    }

    /**
     * 开始播放。
     *
     * 开启音频焦点时先申请焦点，未获焦点则保持当前状态，不强行播放。
     *
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun play() {
        requireUsable()
        val controller = audioFocusController
        if (controller != null && !controller.requestFocus()) return
        engine.play()
    }

    /**
     * 暂停播放并放弃音频焦点。
     *
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun pause() {
        requireUsable()
        engine.pause()
        audioFocusController?.abandonFocus()
        stopTicker()
    }

    /**
     * 跳转到指定位置。
     *
     * @param positionMs 目标位置，负数夹取到 0，超过已知时长时夹取到时长。
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun seekTo(positionMs: Long) {
        requireUsable()
        val duration = snapshotFlow.value.durationMs
        val target = positionMs.coerceAtLeast(0L).let { if (duration > 0L) it.coerceAtMost(duration) else it }
        engine.seekTo(target)
        snapshotFlow.update { it.copy(positionMs = target) }
    }

    /**
     * 设置播放倍速。
     *
     * @param speed 目标倍速，非有限值回退到 1.0，其余夹取到 0.5–3.0。
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun setSpeed(speed: Float) {
        requireUsable()
        val target = if (speed.isFinite()) {
            speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
        } else {
            DEFAULT_PLAYBACK_SPEED
        }
        engine.setSpeed(target)
        snapshotFlow.update { it.copy(speed = target) }
    }

    /**
     * 停止播放并回到初始状态。
     *
     * @throws IllegalStateException 播放器已释放时抛出。
     */
    fun stop() {
        requireUsable()
        engine.stop()
        audioFocusController?.abandonFocus()
        stopTicker()
        snapshotFlow.update {
            it.copy(
                state = DuskPlaybackState.Idle,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                bufferedMs = 0L,
            )
        }
    }

    /**
     * 释放播放内核、音频焦点与后台观察者。
     *
     * 幂等；释放后本实例的任何播放方法都会抛出异常，需要重新调用
     * [DuskMedia.createPlayer] 创建新实例。
     */
    fun release() {
        if (released) return
        released = true
        stopTicker()
        tickerScope?.cancel()
        observedLifecycle?.removeObserver(backgroundObserver)
        observedLifecycle = null
        audioFocusController?.release()
        engine.removeListener(engineListener)
        engine.release()
    }

    /** 底层播放器实例，仅供视图层与后台服务挂载，不属于公开契约。 */
    internal val nativePlayer: Player?
        get() = engine.player

    /** 系统中断（音频焦点丢失、拔耳机、退到后台）触发的暂停，已释放时静默忽略。 */
    internal fun pauseIfActive() {
        if (!released) pause()
    }

    private fun requireUsable() {
        check(!released) { PLAYER_RELEASED_MESSAGE }
    }

    private fun startTicker() {
        val scope = tickerScope ?: return
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(PROGRESS_POLL_INTERVAL_MS)
                if (released) break
                snapshotFlow.update {
                    it.copy(
                        positionMs = engine.positionMs.coerceAtLeast(0L),
                        durationMs = engine.durationMs.coerceAtLeast(0L),
                        bufferedMs = engine.bufferedMs.coerceAtLeast(0L),
                    )
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun DuskEngineState.toPlaybackState(): DuskPlaybackState = when (this) {
        DuskEngineState.IDLE -> DuskPlaybackState.Idle
        DuskEngineState.BUFFERING -> DuskPlaybackState.Buffering
        DuskEngineState.READY -> DuskPlaybackState.Ready
        DuskEngineState.ENDED -> DuskPlaybackState.Ended
    }
}

/** 允许的最小倍速。 */
internal const val MIN_PLAYBACK_SPEED: Float = 0.5f

/** 允许的最大倍速。 */
internal const val MAX_PLAYBACK_SPEED: Float = 3.0f

/** 默认倍速。 */
internal const val DEFAULT_PLAYBACK_SPEED: Float = 1.0f

/** 进度轮询间隔，单位毫秒。 */
internal const val PROGRESS_POLL_INTERVAL_MS: Long = 500L

/** 释放后复用实例的提示。 */
internal const val PLAYER_RELEASED_MESSAGE: String = "DuskPlayer 已释放，不能重复使用；请重新调用 Dusk.media().createPlayer() 创建实例"
