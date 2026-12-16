@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 媒体验证页
 *
 * 用 MockWebServer 注入的 MP4 地址驱动 DuskPlayer：准备 → 缓冲 → 就绪 → 播放/暂停/跳转/结束，
 * 断网后 prepare 走统一错误映射，缓存命中由 DuskMediaConfig 默认的 SimpleCache 提供。
 * 页面只读取公开 API，不触碰 Media3 类型。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.token.DuskDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlaybackState
import com.lzq.dusk.media.ui.DuskPlayerSurface

/** 播放状态的中文标签，供页面与设备用例复用。 */
fun DuskPlaybackState.label(): String = when (this) {
    DuskPlaybackState.Idle -> "IDLE"
    DuskPlaybackState.Buffering -> "BUFFERING"
    DuskPlaybackState.Ready -> "READY"
    DuskPlaybackState.Ended -> "ENDED"
    is DuskPlaybackState.Error -> "ERROR:" + error.name
}

/** 媒体实验室：状态机、错误映射与缓存验证的统一界面。 */
@Composable
fun MediaLabScreen(modifier: Modifier = Modifier) {
    val player = remember { Dusk.media().createPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    val snapshot by player.snapshot.collectAsStateWithLifecycle()
    val state = snapshot.state
    val url = WanLinks.mediaUrl
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DuskDensity.page), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        WanPageHeading("媒体实验室", "让画面与声音，拥有舒适的空间。")
        Text("状态：" + state.label(), Modifier.testTag(WanTestTags.MEDIA_STATE))
        Text(
            "进度：" + snapshot.positionMs + "/" + snapshot.durationMs + " 毫秒，缓冲 " + snapshot.bufferedMs,
            Modifier.testTag(WanTestTags.MEDIA_PROGRESS),
        )
        (state as? DuskPlaybackState.Error)?.let {
            Text("错误映射：" + it.error.name, Modifier.testTag(WanTestTags.MEDIA_ERROR), color = MaterialTheme.colorScheme.error)
        }
        DuskPlayerSurface(player, Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(MaterialTheme.shapes.large).testTag(WanTestTags.MEDIA_SURFACE))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuskButton("准备", { url?.let { player.prepare(DuskMediaItem(it, "示例视频")) } }, enabled = url != null, modifier = Modifier.testTag(WanTestTags.MEDIA_PREPARE))
            DuskButton("播放", { player.play() }, Modifier.testTag(WanTestTags.MEDIA_PLAY))
            DuskButton("暂停", { player.pause() }, Modifier.testTag(WanTestTags.MEDIA_PAUSE))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuskButton("跳到 1s", { player.seekTo(1000L) }, Modifier.testTag(WanTestTags.MEDIA_SEEK))
            DuskButton("停止", { player.stop() }, Modifier.testTag(WanTestTags.MEDIA_STOP))
            DuskButton("重试", { url?.let { player.prepare(DuskMediaItem(it, "示例视频")) } }, enabled = url != null, modifier = Modifier.testTag(WanTestTags.MEDIA_RETRY))
        }
        Text(
            if (url == null) "等待设备用例注入 Mock 流地址（WanLinks.mediaUrl）" else "地址：" + url,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
