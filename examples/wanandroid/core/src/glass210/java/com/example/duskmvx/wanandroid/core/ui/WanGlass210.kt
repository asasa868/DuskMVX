/**
 * @projectName com.example.duskmvx.wanandroid.core.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:40
 * @version 2.10.0
 * @description: 当前工作树 2.10 源码联调时的显式玻璃主题入口
 *
 * 仅在消费仓库内 2.10 源码时编译，显式启用示例暮光界面的玻璃组件主题。
 */
package com.example.duskmvx.wanandroid.core.ui

import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.theme.DuskGlassTheme

@Composable
internal fun WanGlassTheme(content: @Composable () -> Unit) {
    DuskGlassTheme(content = content)
}
