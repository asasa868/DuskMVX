/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:48
 * @version 2.10.0
 * @description: 标签
 *
 * 颜色全部取自主题的容器色与对应内容色，亮暗自动成立；标签不带状态，也不承担点击。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.ui.component.base.DuskText

/** 标签视觉层级。 */
enum class DuskTagVariant {
    /** 中性。 */
    NEUTRAL,

    /** 主色。 */
    PRIMARY,

    /** 强调色。 */
    ACCENT,

    /** 危险。 */
    DANGER,
}

/**
 * 标签。
 *
 * @param text 标签文案，由宿主传入。
 * @param modifier 外部修饰符。
 * @param variant 视觉层级。
 */
@UiThread
@Composable
fun DuskTag(
    text: String,
    modifier: Modifier = Modifier,
    variant: DuskTagVariant = DuskTagVariant.NEUTRAL,
) {
    val colors = MaterialTheme.colorScheme
    val container: Color
    val content: Color
    when (variant) {
        DuskTagVariant.NEUTRAL -> {
            container = colors.surfaceContainerHigh
            content = colors.onSurfaceVariant
        }
        DuskTagVariant.PRIMARY -> {
            container = colors.primaryContainer
            content = colors.onPrimaryContainer
        }
        DuskTagVariant.ACCENT -> {
            container = colors.tertiaryContainer
            content = colors.onTertiaryContainer
        }
        DuskTagVariant.DANGER -> {
            container = colors.errorContainer
            content = colors.onErrorContainer
        }
    }
    DuskText(
        text = text,
        modifier = modifier
            .background(color = container, shape = CircleShape)
            .padding(horizontal = duskThemeTokens().spacing.md, vertical = duskThemeTokens().spacing.xs),
        style = MaterialTheme.typography.labelMedium,
        color = content,
    )
}
