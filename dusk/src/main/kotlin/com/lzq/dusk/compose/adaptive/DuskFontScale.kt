/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:51
 * @version 2.8.0
 * @description 局部字号上限和重排策略
 *
 * 默认保留系统字体缩放，窄空间和大字号优先纵向排列。
 */
package com.lzq.dusk.compose.adaptive

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** 仅对当前内容生效。即使限制了字体，仍按用户原始字号决定是否纵向重排。 */
@UiThread
@Composable
fun DuskFontScaleLayout(
    modifier: Modifier = Modifier,
    maxScale: Float? = null,
    stackAt: Float = 1.5f,
    content: @Composable (stacked: Boolean) -> Unit,
) {
    require(maxScale == null || maxScale.isFinite() && maxScale >= 1f)
    require(stackAt.isFinite() && stackAt >= 1f)
    val system = LocalDensity.current
    val density = if (maxScale != null && system.fontScale > maxScale) Density(system.density, maxScale) else system
    BoxWithConstraints(modifier) {
        val stacked = system.fontScale >= stackAt || maxWidth < 360.dp
        CompositionLocalProvider(LocalDensity provides density) { content(stacked) }
    }
}
