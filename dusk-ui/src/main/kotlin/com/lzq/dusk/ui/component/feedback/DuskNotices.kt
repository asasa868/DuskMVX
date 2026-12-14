/**
 * @projectName com.lzq.dusk.ui.component.feedback
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:44
 * @version 2.6.0
 * @description: 折叠面板、提示气泡与通知横幅
 *
 * 提示支持点击和读屏触发，横幅使用礼貌播报，展开态由宿主持有。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import com.lzq.dusk.ui.token.DuskSpacing

/** 标题可切换可见性，折叠后内容退出焦点树。 */
@Composable
fun DuskAccordion(title: String, expanded: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button) { onChange(!expanded) }
                .semantics {
                    heading()
                    if (expanded) collapse { onChange(false); true } else expand { onChange(true); true }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (expanded) "−" else "+", Modifier.clearAndSetSemantics {})
        }
        if (expanded) content()
    }
}

/** 点击显示锚定提示，点外部或返回键收起。 */
@Composable
fun DuskTooltip(label: String, message: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton({ open = true }) { Text(label) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(message, Modifier.padding(DuskSpacing.md).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.inverseOnSurface)
        }
    }
}

/** 常驻通知，支持宿主提供撤销或关闭操作。 */
@Composable
fun DuskBanner(message: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(DuskSpacing.md)) {
            Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            action?.invoke()
        }
    }
}
