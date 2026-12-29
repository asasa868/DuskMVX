/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:30
 * @version 2.10.0
 * @description: 顶部标签页
 *
 * 只承载标签切换，使用 Foundation 自绘胶囊标签；选中下标由宿主控制，点击通过回调回传。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 顶部标签页。
 *
 * @param tabs 标签文案列表，由宿主传入。
 * @param selectedIndex 当前选中下标。
 * @param onSelect 选中回调。
 * @param modifier 外部修饰符。
 * @param enabled 是否可切换。
 */
@UiThread
@Composable
fun DuskTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) {
        Box(modifier.heightIn(min = duskThemeTokens().density.minimumTouch))
        return
    }
    val safeIndex = selectedIndex.coerceIn(tabs.indices)
    val reducedMotion = duskReducedMotion()
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val scheme = MaterialTheme.colorScheme
    val scroll = tabs.size > 4
    val scrollState = rememberScrollState()
    DuskSurface(
        modifier = modifier.fillMaxWidth(),
        shape = duskThemeTokens().shapes.material.extraLarge,
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurfaceVariant,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        glassMaterial = DuskGlassMaterial.CLEAR,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup()
                .then(if (scroll) Modifier.horizontalScroll(scrollState) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = index == safeIndex
                val source = remember(index, label) { MutableInteractionSource() }
                val background by animateColorAsState(
                    targetValue = if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                    animationSpec = duskThemeTokens().motion.travel.spec(reducedMotion),
                    label = "DuskTabSelection",
                )
                val feedback = if (glassEnabled) {
                    Modifier.duskPressEffect(source, enabled)
                } else {
                    Modifier.duskPressFeedback(source, enabled, pressedScale = 0.97f, focusShape = CircleShape)
                }
                DuskSurface(
                    modifier = (if (scroll) Modifier.widthIn(min = 72.dp) else Modifier.weight(1f))
                        .heightIn(min = duskThemeTokens().density.minimumTouch)
                        .then(feedback)
                        .selectable(
                            selected = selected,
                            enabled = enabled,
                            role = Role.Tab,
                            interactionSource = source,
                            indication = null,
                            onClick = { onSelect(index) },
                        ),
                    shape = CircleShape,
                    color = if (glassEnabled) Color.Transparent else background,
                    contentColor = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    glassMaterial = if (glassEnabled && selected) DuskGlassMaterial.CLEAR else null,
                    contentAlignment = Alignment.Center,
                ) {
                    DuskText(
                        text = label,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
