/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:27
 * @version 2.10.0
 * @description: 底部导航栏
 *
 * 条目由宿主提供（文案、图标、选中态与回调），组件以 Foundation 自绘胶囊容器；
 * 每项保持 48dp 触控目标与 Tab 语义。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 底部导航条目。
 *
 * @param label 文案。
 * @param icon 图标。
 * @param selected 是否选中。
 * @param onClick 点击回调。
 * @param enabled 是否可用。
 * @param contentDescription 图标描述，可传空复用可见文案。
 */
data class DuskBottomBarItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val contentDescription: String? = null,
)

/**
 * 底部导航栏。
 *
 * @param items 条目列表，为空时渲染空导航栏。
 * @param modifier 外部修饰符。
 */
@UiThread
@Composable
fun DuskBottomBar(
    items: List<DuskBottomBarItem>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val reducedMotion = duskReducedMotion()
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        DuskSurface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shape = duskThemeTokens().shapes.material.extraLarge,
            color = scheme.surface.copy(alpha = 0.96f),
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = 8.dp,
            glassMaterial = DuskGlassMaterial.FROSTED,
            glassElevated = true,
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                items.forEach { item ->
                    val source = remember(item) { MutableInteractionSource() }
                    val background by animateColorAsState(
                        targetValue = if (item.selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        animationSpec = duskThemeTokens().motion.travel.spec(reducedMotion),
                        label = "DuskNavSelected",
                    )
                    val contentColor = when {
                        !item.enabled -> scheme.onSurfaceVariant.copy(alpha = 0.38f)
                        item.selected -> scheme.primary
                        else -> scheme.onSurfaceVariant
                    }
                    DuskSurface(
                        modifier = Modifier.weight(1f).heightIn(min = 64.dp)
                            .selectable(
                                selected = item.selected,
                                enabled = item.enabled,
                                role = Role.Tab,
                                interactionSource = source,
                                indication = null,
                                onClick = item.onClick,
                            ),
                        shape = CircleShape,
                        color = if (glassEnabled) Color.Transparent else background,
                        contentColor = contentColor,
                        glassMaterial = if (glassEnabled && item.selected) DuskGlassMaterial.CLEAR else null,
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            DuskVectorIcon(
                                imageVector = item.icon,
                                contentDescription = item.contentDescription,
                                modifier = Modifier.size(22.dp),
                                tint = contentColor,
                            )
                            DuskText(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
