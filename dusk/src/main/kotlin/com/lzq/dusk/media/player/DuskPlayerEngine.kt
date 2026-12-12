/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:30
 * @version 2.3.0
 * @description: 播放内核抽象
 *
 * 包内把播放器拆成「状态机」与「内核」两层：[DuskPlayer] 只依赖本接口，
 * 生产实现包装 `ExoPlayer`，单元测试用假实现即可驱动全部状态迁移，
 * 无需 Robolectric 之外的播放器设施或真实解码器。
 */
package com.lzq.dusk.media.player

import androidx.media3.common.Player

/** 播放内核向状态机回报的高层状态。 */
internal enum class DuskEngineState { IDLE, BUFFERING, READY, ENDED }

/** 播放内核契约，仅供包内实现与测试替身使用。 */
internal interface DuskPlayerEngine {
    /** 底层播放器实例，供视图层挂载；假实现返回空值。 */
    val player: Player?

    /** 当前播放位置，单位毫秒。 */
    val positionMs: Long

    /** 媒体总时长，未知时为 0。 */
    val durationMs: Long

    /** 已缓冲到的位置，单位毫秒。 */
    val bufferedMs: Long

    /** 装载媒体，不触发缓冲；同一实例可重复调用以切换媒体。 */
    fun setItem(item: DuskMediaItem)

    /** 开始准备并缓冲已装载的媒体。 */
    fun prepare()

    /** 开始播放。 */
    fun play()

    /** 暂停播放。 */
    fun pause()

    /** 跳转到指定位置，调用方已完成边界夹取。 */
    fun seekTo(positionMs: Long)

    /** 设置播放倍速，调用方已完成范围夹取。 */
    fun setSpeed(speed: Float)

    /** 停止播放并回到初始状态。 */
    fun stop()

    /** 释放内核资源，之后不可复用。 */
    fun release()

    /** 订阅内核事件，后注册者覆盖前者。 */
    fun addListener(listener: Listener)

    /** 取消订阅。 */
    fun removeListener(listener: Listener)

    /** 内核事件回调，全部在播放线程上触发。 */
    interface Listener {
        /** 高层状态迁移。 */
        fun onStateChanged(state: DuskEngineState)

        /** 播放/暂停切换。 */
        fun onIsPlayingChanged(isPlaying: Boolean)

        /** 播放位置变化。 */
        fun onPositionChanged(positionMs: Long)

        /** 时长解析完成。 */
        fun onDurationChanged(durationMs: Long)

        /** 缓冲进度变化。 */
        fun onBufferedChanged(bufferedMs: Long)

        /** 播放失败，[error] 已按公开分类映射。 */
        fun onError(error: DuskMediaError, cause: Throwable?)
    }
}
