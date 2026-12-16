/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:08
 * @version 2.5.0
 * @description: 悬浮操作按钮
 *
 * 传入 extendedText 时渲染扩展形态（图标 + 文本），否则只渲染圆形图标按钮；
 * 两种形态的点击语义一致，均通过 Material 3 组件的默认 Role.Button 暴露。
 */
package com.lzq.dusk.ui.component.button

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.*
import com.lzq.dusk.ui.token.DuskSpacing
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
@Composable
fun DuskFloatingActionButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extendedText: String? = null,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val colors = duskGlassColors(DuskGlassMaterial.TINTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = modifier.heightIn(min = 56.dp).duskPressEffect(source, enabled).then(
            if (enabled) Modifier.duskGlass(DuskGlassMaterial.TINTED, CircleShape, elevated = true) else Modifier,
        ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = if (extendedText == null) DuskSpacing.lg else DuskSpacing.xl, vertical = DuskSpacing.lg),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = colors.content),
    ) {
        DuskVectorIcon(imageVector = icon, contentDescription = contentDescription)
        if (extendedText != null) {
            Spacer(Modifier.width(DuskSpacing.sm))
            Text(text = extendedText)
        }
    }
}
