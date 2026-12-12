/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:20
 * @version 2.3.0
 * @description: 播放状态机契约
 *
 * 对外只暴露框架自有状态，Media3 的 `Player.STATE_*` 与异常类型不会出现在公开签名中，
 * 宿主因此可以在不感知播放内核的前提下驱动界面。
 */
package com.lzq.dusk.media.player

/**
 * 播放器的高层状态。
 *
 * 状态由 [DuskPlayer] 统一维护，随播放内核回调迁移；缓冲、播放位置等细节见 [DuskPlaybackSnapshot]。
 */
sealed interface DuskPlaybackState {
    /** 尚未装载媒体，或已 `stop` 回到初始状态。 */
    data object Idle : DuskPlaybackState

    /** 正在缓冲，等待足够数据后才能继续播放。 */
    data object Buffering : DuskPlaybackState

    /** 已具备播放条件，可能正在播放也可能处于暂停。 */
    data object Ready : DuskPlaybackState

    /** 已自然播放到结尾。 */
    data object Ended : DuskPlaybackState

    /**
     * 播放失败。
     *
     * @param error 统一分类后的错误原因。
     * @param cause 原始异常，仅供宿主诊断与日志，不应直接展示给用户。
     */
    data class Error(val error: DuskMediaError, val cause: Throwable? = null) : DuskPlaybackState
}
