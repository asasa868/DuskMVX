/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:25
 * @version 2.5.0
 * @description: 复选行
 *
 * 整行可点，勾选控件本身不重复接收点击；语义集中在整行，读屏只播报一次。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskSpacing

/**
 * 复选行。
 *
 * @param checked 是否选中。
 * @param onCheckedChange 状态变化回调，为空时只读。
 * @param modifier 外部修饰符。
 * @param label 行内文案，由宿主传入。
 * @param enabled 是否可用。
 */
@Composable
fun DuskCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DuskDensity.touch)
            .toggleable(
                value = checked,
                enabled = enabled && onCheckedChange != null,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .padding(vertical = DuskSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked, onCheckedChange = null, enabled = enabled, interactionSource = interactionSource,
            modifier = Modifier.duskGlass(DuskGlassMaterial.CLEAR, DuskShapes.small)
                .duskPressEffect(interactionSource, enabled && onCheckedChange != null),
        )
        if (label != null) {
            Spacer(Modifier.width(DuskSpacing.sm))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
