/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:15
 * @version 2.10.0
 * @description: 空态
 *
 * 图标、标题、说明与操作全部由宿主传入；操作回调抛异常只记录日志并保持空态，不连带页面崩溃。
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

/**
 * 空态。
 *
 * @param message 主文案。
 * @param modifier 外部修饰符。
 * @param description 补充说明。
 * @param icon 图标。
 * @param iconContentDescription 图标描述，可传空表示装饰。
 * @param actionText 操作文案，为空时不渲染操作。
 * @param onActionClick 操作回调。
 */
@UiThread
@Composable
fun DuskEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    iconContentDescription: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DuskText(
            text = message,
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
        val action = onActionClick
        if (actionText != null && action != null) {
            DuskButton(
                text = actionText,
                variant = DuskButtonVariant.SECONDARY,
                onClick = { runCatching(action).onFailure { DuskLog.w(LogTag, "空态操作执行失败", it) } },
                modifier = Modifier.heightIn(min = duskThemeTokens().density.minimumTouch),
            )
        }
    }
}

/** 空/错态共用日志标签。 */
internal const val LogTag: String = "DuskStateComponent"
