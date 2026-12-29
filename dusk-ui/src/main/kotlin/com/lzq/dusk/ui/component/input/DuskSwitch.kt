/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:27
 * @version 2.10.0
 * @description: 开关行
 *
 * 与复选行一致：整行承担点击与语义，轨道和滑块完全自绘。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 开关行。
 *
 * @param checked 是否开启。
 * @param onCheckedChange 状态变化回调，为空时只读。
 * @param modifier 外部修饰符。
 * @param label 行内文案，由宿主传入。
 * @param enabled 是否可用。
 */
@UiThread
@Composable
fun DuskSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val reduced = duskReducedMotion()
    val active = enabled && onCheckedChange != null
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = duskThemeTokens().motion.travel.spec(reduced),
        label = "DuskSwitchThumb",
    )
    val thumbFeedback = if (glassEnabled) {
        Modifier.duskPressEffect(interactionSource, active)
    } else {
        Modifier.duskPressFeedback(interactionSource, active, pressedScale = 0.86f, focusShape = CircleShape)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = duskThemeTokens().density.minimumTouch)
            .toggleable(
                value = checked,
                enabled = active,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .padding(vertical = duskThemeTokens().spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) {
            DuskText(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface.copy(alpha = if (active) 1f else 0.38f),
            )
            Spacer(Modifier.width(duskThemeTokens().spacing.sm))
        }
        Box(
            modifier = Modifier.size(width = 52.dp, height = 32.dp).alpha(if (enabled) 1f else 0.42f),
            contentAlignment = Alignment.CenterStart,
        ) {
            DuskSurface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = if (checked) scheme.primary else scheme.surfaceContainerHigh,
                contentColor = if (checked) scheme.onPrimary else scheme.onSurfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (checked) Color.Transparent else scheme.outlineVariant,
                ),
                glassMaterial = if (glassEnabled) {
                    if (checked) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
                } else {
                    null
                },
            ) {}
            DuskSurface(
                modifier = Modifier.offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .then(thumbFeedback).size(24.dp),
                shape = CircleShape,
                color = scheme.surface,
                contentColor = scheme.onSurface,
                shadowElevation = if (glassEnabled) 0.dp else 2.dp,
                glassMaterial = if (glassEnabled) DuskGlassMaterial.CLEAR else null,
            ) {}
        }
    }
}
