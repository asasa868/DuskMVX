/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:54
 * @version 2.10.0
 * @description: 分隔线
 *
 * 横向与纵向共用一组参数；默认 1dp 并使用主题轮廓色，可选起始缩进对齐列表文字。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
@UiThread
@Composable
fun DuskDivider(
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    insetStart: Dp = 0.dp,
    thickness: Dp = 1.dp,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    if (vertical) {
        Box(modifier.fillMaxHeight().width(thickness).background(color))
    } else {
        Box(
            modifier.fillMaxWidth()
                .then(if (insetStart == 0.dp) Modifier else Modifier.padding(start = insetStart))
                .height(thickness).background(color),
        )
    }
}
