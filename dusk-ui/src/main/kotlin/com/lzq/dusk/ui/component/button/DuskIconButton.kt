/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:05
 * @version 2.10.0
 * @description: 图标按钮
 *
 * 触控目标保持 48dp 最小尺寸；图标语义由调用方提供的 contentDescription 承担，
 * 纯装饰图标应传空并配合外层可读文本，避免读屏重复朗读。
 */
package com.lzq.dusk.ui.component.button

import androidx.annotation.UiThread
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 图标按钮。
 *
 * @param icon 图标。
 * @param contentDescription 图标的无障碍描述，可传空表示装饰图标。
 * @param onClick 点击回调。
 * @param modifier 外部修饰符。
 * @param enabled 是否可用。
 * @param tint 图标颜色，默认跟随当前内容色。
 */
@UiThread
@Composable
fun DuskIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    // 固定 48dp 布局尺寸：既满足最小触控目标，也让视觉基线与列表行对齐。
    val source = remember { MutableInteractionSource() }
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val feedback = if (glassEnabled) {
        Modifier.duskPressEffect(source, enabled)
    } else {
        Modifier.duskPressFeedback(source, enabled, pressedScale = 0.90f, focusShape = CircleShape)
    }
    val glass = if (glassEnabled && enabled) {
        Modifier.duskGlass(DuskGlassMaterial.CLEAR, CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier.size(48.dp)
            .then(feedback)
            .then(glass)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DuskIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else LocalContentColor.current.copy(alpha = 0.38f),
            modifier = Modifier.size(24.dp),
        )
    }
}
