/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: 基础按钮组件
 *
 * 无状态 + 回调 + 可透传 Modifier；加载态只改变展示，不吞掉点击语义。
 */
package com.lzq.dusk.ui.component.button

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.*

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
    val reduced = duskReducedMotion()
    val source = remember { MutableInteractionSource() }
    val glass = duskGlassColors(
        if (variant == DuskButtonVariant.PRIMARY) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR,
        MaterialTheme.colorScheme,
        LocalDuskGlassPolicy.current.highContrast,
    )
    val colors = when (variant) {
        DuskButtonVariant.PRIMARY -> ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = glass.content)
        DuskButtonVariant.SECONDARY -> ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = glass.content,
        )
        DuskButtonVariant.TEXT -> ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
        )
        DuskButtonVariant.DANGER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        )
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = DuskDensity.touch).duskPressEffect(source, active).then(
            if (active && variant in listOf(DuskButtonVariant.PRIMARY, DuskButtonVariant.SECONDARY)) {
                Modifier.duskGlass(if (variant == DuskButtonVariant.PRIMARY) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR, CircleShape)
            } else Modifier,
        ),
        enabled = active,
        interactionSource = source,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = DuskSpacing.xl, vertical = DuskSpacing.md),
        colors = colors,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                if (reduced) {
                    CircularProgressIndicator(
                        progress = { 0.75f },
                        modifier = Modifier.size(16.dp).clearAndSetSemantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
                        strokeWidth = 2.dp,
                        color = androidx.compose.material3.LocalContentColor.current,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = androidx.compose.material3.LocalContentColor.current,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(text = text)
        }
    }
}

@Preview(showBackground = true, name = "DuskButton")
@Composable
private fun DuskButtonPreview() {
    DuskTheme {
        DuskButton(text = "Dusk UI", onClick = {})
    }
}
