/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:45
 * @version 2.5.0
 * @description: 列表项
 *
 * 单行主文案 + 可选辅助文案、前置图标与尾部内容；可点击时整行承担语义，最小高度 56dp。
 */
package com.lzq.dusk.ui.component.display

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.icon.DuskVectorIcon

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
    val clickModifier = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick)
    // 可点击行默认给出「可进入」的视觉提示；不可点击的信息行保持干净。
    val effectiveTrailingIcon = trailingIcon ?: if (onClick != null) DuskIcons.ArrowForward else null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(clickModifier)
            .padding(horizontal = DuskSpacing.lg, vertical = DuskSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            DuskVectorIcon(imageVector = leadingIcon, contentDescription = leadingContentDescription)
            Spacer(Modifier.width(DuskSpacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(DuskSpacing.sm))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (effectiveTrailingIcon != null) {
            Spacer(Modifier.width(DuskSpacing.sm))
            DuskVectorIcon(imageVector = effectiveTrailingIcon, contentDescription = trailingContentDescription)
        }
    }
}
