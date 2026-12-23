/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:00
 * @version 2.10.0
 * @description: 通用提示弹窗
 *
 * 标题、正文与按钮文案全部由宿主传入；只有「确定/取消」两个通用动作允许走内置资源，
 * 见同目录的 `DuskConfirmDialog`。
 */
package com.lzq.dusk.ui.component.feedback

import com.lzq.dusk.ui.token.duskThemeTokens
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
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

/**
 * 通用提示弹窗。
 *
 * @param message 正文。
 * @param confirmText 确认按钮文案。
 * @param onConfirm 确认回调，弹窗关闭由宿主自行控制。
 * @param onDismiss 关闭请求回调（点击外部或返回键）。
 * @param modifier 外部修饰符。
 * @param title 标题，为空时不渲染。
 * @param dismissText 次要按钮文案，为空时不渲染次要按钮。
 * @param onDismissClick 次要按钮回调，为空时复用 [onDismiss]。
 * @param dismissible 是否允许点击外部或返回键关闭。
 */
@Composable
fun DuskAlertDialog(
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    dismissText: String? = null,
    onDismissClick: (() -> Unit)? = null,
    dismissible: Boolean = true,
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
            if (dismissText != null) {
                DuskButton(
                    text = dismissText,
                    onClick = { (onDismissClick ?: onDismiss).invoke() },
                    variant = DuskButtonVariant.TEXT,
                )
            }
            DuskButton(text = confirmText, onClick = onConfirm)
        }
    }
}
