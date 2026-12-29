/**
 * @projectName com.lzq.dusk.ui.component.base
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:45"
 * @version 2.11.5
 * @description Compose 进度条与加载环原语
 *
 * 统一确定与不确定进度、无限循环动画及减少动效时的静态绘制行为。
 */
package com.lzq.dusk.ui.component.base

import androidx.annotation.UiThread
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.duskReducedMotion
import com.lzq.dusk.ui.token.duskThemeTokens

/**
 * 自绘圆形加载环。
 *
 * @param modifier 外部修饰符。
 * @param size 外径。
 * @param strokeWidth 圆环线宽。
 * @param color 前景色。
 * @param trackColor 轨道色。
 */
@UiThread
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
                animation = tween(durationMillis = duskThemeTokens().motion.longMillis * 3, easing = LinearEasing),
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
@UiThread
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
