/**
 * @projectName com.lzq.dusk.ui.component.action
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:43
 * @version 2.6.0
 * @description: 步骤、评分及菜单操作
 *
 * 评分和步骤通过单选语义暴露当前值，底部操作随可用宽度换行。
 */
package com.lzq.dusk.ui.component.action

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskFeedbackMotion
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.*

/** 从零开始计数，宿主决定能否跨步。 */
@Composable
fun DuskStepper(steps: List<String>, current: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    require(current in steps.indices)
    FlowRow(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
        steps.forEachIndexed { index, title ->
            val active = current == index
            val interactionSource = remember { MutableInteractionSource() }
            val material = if (active) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
            val glass = duskGlassColors(material, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
            Surface(
                selected = active,
                onClick = { onSelect(index) },
                modifier = Modifier.heightIn(min = DuskDensity.touch).duskPressEffect(interactionSource)
                    .duskGlass(material, CircleShape).semantics { role = Role.RadioButton },
                interactionSource = interactionSource,
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = glass.content,
            ) {
                Box(Modifier.padding(horizontal = DuskSpacing.lg, vertical = DuskSpacing.md), contentAlignment = Alignment.Center) {
                    Text("${index + 1} · $title", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** 零分表示尚未评分，读屏文案由宿主本地化。 */
@Composable
fun DuskRating(value: Int, onSelect: (Int) -> Unit, description: (Int) -> String, modifier: Modifier = Modifier, maximum: Int = 5) {
    require(maximum > 0 && value in 0..maximum)
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(DuskSpacing.xs)) {
        for (score in 1..maximum) {
            val interactionSource = remember { MutableInteractionSource() }
            val material = if (score == value) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
            val glass = duskGlassColors(material, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
            Box(
                Modifier.sizeIn(minWidth = DuskDensity.touch, minHeight = DuskDensity.touch)
                    .duskPressEffect(interactionSource).duskGlass(material, CircleShape)
                    .selectable(value == score, interactionSource = interactionSource, indication = ripple(), role = Role.RadioButton) { onSelect(score) }
                    .padding(DuskSpacing.sm)
                    .semantics { contentDescription = description(score) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (score <= value) "★" else "☆",
                    Modifier.clearAndSetSemantics {},
                    color = glass.content,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        }
    }
}

/** 可禁用的菜单或底栏操作。 */
class DuskAction(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** 点击后收起菜单，再交给宿主执行业务操作。 */
@Composable
fun DuskDropdownMenu(label: String, actions: List<DuskAction>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val enabled = actions.any { it.enabled }
    LaunchedEffect(enabled) { if (!enabled) open = false }
    val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    DuskFeedbackMotion {
        Box(modifier) {
            DuskButton(text = label, onClick = { open = true }, enabled = enabled, variant = DuskButtonVariant.SECONDARY)
            DropdownMenu(open && enabled, { open = false },
                modifier = Modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.large, elevated = true),
                shape = DuskShapes.large, containerColor = Color.Transparent, tonalElevation = 0.dp, shadowElevation = 0.dp) {
                actions.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        enabled = action.enabled,
                        modifier = Modifier.heightIn(min = DuskDensity.touch),
                        colors = MenuDefaults.itemColors(textColor = glass.content, disabledTextColor = glass.content.copy(alpha = 0.38f)),
                        onClick = { open = false; action.onClick() },
                    )
                }
            }
        }
    }
}

/** 放入详情页底栏插槽，内容自动避开系统导航栏。 */
@Composable
fun DuskBottomActionBar(actions: List<DuskAction>, modifier: Modifier = Modifier) {
    val glass = duskGlassColors(DuskGlassMaterial.FROSTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    Surface(modifier.fillMaxWidth().duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.extraLarge, elevated = true),
        shape = DuskShapes.extraLarge, color = Color.Transparent, contentColor = glass.content) {
        FlowRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(DuskSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm),
        ) {
            actions.forEach { action -> DuskButton(text = action.label, onClick = action.onClick, enabled = action.enabled) }
        }
    }
}
