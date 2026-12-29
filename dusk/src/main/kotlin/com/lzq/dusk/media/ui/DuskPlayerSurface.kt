/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:45
 * @version 2.3.0
 * @description: Compose 播放画面
 *
 * 用 `AndroidView` 包住 Media3 的 `PlayerView`，把播放器渲染细节留在包内；
 * 公开签名只出现 [DuskPlayer] 与 Compose 类型，宿主界面不感知 Media3。
 */
package com.lzq.dusk.media.ui

import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.lzq.dusk.media.player.DuskPlayer

/**
 * 播放画面。
 *
 * 画面随 [player] 生命周期挂载，不负责创建或释放播放器；
 * 离开组合时会摘除 [PlayerView.player]，避免长寿播放器继续持有旧 View/Activity；
 * 宿主销毁页面时应先移除该 Composable 再调用 [DuskPlayer.release]。
 *
 * @param player 目标播放器。
 * @param modifier 画面修饰符，尺寸由调用方约束。
 * @param showControls 是否显示 Media3 内置控制条，默认关闭交给宿主自绘。
 */
@UiThread
@Composable
fun DuskPlayerSurface(
    player: DuskPlayer,
    modifier: Modifier = Modifier,
    showControls: Boolean = false,
) {
    val currentPlayer by rememberUpdatedState(player)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            PlayerView(context).apply {
                useController = showControls
                this.player = player.nativePlayer
            }
        },
        update = { view ->
            view.useController = showControls
            val nativePlayer = currentPlayer.nativePlayer
            // 仅播放器实例变化时才重新绑定，避免每次重组都触发 Media3 解绑/绑定流程。
            if (view.player !== nativePlayer) view.player = nativePlayer
        },
        onRelease = { view ->
            view.player = null
        },
    )
}
