/**
 * @projectName com.lzq.dusk.ui.component.action
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:43
 * @version 2.10.0
 * @description: 步骤、评分及菜单操作
 *
 * 评分和步骤通过单选语义暴露当前值，底部操作随可用宽度换行。
 */
package com.lzq.dusk.ui.component.action

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskMenuItem
import com.lzq.dusk.ui.component.base.DuskMenuPopup
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskFeedbackMotion
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskThemeGlassColors

/** 从零开始计数，宿主决定能否跨步。 */
@UiThread
@Composable
fun DuskStepper(steps: List<String>, current: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    require(current in steps.indices)
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    FlowRow(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm),
        verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm),
    ) {
        steps.forEachIndexed { index, title ->
            val active = current == index
            val interactionSource = remember { MutableInteractionSource() }
            val material = if (active) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
            val colorScheme = MaterialTheme.colorScheme
            val glass = if (glassEnabled) {
                duskThemeGlassColors(material)
            } else {
                null
            }
            val interactive = if (glassEnabled) {
                Modifier.duskPressEffect(interactionSource)
            } else {
                Modifier.duskPressFeedback(interactionSource, pressedScale = 0.97f, focusShape = CircleShape)
            }
            DuskSurface(
                modifier = Modifier.heightIn(min = duskThemeTokens().density.minimumTouch)
                    .then(interactive)
                    .selectable(
                        selected = active,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                shape = CircleShape,
                color = when {
                    glassEnabled -> Color.Transparent
                    active -> colorScheme.primary
                    else -> colorScheme.surfaceContainerHigh
                },
                contentColor = glass?.content ?: if (active) colorScheme.onPrimary else colorScheme.onSurface,
                glassMaterial = if (glassEnabled) material else null,
                contentAlignment = Alignment.Center,
            ) {
                DuskText(
                    text = "${index + 1} · $title",
                    modifier = Modifier.padding(horizontal = duskThemeTokens().spacing.lg, vertical = duskThemeTokens().spacing.md),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 零分表示尚未评分，读屏文案由宿主本地化。 */
@UiThread
@Composable
fun DuskRating(value: Int, onSelect: (Int) -> Unit, description: (Int) -> String, modifier: Modifier = Modifier, maximum: Int = 5) {
    require(maximum > 0 && value in 0..maximum)
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.xs),
    ) {
        for (score in 1..maximum) {
            val interactionSource = remember { MutableInteractionSource() }
            val material = if (score == value) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
            val glass = if (glassEnabled) {
                duskThemeGlassColors(material)
            } else {
                null
            }
            val interactive = if (glassEnabled) {
                Modifier.duskPressEffect(interactionSource)
            } else {
                Modifier.duskPressFeedback(interactionSource, pressedScale = 0.90f, focusShape = CircleShape)
            }
            val filled = score <= value
            DuskSurface(
                modifier = Modifier.sizeIn(minWidth = duskThemeTokens().density.minimumTouch, minHeight = duskThemeTokens().density.minimumTouch)
                    .then(interactive)
                    .selectable(
                        selected = score == value,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.RadioButton,
                    ) { onSelect(score) }
                    .semantics { contentDescription = description(score) },
                shape = CircleShape,
                color = when {
                    glassEnabled -> Color.Transparent
                    filled -> colorScheme.primaryContainer
                    else -> colorScheme.surfaceContainerLow
                },
                contentColor = glass?.content ?: if (filled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                glassMaterial = if (glassEnabled) material else null,
                contentAlignment = Alignment.Center,
            ) {
                DuskText(
                    text = if (filled) "★" else "☆",
                    modifier = Modifier.padding(duskThemeTokens().spacing.sm).clearAndSetSemantics {},
                    style = MaterialTheme.typography.headlineSmall,
                    color = glass?.content ?: if (filled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 可禁用的菜单或底栏操作。 */
class DuskAction(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** 点击后收起菜单，再交给宿主执行业务操作。 */
@UiThread
@Composable
fun DuskDropdownMenu(label: String, actions: List<DuskAction>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val enabled = actions.any { it.enabled }
    LaunchedEffect(enabled) { if (!enabled) open = false }
    DuskFeedbackMotion {
        Box(modifier) {
            DuskButton(text = label, onClick = { open = true }, enabled = enabled, variant = DuskButtonVariant.SECONDARY)
            DuskMenuPopup(
                expanded = open && enabled,
                onDismissRequest = { open = false },
                anchorHeight = duskThemeTokens().density.minimumTouch,
            ) {
                actions.forEach { action ->
                    DuskMenuItem(
                        text = action.label,
                        enabled = action.enabled,
                        onClick = { open = false; action.onClick() },
                    )
                }
            }
        }
    }
}

/** 放入详情页底栏插槽，内容自动避开系统导航栏。 */
@UiThread
@Composable
fun DuskBottomActionBar(actions: List<DuskAction>, modifier: Modifier = Modifier) {
    DuskSurface(
        modifier = modifier.fillMaxWidth(),
        shape = duskThemeTokens().shapes.material.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
        shadowElevation = 8.dp,
        glassMaterial = DuskGlassMaterial.FROSTED,
        glassElevated = true,
    ) {
        FlowRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(duskThemeTokens().spacing.md),
            horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm),
        ) {
            actions.forEach { action -> DuskButton(text = action.label, onClick = action.onClick, enabled = action.enabled) }
        }
    }
}
