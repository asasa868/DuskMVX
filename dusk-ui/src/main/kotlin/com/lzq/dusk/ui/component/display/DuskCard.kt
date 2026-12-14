/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:40
 * @version 2.5.0
 * @description: 内容卡片
 *
 * 三种视觉层级共用同一套圆角令牌；可点击时整卡承担点击语义并保证最小触控高度。
 */
package com.lzq.dusk.ui.component.display

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskSpacing

/** 卡片视觉层级。 */
enum class DuskCardVariant {
    /** 填充表面色。 */
    FILLED,

    /** 描边。 */
    OUTLINED,

    /** 抬升阴影。 */
    ELEVATED,
}

/**
 * 内容卡片。
 *
 * @param modifier 外部修饰符。
 * @param variant 视觉层级。
 * @param onClick 点击回调，为空时卡片不可点击。
 * @param enabled 可点击卡片是否可用。
 * @param content 卡片内容。
 */
@Composable
fun DuskCard(
    modifier: Modifier = Modifier,
    variant: DuskCardVariant = DuskCardVariant.FILLED,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = DuskShapes.medium
    val colors = when (variant) {
        DuskCardVariant.FILLED -> CardDefaults.cardColors()
        DuskCardVariant.OUTLINED -> CardDefaults.outlinedCardColors()
        DuskCardVariant.ELEVATED -> CardDefaults.elevatedCardColors()
    }
    val elevation = when (variant) {
        DuskCardVariant.FILLED -> CardDefaults.cardElevation()
        DuskCardVariant.OUTLINED -> CardDefaults.cardElevation(defaultElevation = 0.dp)
        DuskCardVariant.ELEVATED -> CardDefaults.elevatedCardElevation()
    }
    val body: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.padding(DuskSpacing.lg)) { content() }
    }
    val minHeight = Modifier.heightIn(min = 48.dp)
    if (onClick == null) {
        Card(modifier = modifier.then(minHeight), shape = shape, colors = colors, elevation = elevation, content = body)
    } else {
        Card(
            onClick = onClick,
            modifier = modifier.then(minHeight),
            enabled = enabled,
            shape = shape,
            colors = colors,
            elevation = elevation,
            content = body,
        )
    }
}
