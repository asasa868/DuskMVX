/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:20
 * @version 2.11.0
 * @description 发布构建的运行观测空入口
 *
 * 只保留公开签名，调用时不生成界面或采集资源。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 发布构建不显示运行观测面板，也不启动任何采集。 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DuskRuntimePanel(modifier: Modifier = Modifier) = Unit
