/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:18
 * @version 2.5.0
 * @description: 密码输入
 *
 * 明文/密文切换属于控件自身的展示状态，由组件内部保存并跨配置变更保持；
 * 切换按钮的读屏描述必须由宿主提供，组件不内置业务文案。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors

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
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.medium)
            .then(if (errorText == null) Modifier else Modifier.semantics { error(errorText.orEmpty()) }),
        enabled = enabled,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        colors = duskInputColors(errorText != null),
        shape = DuskShapes.medium,
        trailingIcon = {
            val interactionSource = remember { MutableInteractionSource() }
            val colors = duskGlassColors(DuskGlassMaterial.TINTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
            IconButton(
                onClick = {
                    val next = !visible
                    visible = next
                    onVisibilityChange?.invoke(next)
                },
                enabled = enabled,
                interactionSource = interactionSource,
                modifier = Modifier.duskGlass(DuskGlassMaterial.TINTED, DuskShapes.extraLarge)
                    .duskPressEffect(interactionSource, enabled),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Transparent, contentColor = colors.content,
                ),
            ) {
                Icon(
                    imageVector = if (visible) DuskIcons.VisibilityOff else DuskIcons.Visibility,
                    contentDescription = if (visible) visibleContentDescription else hiddenContentDescription,
                )
            }
        },
    )
}
