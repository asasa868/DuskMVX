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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors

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
    val shape = DuskShapes.large
    val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    val colors = when (variant) {
        DuskCardVariant.FILLED -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        DuskCardVariant.OUTLINED -> CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
        DuskCardVariant.ELEVATED -> CardDefaults.elevatedCardColors(
            containerColor = Color.Transparent,
            contentColor = glass.content,
            disabledContainerColor = Color.Transparent,
        )
    }
    val elevation = CardDefaults.cardElevation(
        defaultElevation = 0.dp, pressedElevation = 0.dp, focusedElevation = 0.dp,
        hoveredElevation = 0.dp, draggedElevation = 0.dp, disabledElevation = 0.dp,
    )
    val border = if (variant == DuskCardVariant.OUTLINED) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
    val interactionSource = remember { MutableInteractionSource() }
    val surface = if (variant == DuskCardVariant.ELEVATED) {
        Modifier.duskGlass(DuskGlassMaterial.THICK, shape, elevated = true)
    } else Modifier
    val cardModifier = modifier.heightIn(min = DuskDensity.touch)
        .duskPressEffect(interactionSource, enabled = enabled && onClick != null).then(surface)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.padding(DuskDensity.panel)) { content() }
    }
    if (onClick == null) {
        Card(modifier = cardModifier, shape = shape, colors = colors, elevation = elevation, border = border, content = body)
    } else {
        Card(
            onClick = onClick,
            modifier = cardModifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            interactionSource = interactionSource,
            content = body,
        )
    }
}
