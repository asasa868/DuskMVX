/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:45
 * @version 2.10.0
 * @description: 列表项
 *
 * 单行主文案与可选辅助信息、前置图标及尾部内容；整行承担点击语义，高度随字号增长。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 列表项。
 *
 * @param headline 主文案。
 * @param modifier 外部修饰符。
 * @param supportingText 辅助文案。
 * @param leadingIcon 前置图标。
 * @param leadingContentDescription 前置图标描述，可传空表示装饰。
 * @param trailingText 尾部文案。
 * @param trailingIcon 尾部图标；为空时，可点击行自动补右箭头，不可点击行不显示。
 * @param trailingContentDescription 尾部图标描述，可传空表示装饰。
 * @param onClick 点击回调，为空时不可点击。
 * @param enabled 是否可用。
 */
@UiThread
@Composable
fun DuskListItem(
    headline: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
    leadingContentDescription: String? = null,
    trailingText: String? = null,
    trailingIcon: ImageVector? = null,
    trailingContentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val clickModifier = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    }
    val feedback = when {
        onClick == null -> Modifier
        glassEnabled -> Modifier.duskPressEffect(interactionSource, enabled)
        else -> Modifier.duskPressFeedback(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = 0.985f,
            focusShape = duskThemeTokens().shapes.material.medium,
        )
    }
    // 可点击行默认给出「可进入」的视觉提示；不可点击的信息行保持干净。
    val effectiveTrailingIcon = trailingIcon ?: if (onClick != null) DuskIcons.ArrowForward else null
    DuskSurface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = duskThemeTokens().density.row)
            .alpha(if (enabled || onClick == null) 1f else 0.38f)
            .then(feedback)
            .then(clickModifier),
        shape = duskThemeTokens().shapes.material.medium,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        glassMaterial = if (glassEnabled && onClick != null) DuskGlassMaterial.CLEAR else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = duskThemeTokens().density.panel, vertical = duskThemeTokens().spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                DuskVectorIcon(imageVector = leadingIcon, contentDescription = leadingContentDescription)
                Spacer(Modifier.width(duskThemeTokens().spacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                DuskText(
                    text = headline,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (supportingText != null) {
                    DuskText(
                        text = supportingText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingText != null) {
                Spacer(Modifier.width(duskThemeTokens().spacing.sm))
                DuskText(
                    text = trailingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (effectiveTrailingIcon != null) {
                Spacer(Modifier.width(duskThemeTokens().spacing.sm))
                DuskVectorIcon(
                    imageVector = effectiveTrailingIcon,
                    contentDescription = trailingContentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
