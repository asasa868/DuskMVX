/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:12
 * @version 2.5.0
 * @description: 骨架占位
 *
 * 用主题文字色的低透明度呼吸表示加载中；禁用动画或减少动效时使用静态占位，
 * 便于测试与省电场景，不引入无限动画带来的语义噪音。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 骨架占位的测试标签，供组内测试与截图基线稳定定位。 */
internal const val DuskSkeletonTag: String = "DuskSkeleton"

/**
 * 骨架占位。
 *
 * @param modifier 外部修饰符。
 * @param lines 文本行数。
 * @param showAvatar 是否显示圆形头像占位。
 * @param avatarSize 头像占位直径。
 * @param animated 是否播放呼吸动画。
 */
@UiThread
@Composable
fun DuskSkeleton(
    modifier: Modifier = Modifier,
    lines: Int = 3,
    showAvatar: Boolean = false,
    avatarSize: Dp = 40.dp,
    animated: Boolean = true,
) {
    val alpha = if (animated && !com.lzq.dusk.ui.token.duskReducedMotion()) {
        val transition = rememberInfiniteTransition(label = "DuskSkeleton")
        val animatedAlpha by transition.animateFloat(
            initialValue = 0.36f,
            targetValue = 0.48f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duskThemeTokens().motion.longMillis * 2, easing = duskThemeTokens().motion.standard.easing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "DuskSkeletonAlpha",
        )
        animatedAlpha
    } else {
        0.4f
    }
    val blockColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha * 0.3f)
    Row(
        modifier = modifier.fillMaxWidth().testTag(DuskSkeletonTag),
        horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md),
    ) {
        if (showAvatar) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(blockColor),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm),
        ) {
            repeat(lines.coerceAtLeast(0)) { index ->
                val widthFraction = if (index == lines - 1) 0.6f else 1f
                Box(
                    modifier = Modifier
                        .fillMaxWidth(widthFraction)
                        .height(14.dp)
                        .clip(duskThemeTokens().shapes.material.small)
                        .background(blockColor),
                )
            }
        }
    }
}
