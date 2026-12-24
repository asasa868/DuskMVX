/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/24 10:30"
 * @version 2.11.0
 * @description: 调试页内的运行观测与旧调试面板切换
 *
 * 默认挂载 2.11 的只读运行观测面板，切到旧调试页签时才挂载抓包与插件调试面板；
 * 同一时刻只挂载当前面板，避免两个面板同时采样与占用性能窗口。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.panel.DuskDebugPanel
import com.lzq.dusk.debug.panel.DuskRuntimePanel
import com.lzq.dusk.ui.component.scaffold.DuskTabRow

/** 设置页调试入口的可见条件与调试能力保持一致。 */
internal fun debugPanelEntryVisible(): Boolean = DuskDebug.enabled

/**
 * 调试页：顶部切换运行观测与旧调试面板，面板各自占用剩余高度。
 *
 * 面板内容不在本页加滚动容器，由各面板自行滚动，避免与外层滚动抢夺手势；
 * 键盘弹出时仅压缩页面高度，旧面板内的输入框仍可滚动到可见区域。
 */
@Composable
internal fun DebugPanelScreen(modifier: Modifier = Modifier) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize().imePadding()) {
        DuskTabRow(
            tabs = listOf("运行观测", "调试面板"),
            selectedIndex = selected,
            onSelect = { selected = it },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("debug-panel-tabs"),
        )
        when (selected) {
            0 -> DuskRuntimePanel(Modifier.weight(1f).fillMaxSize())
            else -> DuskDebugPanel(Modifier.weight(1f).fillMaxSize())
        }
    }
}
