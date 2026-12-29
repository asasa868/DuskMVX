/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:33
 * @version 2.10.0
 * @description: 下拉选择
 *
 * 触发器与菜单均由 Compose Foundation 自绘，展开后列出选项；
 * 选中值、占位文案与选项文案全部由宿主提供，菜单不内置任何业务项。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.DuskMenuItem
import com.lzq.dusk.ui.component.base.DuskMenuPopup
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskThemeGlassColors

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
@UiThread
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
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val glass = if (glassEnabled) {
        duskThemeGlassColors(DuskGlassMaterial.CLEAR)
    } else {
        null
    }
    val feedback = if (glassEnabled) {
        Modifier.duskPressEffect(interactionSource, enabled)
    } else {
        Modifier.duskPressFeedback(interactionSource, enabled, pressedScale = 0.985f, focusShape = duskThemeTokens().shapes.material.medium)
    }
    val selectedLabel = options.firstOrNull { it.value == selected }?.label
    Box(modifier = modifier) {
        DuskSurface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .then(feedback)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { expanded = true },
                ),
            shape = duskThemeTokens().shapes.material.medium,
            color = if (glassEnabled) Color.Transparent else scheme.surface,
            contentColor = glass?.content ?: scheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            border = BorderStroke(
                1.dp,
                if (enabled) scheme.outlineVariant else scheme.outline.copy(alpha = 0.32f),
            ),
            glassMaterial = if (glassEnabled) DuskGlassMaterial.CLEAR else null,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                DuskText(
                    text = selectedLabel ?: placeholder.orEmpty(),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(
                        alpha = if (selectedLabel == null) (if (enabled) 0.52f else 0.30f) else 1f,
                    ),
                )
                Spacer(Modifier.width(duskThemeTokens().spacing.xs))
                DuskIcon(
                    imageVector = DuskIcons.ArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DuskMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            anchorHeight = 56.dp,
        ) {
            options.forEach { option ->
                DuskMenuItem(
                    text = option.label,
                    enabled = enabled && option.enabled,
                    onClick = {
                        expanded = false
                        onSelect(option.value)
                    },
                )
            }
        }
    }
}
