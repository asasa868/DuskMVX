/**
 * @projectName com.lzq.dusk.ui.component.feedback
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:42"
 * @version 2.11.3
 * @description 提示与确认弹窗共用的内容布局
 *
 * 保持标题语义、正文样式和操作区排列一致，具体按钮由调用方提供。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.lzq.dusk.ui.component.base.DuskDialog
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.token.duskThemeTokens

@UiThread
@Composable
internal fun DuskMessageDialog(
    message: String,
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier,
    dismissible: Boolean,
    actions: @Composable () -> Unit,
) {
    DuskDialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        modifier = modifier,
        dismissOnClickOutside = dismissible,
        dismissOnBackPress = dismissible,
        shape = duskThemeTokens().shapes.material.extraLarge,
    ) {
        if (title != null) {
            DuskText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        DuskText(
            text = message,
            modifier = Modifier.padding(top = duskThemeTokens().spacing.xs),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = duskThemeTokens().spacing.md),
            horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions()
        }
    }
}
