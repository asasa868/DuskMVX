/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:08
 * @version 2.10.0
 * @description: 悬浮操作按钮
 *
 * 传入 extendedText 时渲染扩展形态（图标 + 文本），否则只渲染圆形图标按钮；
 * 两种形态的点击语义一致，均通过自绘交互层暴露 Role.Button。
 */
package com.lzq.dusk.ui.component.button

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskThemeGlassColors
import com.lzq.dusk.ui.icon.DuskVectorIcon

/**
 * 悬浮操作按钮。
 *
 * @param icon 图标。
 * @param contentDescription 图标的无障碍描述。
 * @param onClick 点击回调。
 * @param modifier 外部修饰符。
 * @param extendedText 扩展形态的文本，为空时渲染圆形按钮。
 * @param enabled 是否可用。
 */
@UiThread
@Composable
fun DuskFloatingActionButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extendedText: String? = null,
    enabled: Boolean = true,
) {
    val active = enabled
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val glass = if (glassEnabled) {
        duskThemeGlassColors(DuskGlassMaterial.TINTED)
    } else {
        null
    }
    val shape = if (extendedText == null) CircleShape else RoundedCornerShape(28.dp)
    val content = if (active) glass?.content ?: scheme.onPrimary else scheme.onSurface.copy(alpha = 0.50f)
    val interaction = if (glassEnabled) {
        Modifier.duskPressEffect(source, active)
    } else {
        Modifier.duskPressFeedback(source, active, pressedScale = 0.95f, focusShape = shape)
    }
    DuskSurface(
        modifier = modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)
            .then(interaction)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = shape,
        color = if (active) scheme.primary else scheme.surfaceContainerHigh.copy(alpha = 0.55f),
        contentColor = content,
        shadowElevation = if (glassEnabled) 0.dp else 6.dp,
        glassMaterial = if (active && glassEnabled) DuskGlassMaterial.TINTED else null,
        glassElevated = true,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp)
                .padding(horizontal = if (extendedText == null) 16.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuskVectorIcon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.sizeIn(minWidth = 24.dp, minHeight = 24.dp),
                tint = content,
            )
            if (extendedText != null) {
                Spacer(Modifier.width(duskThemeTokens().spacing.sm))
                DuskText(text = extendedText, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
            }
        }
    }
}
