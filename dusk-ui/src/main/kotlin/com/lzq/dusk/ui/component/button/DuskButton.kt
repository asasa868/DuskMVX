/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.10.0
 * @description: 基础按钮组件
 *
 * 无状态 + 回调 + 可透传 Modifier；加载态只改变展示，不吞掉点击语义。
 */
package com.lzq.dusk.ui.component.button

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.base.DuskCircularSpinner
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskThemeGlassColors

/** 按钮视觉层级。 */
enum class DuskButtonVariant {
    /** 主操作。 */
    PRIMARY,

    /** 次操作。 */
    SECONDARY,

    /** 文字操作。 */
    TEXT,

    /** 危险操作。 */
    DANGER,
}

/**
 * 标准按钮。
 *
 * @param text 按钮文案，由宿主传入，组件不内置业务文案。
 * @param onClick 点击回调；加载中不触发。
 * @param modifier 外部修饰符。
 * @param enabled 是否可用。
 * @param loading 是否展示加载态。
 * @param variant 视觉层级。
 */
@UiThread
@Composable
fun DuskButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    variant: DuskButtonVariant = DuskButtonVariant.PRIMARY,
) {
    val active = enabled && !loading
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val glassMaterial = when (variant) {
        DuskButtonVariant.PRIMARY -> DuskGlassMaterial.TINTED
        DuskButtonVariant.SECONDARY -> DuskGlassMaterial.CLEAR
        else -> null
    }
    val glass = if (glassEnabled) {
        glassMaterial?.let {
            duskThemeGlassColors(it)
        }
    } else {
        null
    }
    val baseContainer: Color = when (variant) {
        DuskButtonVariant.PRIMARY -> if (glass != null) Color.Transparent else scheme.primary
        DuskButtonVariant.SECONDARY -> if (glass != null) Color.Transparent else scheme.secondaryContainer
        DuskButtonVariant.TEXT -> Color.Transparent
        DuskButtonVariant.DANGER -> scheme.error
    }
    val container = if (!active && variant != DuskButtonVariant.TEXT) {
        if (glassEnabled) scheme.surfaceContainerHigh.copy(alpha = 0.55f) else baseContainer.copy(alpha = 0.38f)
    } else {
        if (glassEnabled && glassMaterial != null && !active) scheme.surfaceContainerHigh.copy(alpha = 0.55f) else baseContainer
    }
    val content = if (!active) {
        scheme.onSurface.copy(alpha = 0.50f)
    } else when (variant) {
        DuskButtonVariant.PRIMARY -> glass?.content ?: scheme.onPrimary
        DuskButtonVariant.SECONDARY -> glass?.content ?: scheme.onSecondaryContainer
        DuskButtonVariant.TEXT -> if (glassEnabled) glass?.content ?: scheme.primary else scheme.primary
        DuskButtonVariant.DANGER -> scheme.onError
    }
    val interaction = if (glassEnabled) {
        Modifier.duskPressEffect(source, active)
    } else {
        Modifier.duskPressFeedback(source, active, pressedScale = 0.96f, focusShape = CircleShape)
    }
    DuskSurface(
        modifier = modifier.heightIn(min = duskThemeTokens().density.minimumTouch)
            .then(interaction)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = CircleShape,
        color = container,
        contentColor = content,
        glassMaterial = if (active && glassEnabled) glassMaterial else null,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = duskThemeTokens().spacing.xl, vertical = duskThemeTokens().spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                DuskCircularSpinner(
                    modifier = Modifier.size(16.dp).semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    },
                    size = 16.dp,
                    strokeWidth = 2.dp,
                    color = content,
                    trackColor = content.copy(alpha = 0.22f),
                )
                Spacer(Modifier.width(8.dp))
            }
            DuskText(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Preview(showBackground = true, name = "DuskButton")
@UiThread
@Composable
private fun DuskButtonPreview() {
    DuskTheme {
        DuskButton(text = stringResource(R.string.dusk_ui_text_preview_dusk_ui), onClick = {})
    }
}
