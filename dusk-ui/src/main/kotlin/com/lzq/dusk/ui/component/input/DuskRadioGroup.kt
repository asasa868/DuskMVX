/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:30
 * @version 2.10.0
 * @description: 单选组
 *
 * 组内选项互斥，图形自绘，语义由 selectableGroup + Role.RadioButton 提供；选中状态完全由宿主控制。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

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
@UiThread
@Composable
fun <T> DuskRadioGroup(
    options: List<DuskRadioOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    Column(modifier = modifier.selectableGroup()) {
        options.forEach { option ->
            val interactionSource = remember(option.value) { MutableInteractionSource() }
            val active = enabled && option.enabled
            val selectedOption = option.value == selected
            val feedback = if (glassEnabled) {
                Modifier.duskPressEffect(interactionSource, active)
            } else {
                Modifier.duskPressFeedback(interactionSource, active, pressedScale = 0.90f, focusShape = CircleShape)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = duskThemeTokens().density.minimumTouch)
                    .selectable(
                        selected = selectedOption,
                        enabled = active,
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(option.value) },
                    )
                    .padding(vertical = duskThemeTokens().spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DuskSurface(
                    modifier = Modifier.size(24.dp).alpha(if (active) 1f else 0.42f).then(feedback),
                    shape = CircleShape,
                    color = Color.Transparent,
                    contentColor = if (selectedOption) scheme.primary else scheme.outline,
                    border = BorderStroke(1.5.dp, if (selectedOption) scheme.primary else scheme.outline),
                    glassMaterial = if (glassEnabled) {
                        if (selectedOption) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
                    } else {
                        null
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectedOption) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(10.dp).background(scheme.primary, CircleShape),
                        )
                    }
                }
                Spacer(Modifier.width(duskThemeTokens().spacing.sm))
                DuskText(
                    text = option.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface.copy(alpha = if (active) 1f else 0.38f),
                )
            }
        }
    }
}
