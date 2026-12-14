/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:03
 * @version 2.5.0
 * @description: 确认弹窗
 *
 * 只有「确定/取消」使用 `values` 与 `values-en` 里的内置资源，其余文案仍由宿主传入；
 * 危险操作可切换确认按钮的强调色。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lzq.dusk.ui.R

/**
 * 确认弹窗。
 *
 * @param message 正文。
 * @param onConfirm 确认回调。
 * @param onDismiss 取消与关闭请求回调。
 * @param modifier 外部修饰符。
 * @param title 标题，为空时不渲染。
 * @param confirmText 确认按钮文案，默认取内置资源。
 * @param cancelText 取消按钮文案，默认取内置资源。
 * @param destructive 是否为危险操作（确认按钮使用错误色）。
 * @param dismissible 是否允许点击外部或返回键关闭。
 */
@Composable
fun DuskConfirmDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    confirmText: String = stringResource(R.string.dusk_ui_action_confirm),
    cancelText: String = stringResource(R.string.dusk_ui_action_cancel),
    destructive: Boolean = false,
    dismissible: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        modifier = modifier,
        title = title?.let { { Text(it, style = MaterialTheme.typography.titleMedium) } },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(cancelText) }
        },
    )
}
