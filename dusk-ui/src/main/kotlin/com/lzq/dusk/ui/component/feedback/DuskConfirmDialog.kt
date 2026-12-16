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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors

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
    val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    DuskFeedbackMotion {
        AlertDialog(
            onDismissRequest = { if (dismissible) onDismiss() },
            modifier = modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.extraLarge, elevated = true),
            shape = DuskShapes.extraLarge,
            containerColor = Color.Transparent,
            titleContentColor = glass.content,
            textContentColor = glass.content,
            tonalElevation = 0.dp,
            title = title?.let { { Text(it, style = MaterialTheme.typography.titleMedium) } },
            text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                DuskButton(
                    text = confirmText, onClick = onConfirm,
                    variant = if (destructive) DuskButtonVariant.DANGER else DuskButtonVariant.PRIMARY,
                )
            },
            dismissButton = {
                DuskButton(text = cancelText, onClick = onDismiss, variant = DuskButtonVariant.TEXT)
            },
        )
    }
}
