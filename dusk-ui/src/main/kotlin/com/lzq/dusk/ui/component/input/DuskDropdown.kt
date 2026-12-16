/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:33
 * @version 2.5.0
 * @description: 下拉选择
 *
 * 触发器是整宽描边按钮，展开后以 Material 3 下拉菜单列出选项；
 * 选中值、占位文案与选项文案全部由宿主提供，菜单不内置任何业务项。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors
import com.lzq.dusk.ui.token.DuskSpacing

/**
 * 下拉选项。
 *
 * @param value 选项值。
 * @param label 选项文案。
 * @param enabled 该选项是否可选。
 */
data class DuskDropdownOption<T>(
    val value: T,
    val label: String,
    val enabled: Boolean = true,
)

/**
 * 下拉选择。
 *
 * @param options 选项列表。
 * @param selected 当前选中值。
 * @param onSelect 选中回调。
 * @param modifier 外部修饰符。
 * @param placeholder 未选中时展示的占位文案，由宿主传入。
 * @param enabled 是否可用。
 */
@Composable
fun <T> DuskDropdown(
    options: List<DuskDropdownOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val buttonColors = duskGlassColors(DuskGlassMaterial.CLEAR, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    val menuColors = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    val selectedLabel = options.firstOrNull { it.value == selected }?.label
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = DuskDensity.touch)
                .duskGlass(DuskGlassMaterial.CLEAR, DuskShapes.medium)
                .duskPressEffect(interactionSource, enabled),
            enabled = enabled,
            shape = DuskShapes.medium,
            interactionSource = interactionSource,
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent, contentColor = buttonColors.content,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = selectedLabel ?: placeholder.orEmpty(),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.width(DuskSpacing.xs))
                Icon(imageVector = DuskIcons.ArrowDown, contentDescription = null)
            }
        }
        CompositionLocalProvider(LocalContentColor provides menuColors.content) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.large, elevated = true),
            shape = DuskShapes.large,
            containerColor = Color.Transparent,
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelect(option.value)
                    },
                    enabled = enabled && option.enabled,
                )
            }
        }
        }
    }
}
