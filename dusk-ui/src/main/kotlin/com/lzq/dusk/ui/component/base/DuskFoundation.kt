/**
 * @projectName com.lzq.dusk.ui.component.base
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:30
 * @version 2.10.0
 * @description: Compose Foundation 自绘基础组件原语
 *
 * 统一文本、图标、表面与按压反馈，避免标准组件依赖 Material 控件外观。
 */
package com.lzq.dusk.ui.component.base

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskThemeGlassColors
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 自绘基础文本，颜色与样式全部显式继承主题数据。
 *
 * @param text 展示文本。
 * @param modifier 外部修饰符。
 * @param style 文本样式。
 * @param color 文字颜色，未指定时沿用当前内容色。
 * @param maxLines 最大行数。
 * @param overflow 溢出策略。
 * @param textAlign 对齐方式。
 * @param softWrap 是否自动换行。
 */
@UiThread
@Composable
internal fun DuskText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalContentColor.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    softWrap: Boolean = true,
) {
    val resolved = style.copy(
        color = if (color.isSpecified) color else style.color,
        textAlign = textAlign ?: style.textAlign,
    )
    BasicText(
        text = text,
        modifier = modifier,
        style = resolved,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
    )
}

/**
 * 自绘基础图标，几何由公开 `ImageVector` 提供。
 *
 * @param imageVector 图标几何。
 * @param contentDescription 无障碍描述，可传空表示装饰。
 * @param modifier 外部修饰符。
 * @param tint 图标着色。
 */
@UiThread
@Composable
internal fun DuskIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    DuskVectorIcon(imageVector, contentDescription, modifier, tint)
}

/**
 * 自绘表面容器。
 *
 * 默认为中性圆角表面、细边与柔和阴影；显式传入 [glassMaterial] 且外层启用
 * `DuskGlassTheme` 时切换为玻璃材质，否则不产生任何玻璃绘制。
 *
 * @param modifier 外部修饰符。
 * @param shape 外轮廓。
 * @param color 默认表面颜色。
 * @param contentColor 默认内容色。
 * @param border 可选描边。
 * @param shadowElevation 默认柔和阴影高度。
 * @param glassMaterial 可选的玻璃材质；未启用玻璃主题时不生效。
 * @param glassElevated 玻璃模式是否绘制浮起阴影。
 * @param contentAlignment 内容对齐。
 * @param content 内容槽。
 */
@UiThread
@Composable
internal fun DuskSurface(
    modifier: Modifier = Modifier,
    shape: Shape = duskThemeTokens().shapes.material.large,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = null,
    shadowElevation: Dp = 0.dp,
    glassMaterial: DuskGlassMaterial? = null,
    glassElevated: Boolean = false,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val material = glassMaterial
    val glass = if (material != null && LocalDuskGlassThemeEnabled.current) {
        duskThemeGlassColors(material)
    } else {
        null
    }
    val resolved = if (material != null && glass != null) {
        modifier.duskGlass(glass, shape, glassElevated)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
    } else {
        val elevated = if (shadowElevation > 0.dp) {
            Modifier.shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = Color.Black.copy(alpha = 0.14f),
            )
        } else {
            Modifier
        }
        modifier.then(elevated).clip(shape).background(color, shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
    }
    CompositionLocalProvider(LocalContentColor provides (glass?.content ?: contentColor)) {
        Box(modifier = resolved, contentAlignment = contentAlignment, content = content)
    }
}

/**
 * 普通自绘组件的弹簧按压缩放与焦点环，不启用玻璃按压膨胀。
 *
 * @param interactionSource 与点击控件共享的交互源。
 * @param enabled 是否允许反馈。
 * @param pressedScale 按下时的缩放比例。
 * @param focusShape 焦点环形状。
 */
@UiThread
@Composable
internal fun Modifier.duskPressFeedback(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    focusShape: Shape = duskThemeTokens().shapes.material.large,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val reduced = duskReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !reduced) pressedScale else 1f,
        animationSpec = duskThemeTokens().motion.press.spec(reduced),
        label = "DuskPressFeedback",
    )
    val scaled = graphicsLayer {
        scaleX = if (reduced) 1f else scale
        scaleY = if (reduced) 1f else scale
    }
    return if (enabled && focused) {
        scaled.border(2.dp, MaterialTheme.colorScheme.primary, focusShape)
    } else {
        scaled
    }
}
