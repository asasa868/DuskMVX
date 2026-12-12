/**
 * @projectName com.example.dusk.consumer23
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.3.0
 * @description: 媒体播放能力示例
 *
 * 覆盖 2.3 新增的播放器创建与控制、带认证请求头的媒体描述、不可变快照收集、
 * 统一错误映射、Compose 播放画面与后台媒体会话服务；公开 API 不暴露 ExoPlayer。
 */
package com.example.dusk.consumer23

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.Dusk
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlaybackSnapshot
import com.lzq.dusk.media.player.DuskPlaybackState
import com.lzq.dusk.media.player.DuskPlayer
import com.lzq.dusk.media.session.DuskMediaSessionService
import com.lzq.dusk.media.ui.DuskPlayerSurface

// region snippet:media.player-control
/** 创建播放器并装载带认证请求头的媒体；支持 MP4、HLS（.m3u8）与 DASH（.mpd）。 */
fun prepareAuthorizedPlayer(url: String, token: String): DuskPlayer {
    val player = Dusk.media().createPlayer()
    val item = DuskMediaItem(
        uri = url,
        title = "示例视频",
        headers = mapOf("Authorization" to "Bearer $token"),
    )
    player.prepare(item)
    player.setSpeed(1.25f)
    player.play()
    return player
}

/** 控制播放进度并安全释放；release 后实例不可再复用。 */
fun seekAndRelease(player: DuskPlayer, targetMs: Long) {
    player.seekTo(targetMs)
    player.pause()
    player.stop()
    player.release()
}

/** 消费播放快照：只处理框架自有状态，不依赖 Media3 常量。 */
fun describePlaybackState(snapshot: DuskPlaybackSnapshot): String = when (val state = snapshot.state) {
    DuskPlaybackState.Idle -> "空闲"
    DuskPlaybackState.Buffering -> "缓冲中 ${snapshot.bufferedMs}ms"
    DuskPlaybackState.Ready -> "就绪 ${snapshot.positionMs}/${snapshot.durationMs}ms（${snapshot.speed}x）"
    DuskPlaybackState.Ended -> "播放结束"
    is DuskPlaybackState.Error -> mediaErrorMessage(state.error)
}
// endregion

// region snippet:media.error-mapping
/** 统一错误映射：Media3 异常已被框架分类，cause 仅用于诊断日志。 */
fun mediaErrorMessage(error: DuskMediaError): String = when (error) {
    DuskMediaError.NETWORK -> "网络连接异常，请检查网络后重试"
    DuskMediaError.DECODER -> "当前设备不支持该媒体格式"
    DuskMediaError.DRM -> "版权授权失败"
    DuskMediaError.SOURCE -> "媒体资源不可用或清单损坏"
    DuskMediaError.UNKNOWN -> "播放发生未知错误"
}
// endregion

// region snippet:media.player-surface
/** Compose 播放画面：页面销毁前先卸载组件再释放播放器。 */
@Composable
fun ConsumerPlayerPanel(item: DuskMediaItem, modifier: Modifier = Modifier) {
    val player = remember { Dusk.media().createPlayer() }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    val snapshot by player.snapshot.collectAsState()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = describePlaybackState(snapshot))
        DuskPlayerSurface(
            player = player,
            modifier = Modifier.fillMaxWidth().height(200.dp),
            showControls = false,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { player.prepare(item); player.play() }) { Text("播放") }
            Button(onClick = { player.pause() }) { Text("暂停") }
            Button(onClick = { player.seekTo(snapshot.positionMs + 5_000L) }) { Text("快进 5 秒") }
            Button(onClick = { player.setSpeed(1.5f) }) { Text("1.5x") }
        }
    }
}
// endregion

// region snippet:media.session-service
/**
 * 后台播放服务：继承基类即获得 MediaSession 暴露与销毁回收能力；
 * 宿主已有播放器时可覆盖 [player] 复用，此时释放由宿主自行负责。
 */
class ConsumerPlaybackService : DuskMediaSessionService()
// endregion
