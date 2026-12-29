/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:56
 * @version 2.10.0
 * @description: 分区标题
 *
 * 标题 + 可选说明 + 可选文字操作；操作按钮只在文案与回调同时存在时出现，并带 48dp 触控高度。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

/**
 * 分区标题。
 *
 * @param title 标题。
 * @param modifier 外部修饰符。
 * @param supportingText 说明文案。
 * @param actionText 右侧操作文案，由宿主传入。
 * @param onActionClick 右侧操作回调，为空时不渲染操作。
 * @param actionContentDescription 右侧操作的无障碍描述，可传空复用可见文案。
 */
@UiThread
@Composable
fun DuskSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    actionContentDescription: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = duskThemeTokens().density.panel, vertical = duskThemeTokens().spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            DuskText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (supportingText != null) {
                DuskText(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            DuskButton(
                text = actionText,
                onClick = onActionClick,
                variant = DuskButtonVariant.TEXT,
                modifier = Modifier.heightIn(min = duskThemeTokens().density.minimumTouch).then(
                    if (actionContentDescription == null) Modifier else Modifier.semantics { contentDescription = actionContentDescription },
                ),
            )
        }
    }
}
