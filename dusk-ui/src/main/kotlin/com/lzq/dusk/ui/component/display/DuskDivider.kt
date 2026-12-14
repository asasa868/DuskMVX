/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:54
 * @version 2.5.0
 * @description: 分隔线
 *
 * 横向与纵向共用一组参数；默认 1dp 并使用主题轮廓色，可选起始缩进对齐列表文字。
 */
package com.lzq.dusk.ui.component.display

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 分隔线。
 *
 * @param modifier 外部修饰符。
 * @param vertical 是否纵向。
 * @param insetStart 起始缩进，0 表示通栏。
 * @param thickness 线宽。
 * @param color 颜色，默认取主题轮廓变体色。
 */
@Composable
fun DuskDivider(
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    insetStart: Dp = 0.dp,
    thickness: Dp = 1.dp,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    if (vertical) {
        VerticalDivider(modifier = modifier, thickness = thickness, color = color)
    } else {
        HorizontalDivider(
            modifier = if (insetStart == 0.dp) modifier else modifier.padding(start = insetStart),
            thickness = thickness,
            color = color,
        )
    }
}
