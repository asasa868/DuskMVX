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

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import com.lzq.dusk.ui.token.DuskSpacing

/** 从零开始计数，宿主决定能否跨步。 */
@Composable
fun DuskStepper(steps: List<String>, current: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    require(current in steps.indices)
    FlowRow(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
        steps.forEachIndexed { index, title ->
            val active = current == index
            Surface(
                selected = active,
                onClick = { onSelect(index) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                shape = MaterialTheme.shapes.medium,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            ) {
                Box(Modifier.padding(DuskSpacing.md), contentAlignment = Alignment.Center) { Text("${index + 1} · $title") }
            }
        }
    }
}

/** 零分表示尚未评分，读屏文案由宿主本地化。 */
@Composable
fun DuskRating(value: Int, onSelect: (Int) -> Unit, description: (Int) -> String, modifier: Modifier = Modifier, maximum: Int = 5) {
    require(maximum > 0 && value in 0..maximum)
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
        for (score in 1..maximum) {
            Box(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .selectable(value == score, role = Role.RadioButton) { onSelect(score) }
                    .semantics { contentDescription = description(score) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (score <= value) "★" else "☆",
                    Modifier.clearAndSetSemantics {},
                    color = MaterialTheme.colorScheme.primary,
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
    Box(modifier) {
        OutlinedButton({ open = true }, enabled = actions.isNotEmpty()) { Text(label) }
        DropdownMenu(open, { open = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    enabled = action.enabled,
                    onClick = { open = false; action.onClick() },
                )
            }
        }
    }
}

/** 放入详情页底栏插槽，内容自动避开系统导航栏。 */
@Composable
fun DuskBottomActionBar(actions: List<DuskAction>, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), tonalElevation = 3.dp) {
        FlowRow(
            Modifier.navigationBarsPadding().padding(DuskSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm, Alignment.End),
        ) {
            actions.forEach { action -> Button(action.onClick, enabled = action.enabled) { Text(action.label) } }
        }
    }
}
