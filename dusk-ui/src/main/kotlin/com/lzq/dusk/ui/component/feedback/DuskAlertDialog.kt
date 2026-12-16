/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:00
 * @version 2.5.0
 * @description: 通用提示弹窗
 *
 * 标题、正文与按钮文案全部由宿主传入；只有「确定/取消」两个通用动作允许走内置资源，
 * 见同目录的 `DuskConfirmDialog`。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors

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
                DuskButton(text = confirmText, onClick = onConfirm)
            },
            dismissButton = dismissText?.let { label ->
                {
                    DuskButton(text = label, onClick = { (onDismissClick ?: onDismiss).invoke() }, variant = DuskButtonVariant.TEXT)
                }
            },
        )
    }
}
