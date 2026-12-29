/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:15
 * @version 2.10.0
 * @description: 单行/多行文本输入
 *
 * 基于 Compose Foundation 自绘输入框，高度随字号与行数自适应；标签、占位、辅助与错误文案全部由宿主传入。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.button.DuskIconButton

/**
 * 文本输入框。
 *
 * @param value 当前文本。
 * @param onValueChange 文本变化回调。
 * @param modifier 外部修饰符。
 * @param label 浮动标签。
 * @param placeholder 占位文案。
 * @param supportingText 辅助说明。
 * @param errorText 错误文案，非空时进入错误态并同时作为辅助说明。
 * @param enabled 是否可用。
 * @param singleLine 是否单行。
 * @param leadingIcon 前置图标。
 * @param leadingContentDescription 前置图标描述。
 * @param trailingIcon 后置图标。
 * @param trailingContentDescription 后置图标描述。
 * @param onTrailingIconClick 后置图标点击，为空时图标只作展示。
 * @param keyboardOptions 键盘类型与 IME 动作。
 * @param keyboardActions 键盘动作回调。
 */
@UiThread
@Composable
fun DuskTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    leadingIcon: ImageVector? = null,
    leadingContentDescription: String? = null,
    trailingIcon: ImageVector? = null,
    trailingContentDescription: String? = null,
    onTrailingIconClick: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val trailing: (@Composable () -> Unit)? = when {
        trailingIcon == null -> null
        onTrailingIconClick == null -> {
            {
                DuskIcon(
                    imageVector = trailingIcon,
                    contentDescription = trailingContentDescription,
                    modifier = Modifier.size(24.dp),
                    tint = LocalContentColor.current,
                )
            }
        }
        else -> {
            {
                DuskIconButton(
                    icon = trailingIcon,
                    contentDescription = trailingContentDescription,
                    onClick = onTrailingIconClick,
                    enabled = enabled,
                )
            }
        }
    }
    DuskInputField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        supportingText = supportingText,
        errorText = errorText,
        enabled = enabled,
        singleLine = singleLine,
        leadingIcon = leadingIcon,
        leadingContentDescription = leadingContentDescription,
        trailingContent = trailing,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
    )
}
