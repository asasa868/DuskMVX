/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:27
 * @version 2.5.0
 * @description: 开关行
 *
 * 与复选行一致：整行承担点击与语义，开关控件只负责展示。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
 * 开关行。
 *
 * @param checked 是否开启。
 * @param onCheckedChange 状态变化回调，为空时只读。
 * @param modifier 外部修饰符。
 * @param label 行内文案，由宿主传入。
 * @param enabled 是否可用。
 */
@Composable
fun DuskSwitch(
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
                role = Role.Switch,
                interactionSource = interactionSource,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .padding(vertical = DuskSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(DuskSpacing.sm))
        }
        Switch(
            checked = checked, onCheckedChange = null, enabled = enabled, interactionSource = interactionSource,
            thumbContent = {
                Box(
                    Modifier.size(16.dp).duskGlass(DuskGlassMaterial.CLEAR, CircleShape)
                        .duskPressEffect(interactionSource, enabled && onCheckedChange != null),
                )
            },
        )
    }
}
