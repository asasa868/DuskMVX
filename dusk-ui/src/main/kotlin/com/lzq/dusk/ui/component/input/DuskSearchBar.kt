/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:22
 * @version 2.10.0
 * @description: 搜索输入条
 *
 * 前置搜索图标只作展示，后置清空按钮仅在有内容且宿主提供回调时出现；
 * 键盘的搜索动作与清空动作都通过回调交给宿主，组件不自行发起查询。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.icon.DuskIcons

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
@UiThread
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
    val trailing: (@Composable () -> Unit)? = if (clearAction != null && value.isNotEmpty()) {
        {
            DuskIconButton(
                icon = DuskIcons.Close,
                contentDescription = clearContentDescription,
                onClick = clearAction,
                enabled = enabled,
            )
        }
    } else {
        null
    }
    DuskInputField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = placeholder,
        enabled = enabled,
        singleLine = true,
        leadingIcon = DuskIcons.Search,
        trailingContent = trailing,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    )
}
