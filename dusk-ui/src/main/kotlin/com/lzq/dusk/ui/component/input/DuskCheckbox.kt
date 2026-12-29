/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:25
 * @version 2.10.0
 * @description: 复选行
 *
 * 整行可点，勾选图形自绘且不重复接收点击；语义集中在整行，读屏只播报一次。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 复选行。
 *
 * @param checked 是否选中。
 * @param onCheckedChange 状态变化回调，为空时只读。
 * @param modifier 外部修饰符。
 * @param label 行内文案，由宿主传入。
 * @param enabled 是否可用。
 */
@UiThread
@Composable
fun DuskCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val shape = RoundedCornerShape(7.dp)
    val active = enabled && onCheckedChange != null
    val feedback = if (glassEnabled) {
        Modifier.duskPressEffect(interactionSource, active)
    } else {
        Modifier.duskPressFeedback(interactionSource, active, pressedScale = 0.88f, focusShape = shape)
    }
    val glassMaterial = if (glassEnabled) {
        if (checked) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
    } else {
        null
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = duskThemeTokens().density.minimumTouch)
            .toggleable(
                value = checked,
                enabled = active,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .padding(vertical = duskThemeTokens().spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DuskSurface(
            modifier = Modifier.size(24.dp).alpha(if (enabled) 1f else 0.42f).then(feedback),
            shape = shape,
            color = if (glassEnabled) Color.Transparent else if (checked) scheme.primary else Color.Transparent,
            contentColor = if (checked) scheme.onPrimary else scheme.onSurface,
            border = BorderStroke(1.5.dp, if (checked) scheme.primary else scheme.outline),
            glassMaterial = glassMaterial,
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                DuskIcon(
                    imageVector = DuskIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (label != null) {
            Spacer(Modifier.width(duskThemeTokens().spacing.sm))
            DuskText(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            )
        }
    }
}
