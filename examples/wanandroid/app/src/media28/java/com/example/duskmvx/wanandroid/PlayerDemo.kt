/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 选择本地媒体播放
 *
 * 全屏时由宿主切换展示区域，离开页面释放播放器。
 */
package com.example.duskmvx.wanandroid

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.Dusk
import com.lzq.dusk.media.player.*
import com.lzq.dusk.media.ui.DuskPlayerSurface

@Composable
internal fun PlayerDemo() {
    val player = remember { Dusk.media().createPlayer() }
    DisposableEffect(player) { onDispose { player.release() } }
    var item by remember { mutableStateOf<DuskMediaItem?>(null) }
    var full by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            item = DuskMediaItem(uri.toString())
            player.prepare(checkNotNull(item))
            player.play()
        }
    }
    BackHandler(full) { full = false }
    Column(Modifier.fillMaxSize()) {
        if (!full) Button({ pick.launch(arrayOf("video/*", "audio/*")) }) { Text("选择本机音视频") }
        DuskPlayerSurface(player, Modifier.fillMaxWidth().then(if (full) Modifier.weight(1f) else Modifier.height(180.dp)))
        DuskPlayerControls(player, fullscreen = full, onFullscreen = { full = it }, onRetry = {
            item?.let { player.prepare(it); player.play() }
        }) { TextButton({ player.setSpeed(1.5f) }) { Text("一点五倍速") } }
    }
}
