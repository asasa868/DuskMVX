/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:55
 * @version 2.3.0
 * @description: 播放内核测试替身
 *
 * 记录状态机下达的每条指令，并允许测试主动触发内核回调，
 * 因此不需要真实解码器即可覆盖全部状态迁移、边界与错误路径。
 */
package com.lzq.dusk.media

import androidx.media3.common.Player
import com.lzq.dusk.media.player.DuskEngineState
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlayerEngine

/** 可编程的播放内核替身。 */
internal class FakeDuskPlayerEngine : DuskPlayerEngine {
    private var listener: DuskPlayerEngine.Listener? = null

    var released: Boolean = false
        private set

    var prepared: Boolean = false
        private set

    var playCalls: Int = 0
        private set

    var pauseCalls: Int = 0
        private set

    var stopCalls: Int = 0
        private set

    var lastItem: DuskMediaItem? = null
        private set

    var lastSeekMs: Long? = null
        private set

    var lastSpeed: Float? = null
        private set

    override var positionMs: Long = 0L

    override var durationMs: Long = 0L

    override var bufferedMs: Long = 0L

    /** 视图层测试可注入的原生播放器替身。 */
    var nativePlayer: Player? = null

    override val player: Player?
        get() = nativePlayer

    override fun setItem(item: DuskMediaItem) {
        lastItem = item
    }

    override fun prepare() {
        prepared = true
    }

    override fun play() {
        playCalls++
    }

    override fun pause() {
        pauseCalls++
    }

    override fun seekTo(positionMs: Long) {
        lastSeekMs = positionMs
        this.positionMs = positionMs
    }

    override fun setSpeed(speed: Float) {
        lastSpeed = speed
    }

    override fun stop() {
        stopCalls++
    }

    override fun release() {
        released = true
    }

    override fun addListener(listener: DuskPlayerEngine.Listener) {
        this.listener = listener
    }

    override fun removeListener(listener: DuskPlayerEngine.Listener) {
        if (this.listener === listener) this.listener = null
    }

    /** 模拟内核状态迁移。 */
    fun emitState(state: DuskEngineState) {
        listener?.onStateChanged(state)
    }

    /** 模拟播放/暂停切换。 */
    fun emitPlaying(isPlaying: Boolean) {
        listener?.onIsPlayingChanged(isPlaying)
    }

    /** 模拟播放失败。 */
    fun emitError(error: DuskMediaError, cause: Throwable? = null) {
        listener?.onError(error, cause)
    }

    /** 模拟时长解析完成。 */
    fun emitDuration(durationMs: Long) {
        this.durationMs = durationMs
        listener?.onDurationChanged(durationMs)
    }
}
