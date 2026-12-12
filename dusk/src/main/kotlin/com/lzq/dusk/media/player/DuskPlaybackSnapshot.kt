/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:22
 * @version 2.3.0
 * @description: 播放快照
 *
 * 快照是不可变值对象，[DuskPlayer.snapshot] 以 `StateFlow` 形式持续发布新值，
 * 界面只订阅快照即可同时拿到状态、位置、时长、缓冲与倍速。
 */
package com.lzq.dusk.media.player

/**
 * 播放器在某一时刻的完整可观察状态。
 *
 * @param state 高层播放状态。
 * @param isPlaying 是否正在播放，暂停与缓冲期间为 `false`。
 * @param positionMs 当前播放位置，单位毫秒。
 * @param durationMs 媒体总时长，未知时为 0。
 * @param bufferedMs 已缓冲到的位置，单位毫秒。
 * @param speed 当前播放倍速，取值范围 0.5–3.0。
 */
data class DuskPlaybackSnapshot(
    val state: DuskPlaybackState = DuskPlaybackState.Idle,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedMs: Long = 0,
    val speed: Float = 1f,
)
