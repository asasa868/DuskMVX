/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:40
 * @version 2.10.0
 * @description: 内容卡片
 *
 * 以 Compose Foundation 自绘中性卡片；显式玻璃主题下切换为玻璃材质，
 * 可点击时整卡承担点击语义并保证最小触控高度。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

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
@UiThread
@Composable
fun DuskCard(
    modifier: Modifier = Modifier,
    variant: DuskCardVariant = DuskCardVariant.FILLED,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = duskThemeTokens().shapes.material.large
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val interactive = when {
        onClick == null -> Modifier
        glassEnabled -> Modifier.duskPressEffect(interactionSource, enabled)
        else -> Modifier.duskPressFeedback(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = 0.985f,
            focusShape = shape,
        )
    }
    val click = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    }
    val container = when (variant) {
        DuskCardVariant.FILLED, DuskCardVariant.ELEVATED -> scheme.surface
        DuskCardVariant.OUTLINED -> scheme.surface
    }
    val border = if (variant == DuskCardVariant.OUTLINED) {
        BorderStroke(1.dp, scheme.outlineVariant)
    } else {
        null
    }
    val glassMaterial = when (variant) {
        DuskCardVariant.OUTLINED -> DuskGlassMaterial.CLEAR
        DuskCardVariant.FILLED, DuskCardVariant.ELEVATED -> DuskGlassMaterial.THICK
    }
    DuskSurface(
        modifier = modifier.heightIn(min = duskThemeTokens().density.minimumTouch)
            .alpha(if (onClick != null && !enabled) 0.48f else 1f)
            .then(interactive)
            .then(click),
        shape = shape,
        color = container,
        contentColor = scheme.onSurface,
        border = border,
        shadowElevation = if (variant == DuskCardVariant.ELEVATED) 6.dp else 0.dp,
        glassMaterial = glassMaterial,
        glassElevated = variant == DuskCardVariant.ELEVATED,
    ) {
        Column(modifier = Modifier.padding(duskThemeTokens().density.panel)) { content() }
    }
}
