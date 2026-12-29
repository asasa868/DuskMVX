/**
 * @projectName com.lzq.dusk.media.player
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 可替换的播放控制栏
 *
 * 实例绑定层负责订阅，纯展示层可由宿主独立组合，窗口策略交给页面。
 */
package com.lzq.dusk.media.player

import androidx.annotation.UiThread
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.R
import java.util.Locale

/** 播放器由宿主创建和释放。扩展槽可放字幕、清晰度和倍速菜单。 */
@UiThread
@Composable
fun DuskPlayerControls(
    player: DuskPlayer,
    modifier: Modifier = Modifier,
    fullscreen: Boolean = false,
    onFullscreen: ((Boolean) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    extras: @Composable RowScope.() -> Unit = {},
) {
    val snapshot by player.snapshot.collectAsStateWithLifecycle()
    val volume by player.volume.collectAsStateWithLifecycle()
    key(player) {
        DuskPlaybackControls(snapshot, volume, {
            if (snapshot.isPlaying) player.pause() else {
                if (snapshot.state == DuskPlaybackState.Ended) player.seekTo(0)
                player.play()
            }
        }, player::seekTo, player::setVolume, modifier, fullscreen, onFullscreen, onRetry, extras)
    }
}

/** 拖动中只更新预览，松手后才向内核提交一次定位。未知时长禁用定位。 */
@UiThread
@Composable
fun DuskPlaybackControls(
    snapshot: DuskPlaybackSnapshot,
    volume: Float,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: (Float) -> Unit,
    modifier: Modifier = Modifier,
    fullscreen: Boolean = false,
    onFullscreen: ((Boolean) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    extras: @Composable RowScope.() -> Unit = {},
) {
    require(volume in 0f..1f)
    val duration = snapshot.durationMs.coerceAtLeast(0L)
    var drag by remember(duration) { mutableStateOf<Float?>(null) }
    var audible by remember { mutableFloatStateOf(1f) }
    SideEffect { if (volume > 0f) audible = volume }
    val progress = drag ?: if (duration == 0L) 0f else (snapshot.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val failed = snapshot.state is DuskPlaybackState.Error
    val progressDescription = stringResource(R.string.dusk_text_player_controls_playback_progress)
    val volumeDescription = stringResource(R.string.dusk_text_player_controls_playback_volume)
    Column(modifier.fillMaxWidth().padding(12.dp)) {
        if (failed || snapshot.state == DuskPlaybackState.Buffering) {
            Text(
                if (failed) {
                    stringResource(R.string.dusk_text_player_controls_playback_failed)
                } else {
                    stringResource(R.string.dusk_text_player_controls_buffering)
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(clock((progress * duration).toLong()) + " / " + if (duration > 0) clock(duration) else "--:--")
        val progressState = rememberSliderState(value = progress)
        progressState.value = progress
        Slider(progressState, onValueChange = { drag = it }, modifier = Modifier.semantics { contentDescription = progressDescription },
            enabled = duration > 0 && !failed, onValueChangeFinished = {
                drag?.let { onSeek((it.toDouble() * duration).toLong()) }
                drag = null
            })
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (failed) {
                if (onRetry != null) TextButton(onRetry) { Text(stringResource(R.string.dusk_text_action_retry)) }
            } else {
                TextButton(onToggle) {
                    Text(
                        if (snapshot.isPlaying) {
                            stringResource(R.string.dusk_text_player_controls_pause)
                        } else {
                            stringResource(R.string.dusk_text_player_controls_play)
                        },
                    )
                }
            }
            TextButton({ onVolume(if (volume > 0) 0f else audible) }) {
                Text(
                    if (volume > 0) {
                        stringResource(R.string.dusk_text_player_controls_mute)
                    } else {
                        stringResource(R.string.dusk_text_player_controls_unmute)
                    },
                )
            }
            if (onFullscreen != null) {
                TextButton({ onFullscreen(!fullscreen) }) {
                    Text(
                        if (fullscreen) {
                            stringResource(R.string.dusk_text_player_controls_exit_fullscreen)
                        } else {
                            stringResource(R.string.dusk_text_player_controls_fullscreen)
                        },
                    )
                }
            }
            extras()
        }
        val volumeState = rememberSliderState(value = volume)
        volumeState.value = volume
        Slider(volumeState, onValueChange = onVolume, modifier = Modifier.semantics { contentDescription = volumeDescription })
    }
}

private fun clock(ms: Long): String = String.format(Locale.ROOT, "%02d:%02d", ms / 60000, ms / 1000 % 60)
