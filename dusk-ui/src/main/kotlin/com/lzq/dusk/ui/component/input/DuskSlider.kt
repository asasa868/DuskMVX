/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:36
 * @version 2.5.0
 * @description: 滑块
 *
 * 数值与区间由宿主控制；传入区间与步数后由 Material 3 负责离散化提示。
 */
package com.lzq.dusk.ui.component.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 滑块。
 *
 * @param value 当前值。
 * @param onValueChange 拖动过程中的值变化回调。
 * @param modifier 外部修饰符。
 * @param valueRange 取值区间。
 * @param steps 离散步数，0 表示连续。
 * @param enabled 是否可用。
 * @param contentDescription 无障碍描述，供读屏说明该滑块控制的含义。
 * @param onValueChangeFinished 拖动结束回调。
 */
@Composable
fun DuskSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val state = remember(valueRange, steps) { SliderState(value, steps, valueRange) }
    state.value = value
    val semanticsModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = semanticsModifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interactionSource,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                modifier = Modifier.duskGlass(DuskGlassMaterial.CLEAR, CircleShape)
                    .duskPressEffect(interactionSource, enabled),
                enabled = enabled,
            )
        },
    )
}
