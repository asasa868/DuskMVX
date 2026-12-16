/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:22
 * @version 2.5.0
 * @description: 搜索输入条
 *
 * 前置搜索图标只作展示，后置清空按钮仅在有内容且宿主提供回调时出现；
 * 键盘的搜索动作与清空动作都通过回调交给宿主，组件不自行发起查询。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors

/**
 * 搜索输入条。
 *
 * @param value 当前关键词。
 * @param onValueChange 关键词变化回调。
 * @param onSearch 键盘搜索动作或提交时触发。
 * @param modifier 外部修饰符。
 * @param placeholder 占位文案，由宿主传入。
 * @param enabled 是否可用。
 * @param clearContentDescription 清空按钮的无障碍描述，为空时不渲染清空按钮。
 * @param onClear 清空回调，为空时不渲染清空按钮。
 */
@Composable
fun DuskSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    clearContentDescription: String? = null,
    onClear: (() -> Unit)? = null,
) {
    val clearAction = onClear
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.medium),
        enabled = enabled,
        singleLine = true,
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = { Icon(imageVector = DuskIcons.Search, contentDescription = null) },
        trailingIcon = if (clearAction != null && value.isNotEmpty()) {
            {
                val interactionSource = remember { MutableInteractionSource() }
                val glassColors = duskGlassColors(DuskGlassMaterial.TINTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
                IconButton(
                    onClick = clearAction,
                    enabled = enabled,
                    interactionSource = interactionSource,
                    modifier = Modifier.duskGlass(DuskGlassMaterial.TINTED, DuskShapes.extraLarge)
                        .duskPressEffect(interactionSource, enabled),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Transparent, contentColor = glassColors.content,
                    ),
                ) {
                    Icon(imageVector = DuskIcons.Close, contentDescription = clearContentDescription)
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = duskInputColors(isError = false),
        shape = DuskShapes.medium,
    )
}
