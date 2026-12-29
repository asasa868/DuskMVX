/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:18
 * @version 2.10.0
 * @description: 错误态
 *
 * 与空态同构，额外提供重试入口；重试回调抛异常只记录日志并保持错误态。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

/**
 * 错误态。
 *
 * @param message 主文案。
 * @param modifier 外部修饰符。
 * @param description 补充说明。
 * @param icon 图标。
 * @param iconContentDescription 图标描述，可传空表示装饰。
 * @param retryText 重试文案，为空时不渲染重试。
 * @param onRetry 重试回调。
 */
@UiThread
@Composable
fun DuskErrorState(
    message: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    iconContentDescription: String? = null,
    retryText: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(duskThemeTokens().density.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md),
    ) {
        if (icon != null) {
            DuskIcon(
                imageVector = icon,
                contentDescription = iconContentDescription,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        DuskText(
            text = message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (description != null) {
            DuskText(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        val action = onRetry
        if (retryText != null && action != null) {
            DuskButton(
                text = retryText,
                variant = DuskButtonVariant.SECONDARY,
                onClick = { runCatching(action).onFailure { DuskLog.w(LogTag, "错误态重试执行失败", it) } },
                modifier = Modifier.heightIn(min = duskThemeTokens().density.minimumTouch),
            )
        }
    }
}
