/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:18
 * @version 2.10.0
 * @description: 密码输入
 *
 * 明文/密文切换属于控件自身的展示状态，由组件内部保存并跨配置变更保持；
 * 切换按钮的读屏描述必须由宿主提供，组件不内置业务文案。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 密码输入框。
 *
 * @param value 当前密码文本。
 * @param onValueChange 文本变化回调。
 * @param modifier 外部修饰符。
 * @param visibleContentDescription 明文状态下切换按钮的描述（例如「隐藏密码」，由宿主传入）。
 * @param hiddenContentDescription 密文状态下切换按钮的描述（例如「显示密码」，由宿主传入）。
 * @param label 浮动标签。
 * @param placeholder 占位文案。
 * @param errorText 错误文案，非空时进入错误态。
 * @param enabled 是否可用。
 * @param initiallyVisible 初始是否明文展示。
 * @param onVisibilityChange 可见性变化回调，便于宿主上报或联动。
 */
@UiThread
@Composable
fun DuskPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    visibleContentDescription: String,
    hiddenContentDescription: String,
    label: String? = null,
    placeholder: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    initiallyVisible: Boolean = false,
    onVisibilityChange: ((Boolean) -> Unit)? = null,
) {
    var visible by rememberSaveable { mutableStateOf(initiallyVisible) }
    DuskInputField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics { password(isPasswordObfuscated = !visible) },
        label = label,
        placeholder = placeholder,
        errorText = errorText,
        enabled = enabled,
        singleLine = true,
        outputTransformation = if (visible) null else DuskPasswordMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingContent = {
            DuskIconButton(
                icon = if (visible) DuskIcons.VisibilityOff else DuskIcons.Visibility,
                contentDescription = if (visible) visibleContentDescription else hiddenContentDescription,
                onClick = {
                    val next = !visible
                    visible = next
                    onVisibilityChange?.invoke(next)
                },
                enabled = enabled,
            )
        },
    )
}

/** 密码掩码：把展示文本替换为等长圆点，内部真实文本与光标映射保持不变。 */
private val DuskPasswordMask = OutputTransformation {
    if (length > 0) replace(0, length, "\u2022".repeat(length))
}
