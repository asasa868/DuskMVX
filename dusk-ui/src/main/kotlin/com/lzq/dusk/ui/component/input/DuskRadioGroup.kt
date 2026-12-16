/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:30
 * @version 2.5.0
 * @description: 单选组
 *
 * 组内选项互斥，语义由 selectableGroup + Role.RadioButton 提供；选中状态完全由宿主控制。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskSpacing

/**
 * 单选选项。
 *
 * @param value 选项值，用于与选中值比较。
 * @param label 选项文案。
 * @param enabled 该选项是否可用。
 */
data class DuskRadioOption<T>(
    val value: T,
    val label: String,
    val enabled: Boolean = true,
)

/**
 * 单选组。
 *
 * @param options 选项列表，为空时只渲染空容器。
 * @param selected 当前选中值。
 * @param onSelect 选中回调。
 * @param modifier 外部修饰符。
 * @param enabled 整组是否可用。
 */
@Composable
fun <T> DuskRadioGroup(
    options: List<DuskRadioOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.selectableGroup()) {
        options.forEach { option ->
            val interactionSource = remember(option.value) { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DuskDensity.touch)
                    .selectable(
                        selected = option.value == selected,
                        enabled = enabled && option.enabled,
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        onClick = { onSelect(option.value) },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = option.value == selected,
                    onClick = null,
                    enabled = enabled && option.enabled,
                    interactionSource = interactionSource,
                    modifier = Modifier.duskGlass(DuskGlassMaterial.CLEAR, CircleShape)
                        .duskPressEffect(interactionSource, enabled && option.enabled),
                )
                Spacer(Modifier.width(DuskSpacing.sm))
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
