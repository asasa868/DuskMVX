/**
 * @projectName com.lzq.dusk.ui.component.base
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:30
 * @version 2.10.0
 * @description: Compose Foundation 自绘组件基础原语
 *
 * 统一文本、图标、表面、按压反馈、进度、菜单弹层与模态浮层，避免标准组件依赖 Material 控件外观。
 */
package com.lzq.dusk.ui.component.base

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors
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
@Composable
internal fun DuskSurface(
    modifier: Modifier = Modifier,
    shape: Shape = DuskShapes.large,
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
        duskGlassColors(
            material,
            MaterialTheme.colorScheme,
            LocalDuskGlassPolicy.current.highContrast,
        )
    } else {
        null
    }
    val resolved = if (material != null && glass != null) {
        modifier.duskGlass(material, shape, glassElevated)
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
@Composable
internal fun Modifier.duskPressFeedback(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    focusShape: Shape = DuskShapes.large,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val reduced = duskReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !reduced) pressedScale else 1f,
        animationSpec = DuskMotion.press(reduced),
        label = "DuskPressFeedback",
    )
    val scaled = graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
    return if (enabled && focused) {
        scaled.border(2.dp, MaterialTheme.colorScheme.primary, focusShape)
    } else {
        scaled
    }
}

/**
 * 自绘圆形加载环。
 *
 * @param modifier 外部修饰符。
 * @param size 外径。
 * @param strokeWidth 圆环线宽。
 * @param color 前景色。
 * @param trackColor 轨道色。
 */
@Composable
internal fun DuskCircularSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 3.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val reduced = duskReducedMotion()
    val angle = if (reduced) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "DuskSpinner")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = DuskMotion.LONG * 3, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "DuskSpinnerAngle",
        ).value
    }
    Canvas(modifier.size(size)) {
        val stroke = strokeWidth.toPx().coerceAtMost(this.size.minDimension / 2f)
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = angle - 90f,
            sweepAngle = if (reduced) 270f else 270f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * 自绘线性进度条，空进度时按减少动效切换静态占位或循环滑块。
 *
 * @param progress 0..1 的确定进度，为空时表示不确定进度。
 * @param modifier 外部修饰符。
 * @param height 进度条高度。
 * @param color 已加载部分颜色。
 * @param trackColor 轨道颜色。
 */
@Composable
internal fun DuskLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val reduced = duskReducedMotion()
    val cycle = if (progress == null && !reduced) {
        val transition = rememberInfiniteTransition(label = "DuskLinearProgress")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "DuskLinearProgressCycle",
        ).value
    } else {
        0f
    }
    Canvas(modifier.fillMaxWidth().heightIn(min = height)) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        when {
            progress == null && reduced -> {
                drawRoundRect(
                    color = color,
                    size = Size(size.width * 0.4f, size.height),
                    cornerRadius = radius,
                )
            }
            progress == null -> {
                val part = size.width * 0.36f
                val x = -part + (size.width + part) * cycle
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, 0f),
                    size = Size(part, size.height),
                    cornerRadius = radius,
                )
            }
            else -> {
                val fraction = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
                drawRoundRect(
                    color = color,
                    size = Size(size.width * fraction, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}

/**
 * 自绘锚定菜单弹层。
 *
 * @param expanded 是否展开。
 * @param onDismissRequest 外部点击或返回键关闭回调。
 * @param anchorHeight 触发器高度，用于在下方留出间距。
 * @param modifier 面板外部修饰符。
 * @param content 菜单内容。
 */
@Composable
internal fun DuskMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchorHeight: Dp = 48.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val offsetY = with(LocalDensity.current) { (anchorHeight + 6.dp).roundToPx() }
    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, offsetY),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        DuskSurface(
            modifier = modifier.widthIn(min = 200.dp, max = 340.dp),
            shape = DuskShapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
            shadowElevation = 16.dp,
            glassMaterial = DuskGlassMaterial.THICK,
            glassElevated = true,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                content = content,
            )
        }
    }
}

/**
 * 自绘菜单项。
 *
 * @param text 菜单文案。
 * @param enabled 是否可用。
 * @param destructive 是否使用危险色。
 * @param onClick 点击回调。
 */
@Composable
internal fun DuskMenuItem(
    text: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> LocalContentColor.current
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .duskPressFeedback(source, enabled, pressedScale = 0.98f, focusShape = DuskShapes.small)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = DuskSpacing.md, vertical = DuskSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DuskText(text = text, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/**
 * 自绘模态浮层，负责遮罩、返回关闭、点击外部关闭与内层事件隔离。
 *
 * @param onDismissRequest 关闭回调。
 * @param modifier 面板外部修饰符。
 * @param alignment 面板对齐。
 * @param contentPadding 面板与窗口边缘的安全留白。
 * @param panelPadding 面板内部统一留白。
 * @param dismissOnClickOutside 是否允许点击遮罩关闭。
 * @param dismissOnBackPress 是否允许返回键关闭。
 * @param shape 面板轮廓。
 * @param glassMaterial 玻璃主题启用时的材质类型；传空时保持纯中性表面。
 * @param content 面板内容。
 */
@Composable
internal fun DuskDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    panelPadding: PaddingValues = PaddingValues(20.dp),
    dismissOnClickOutside: Boolean = true,
    dismissOnBackPress: Boolean = true,
    shape: Shape = DuskShapes.extraLarge,
    glassMaterial: DuskGlassMaterial? = DuskGlassMaterial.THICK,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.24f))
                .pointerInput(dismissOnClickOutside) {
                    if (dismissOnClickOutside) detectTapGestures { onDismissRequest() }
                },
            )
            Box(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
                contentAlignment = alignment,
            ) {
                DuskSurface(
                    modifier = modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f)),
                    shadowElevation = 20.dp,
                    glassMaterial = glassMaterial,
                    glassElevated = true,
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(panelPadding), content = content)
                }
            }
        }
    }
}
