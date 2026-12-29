/**
 * @projectName com.lzq.dusk.ui.component.feedback
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:44
 * @version 2.10.0
 * @description: 折叠面板、提示气泡与通知横幅
 *
 * 提示支持点击和读屏触发，横幅使用礼貌播报，展开态由宿主持有。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskMenuPopup
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskReducedMotion

/** 标题可切换可见性，折叠后内容退出焦点树。 */
@UiThread
@Composable
fun DuskAccordion(title: String, expanded: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduced = duskReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val feedback = if (glassEnabled) {
        Modifier.duskPressEffect(interactionSource)
    } else {
        Modifier.duskPressFeedback(interactionSource, pressedScale = 0.985f, focusShape = duskThemeTokens().shapes.material.medium)
    }
    Column(modifier.animateContentSize(duskThemeTokens().motion.grow.spec(reduced))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = duskThemeTokens().density.row)
                .then(feedback)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onChange(!expanded) }
                .padding(horizontal = duskThemeTokens().density.panel, vertical = duskThemeTokens().spacing.md)
                .semantics {
                    heading()
                    if (expanded) collapse { onChange(false); true } else expand { onChange(true); true }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuskText(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DuskText(
                text = if (expanded) "−" else "+",
                modifier = Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) Box(Modifier.padding(horizontal = duskThemeTokens().density.panel, vertical = duskThemeTokens().spacing.md)) { content() }
    }
}

/** 点击显示锚定提示，点外部或返回键收起。 */
@UiThread
@Composable
fun DuskTooltip(label: String, message: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        DuskButton(text = label, onClick = { open = true }, variant = DuskButtonVariant.TEXT)
        DuskMenuPopup(expanded = open, onDismissRequest = { open = false }, anchorHeight = duskThemeTokens().density.minimumTouch) {
            DuskText(
                text = message,
                modifier = Modifier.widthIn(max = 320.dp).padding(duskThemeTokens().density.panel)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 常驻通知，支持宿主提供撤销或关闭操作。 */
@UiThread
@Composable
fun DuskBanner(message: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    DuskSurface(
        modifier = modifier.fillMaxWidth(),
        shape = duskThemeTokens().shapes.material.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
        shadowElevation = 2.dp,
        glassMaterial = DuskGlassMaterial.FROSTED,
    ) {
        Column(Modifier.padding(duskThemeTokens().density.panel), verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm)) {
            DuskText(
                text = message,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            action?.invoke()
        }
    }
}
