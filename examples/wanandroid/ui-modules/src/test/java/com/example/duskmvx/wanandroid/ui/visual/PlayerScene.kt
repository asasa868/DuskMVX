/**
 * @projectName com.example.duskmvx.wanandroid.ui.visual
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.10.0
 * @description: 播放控制截图
 *
 * 固定时间轴，验证扩展菜单和字号。
 */
package com.example.duskmvx.wanandroid.ui.visual

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import com.lzq.dusk.media.player.*

@Composable
internal fun PlayerScene() {
    Column {
        Text("山谷日出", style = MaterialTheme.typography.headlineSmall)
        DuskPlaybackControls(DuskPlaybackSnapshot(DuskPlaybackState.Ready, true, 51000, 120000), 0.6f, {}, {}, {}, onFullscreen = {}) {
            TextButton({}) { Text("字幕") }
        }
        HorizontalDivider()
        DuskPlaybackControls(DuskPlaybackSnapshot(DuskPlaybackState.Error(DuskMediaError.SOURCE)), 0f, {}, {}, {}, onRetry = {})
    }
}
