/**
 * @projectName com.lzq.dusk.ui.component.button
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 16:30
 * @version 2.10.0
 * @description: 共享一体容器的操作按钮组
 *
 * 关联动作共用材质和按压源，窄屏横向滚动而不压缩触控面积。
 */
package com.lzq.dusk.ui.component.button

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskThemeGlassColors

/**
 * 将关联动作放在同一玻璃体内，每个动作保留独立点击及禁用语义。
 *
 * @param actions 动作及可用状态，空列表不展示操作组。
 * @param modifier 外部布局修饰符。
 */
@UiThread
@Composable
fun DuskButtonGroup(actions: List<DuskAction>, modifier: Modifier = Modifier) {
    if (actions.isEmpty()) return
    val source = remember { MutableInteractionSource() }
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val glass = if (glassEnabled) {
        duskThemeGlassColors(DuskGlassMaterial.CLEAR)
    } else {
        null
    }
    val container = if (glassEnabled) {
        Modifier.duskPressEffect(source).duskGlass(DuskGlassMaterial.CLEAR, CircleShape)
    } else {
        Modifier.clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)), CircleShape)
    }
    Row(
        modifier = modifier.semantics { isTraversalGroup = true }
            .then(container)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { action ->
            val itemSource = if (glassEnabled) source else remember(action) { MutableInteractionSource() }
            val feedback = if (glassEnabled) Modifier else {
                Modifier.duskPressFeedback(itemSource, action.enabled, 0.96f, CircleShape)
            }
            val tint = when {
                !action.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                glass != null -> glass.content
                else -> MaterialTheme.colorScheme.primary
            }
            Box(
                modifier = Modifier.heightIn(min = duskThemeTokens().density.minimumTouch)
                    .then(feedback)
                    .clickable(
                        interactionSource = itemSource,
                        indication = null,
                        enabled = action.enabled,
                        role = Role.Button,
                        onClick = action.onClick,
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                DuskText(
                    text = action.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}
