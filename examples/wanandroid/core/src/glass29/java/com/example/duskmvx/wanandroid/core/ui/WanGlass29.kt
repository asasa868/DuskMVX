/**
 * @projectName com.example.duskmvx.wanandroid.core.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:40
 * @version 2.10.0
 * @description: 2.9 公开坐标兼容验证时的玻璃主题入口
 *
 * 2.9 标准组件默认绘制玻璃，本入口只传递内容，不引用 2.10 才新增的 DuskGlassTheme。
 */
package com.example.duskmvx.wanandroid.core.ui

import androidx.compose.runtime.Composable

@Composable
internal fun WanGlassTheme(content: @Composable () -> Unit) {
    content()
}
