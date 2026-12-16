/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:15
 * @version 2.5.0
 * @description: 单行/多行文本输入
 *
 * 基于 Material 3 描边输入框，高度随字号与行数自适应；标签、占位、辅助与错误文案全部由宿主传入。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors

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
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.medium)
            .then(if (errorText == null) Modifier else Modifier.semantics { error(errorText.orEmpty()) }),
        enabled = enabled,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = leadingIcon?.let { vector ->
            { Icon(imageVector = vector, contentDescription = leadingContentDescription) }
        },
        trailingIcon = trailingIcon?.let { vector ->
            if (onTrailingIconClick == null) {
                { Icon(imageVector = vector, contentDescription = trailingContentDescription) }
            } else {
                {
                    val interactionSource = remember { MutableInteractionSource() }
                    val colors = duskGlassColors(DuskGlassMaterial.TINTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
                    IconButton(
                        onClick = onTrailingIconClick,
                        enabled = enabled,
                        interactionSource = interactionSource,
                        modifier = Modifier.duskGlass(DuskGlassMaterial.TINTED, DuskShapes.extraLarge)
                            .duskPressEffect(interactionSource, enabled),
                        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Transparent, contentColor = colors.content,
                        ),
                    ) {
                        Icon(
                            imageVector = vector,
                            contentDescription = trailingContentDescription,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        },
        supportingText = (errorText ?: supportingText)?.let { { Text(it) } },
        isError = errorText != null,
        colors = duskInputColors(errorText != null),
        shape = DuskShapes.medium,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
    )
}

@Composable
internal fun duskInputColors(isError: Boolean): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val content = duskGlassColors(DuskGlassMaterial.FROSTED, scheme, LocalDuskGlassPolicy.current.highContrast).content
    val border = if (isError) scheme.error else scheme.outlineVariant
    val focusedBorder = if (isError) scheme.error else scheme.primary
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = if (isError) scheme.error else content,
        unfocusedTextColor = content,
        disabledTextColor = scheme.onSurface.copy(alpha = 0.38f),
        errorTextColor = scheme.error,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        errorContainerColor = Color.Transparent,
        focusedBorderColor = focusedBorder,
        unfocusedBorderColor = border,
        disabledBorderColor = scheme.outline.copy(alpha = 0.38f),
        errorBorderColor = scheme.error,
        focusedLabelColor = focusedBorder,
        unfocusedLabelColor = content,
        disabledLabelColor = scheme.onSurface.copy(alpha = 0.38f),
        errorLabelColor = scheme.error,
        focusedPlaceholderColor = content.copy(alpha = 0.72f),
        unfocusedPlaceholderColor = content.copy(alpha = 0.72f),
        disabledPlaceholderColor = scheme.onSurface.copy(alpha = 0.38f),
        errorPlaceholderColor = scheme.error.copy(alpha = 0.72f),
        focusedLeadingIconColor = content,
        unfocusedLeadingIconColor = content,
        disabledLeadingIconColor = scheme.onSurface.copy(alpha = 0.38f),
        errorLeadingIconColor = scheme.error,
        focusedTrailingIconColor = content,
        unfocusedTrailingIconColor = content,
        disabledTrailingIconColor = scheme.onSurface.copy(alpha = 0.38f),
        errorTrailingIconColor = scheme.error,
    )
}
