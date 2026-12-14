/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 00:05
 * @version 2.6.0
 * @description: 发布构建仅保留调试面板的兼容签名
 *
 * 发布制品不引用调试视图、抓包记录或导出动作。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 发布构建不显示调试面板。 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DuskDebugPanel(modifier: Modifier = Modifier) = Unit
