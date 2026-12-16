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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.*

/** 标题可切换可见性，折叠后内容退出焦点树。 */
@Composable
fun DuskAccordion(title: String, expanded: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduced = duskReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier.animateContentSize(DuskMotion.grow(reduced))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = DuskDensity.row)
                .duskPressEffect(interactionSource)
                .clickable(interactionSource = interactionSource, indication = ripple(), role = Role.Button) { onChange(!expanded) }
                .padding(horizontal = DuskDensity.panel, vertical = DuskSpacing.md)
                .semantics {
                    heading()
                    if (expanded) collapse { onChange(false); true } else expand { onChange(true); true }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (expanded) "−" else "+", Modifier.clearAndSetSemantics {})
        }
        if (expanded) Box(Modifier.padding(horizontal = DuskDensity.panel, vertical = DuskSpacing.md)) { content() }
    }
}

/** 点击显示锚定提示，点外部或返回键收起。 */
@Composable
fun DuskTooltip(label: String, message: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    DuskFeedbackMotion {
        Box(modifier) {
            DuskButton(text = label, onClick = { open = true }, variant = DuskButtonVariant.TEXT)
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.large, elevated = true),
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                shape = DuskShapes.large,
            ) {
                Text(message, Modifier.widthIn(max = 320.dp).padding(DuskDensity.panel).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium, color = glass.content)
            }
        }
    }
}

/** 常驻通知，支持宿主提供撤销或关闭操作。 */
@Composable
fun DuskBanner(message: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    val glass = duskGlassColors(DuskGlassMaterial.FROSTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    Surface(modifier.fillMaxWidth().duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.large),
        shape = DuskShapes.large, color = Color.Transparent, contentColor = glass.content) {
        Column(Modifier.padding(DuskDensity.panel), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
            Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            action?.invoke()
        }
    }
}
