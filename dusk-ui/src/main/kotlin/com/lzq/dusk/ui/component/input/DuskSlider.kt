/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:36
 * @version 2.10.0
 * @description: 滑块
 *
 * 数值与区间由宿主控制；轨道、离散刻度与滑块均由 Compose Foundation 自绘。
 */
package com.lzq.dusk.ui.component.input

import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import kotlin.math.roundToInt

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
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalPadding = 14.dp
    val thumbSize = 26.dp
    val activeSteps = steps.coerceAtLeast(0)
    val range = if (valueRange.endInclusive > valueRange.start) valueRange else 0f..1f
    val clamped = if (value.isNaN()) range.start else value.coerceIn(range.start, range.endInclusive)
    val fraction = ((clamped - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val interactionSource = remember { MutableInteractionSource() }
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val latestOnFinished = rememberUpdatedState(onValueChangeFinished)

    fun snap(rawFraction: Float): Float {
        val normalized = rawFraction.coerceIn(0f, 1f)
        val snapped = if (activeSteps > 0) {
            val intervals = activeSteps + 1
            (normalized * intervals).roundToInt().coerceIn(0, intervals).toFloat() / intervals
        } else {
            normalized
        }
        return range.start + (range.endInclusive - range.start) * snapped
    }

    fun adjust(delta: Int) {
        if (!enabled) return
        val stepSize = (range.endInclusive - range.start) / (if (activeSteps > 0) activeSteps + 1 else 20)
        val next = (clamped + stepSize * delta).coerceIn(range.start, range.endInclusive)
        latestOnValueChange.value(next)
    }

    val paddingPx = with(density) { horizontalPadding.toPx() }
    val thumbPx = with(density) { thumbSize.toPx() }
    val semanticsModifier = modifier.semantics {
        if (contentDescription != null) this.contentDescription = contentDescription
        progressBarRangeInfo = ProgressBarRangeInfo(clamped, range)
        if (!enabled) disabled()
        setProgress { target ->
            if (!enabled) {
                false
            } else {
                val targetFraction = ((target - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                latestOnValueChange.value(snap(targetFraction))
                true
            }
        }
    }
    BoxWithConstraints(
        modifier = semanticsModifier
            .heightIn(min = duskThemeTokens().density.minimumTouch)
            .onKeyEvent { event ->
                if (!enabled || event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    val direction = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                    when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> { adjust(direction); true }
                        Key.DirectionLeft, Key.DirectionDown -> { adjust(-direction); true }
                        else -> false
                    }
                }
            }
            .focusable(enabled),
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(1.dp)
        val trackWidthPx = with(density) { trackWidth.toPx() }
        val thumbCenter = paddingPx + trackWidthPx * if (layoutDirection == LayoutDirection.Ltr) fraction else 1f - fraction
        val thumbOffset = (thumbCenter - thumbPx / 2f).roundToInt()
        val thumbFeedback = if (glassEnabled) {
            Modifier.duskPressEffect(interactionSource, enabled)
        } else {
            Modifier.duskPressFeedback(interactionSource, enabled, pressedScale = 0.92f, focusShape = CircleShape)
        }
        val trackModifier = Modifier
            .fillMaxWidth()
            .height(duskThemeTokens().density.minimumTouch)
            .pointerInput(enabled, range, activeSteps, layoutDirection, paddingPx, trackWidthPx) {
                if (!enabled) return@pointerInput
                fun emitAt(x: Float) {
                    val raw = ((x - paddingPx) / trackWidthPx).coerceIn(0f, 1f)
                    val directional = if (layoutDirection == LayoutDirection.Rtl) 1f - raw else raw
                    latestOnValueChange.value(snap(directional))
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)
                    emitAt(down.position.x)
                    down.consume()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.position != change.previousPosition) {
                                emitAt(change.position.x)
                                change.consume()
                            }
                            if (!change.pressed) break
                        }
                        interactionSource.tryEmit(PressInteraction.Release(press))
                    } catch (failure: Throwable) {
                        interactionSource.tryEmit(PressInteraction.Cancel(press))
                        throw failure
                    } finally {
                        latestOnFinished.value?.invoke()
                    }
                }
            }
        Canvas(trackModifier) {
            val startX = paddingPx
            val usable = (size.width - paddingPx * 2).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackHeight = 6.dp.toPx()
            val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = scheme.surfaceContainerHighest,
                topLeft = Offset(startX, centerY - trackHeight / 2f),
                size = Size(usable, trackHeight),
                cornerRadius = radius,
            )
            val activeWidth = usable * fraction
            val activeX = if (layoutDirection == LayoutDirection.Ltr) startX else size.width - startX - activeWidth
            drawRoundRect(
                color = scheme.primary,
                topLeft = Offset(activeX, centerY - trackHeight / 2f),
                size = Size(activeWidth, trackHeight),
                cornerRadius = radius,
            )
            if (activeSteps > 0) {
                repeat(activeSteps) { index ->
                    val raw = (index + 1f) / (activeSteps + 1)
                    val logical = if (layoutDirection == LayoutDirection.Ltr) raw else 1f - raw
                    drawCircle(
                        color = scheme.surface.copy(alpha = 0.86f),
                        radius = 1.5.dp.toPx(),
                        center = Offset(startX + usable * logical, centerY),
                    )
                }
            }
        }
        DuskSurface(
            modifier = Modifier.align(Alignment.CenterStart)
                .offset { IntOffset(thumbOffset, 0) }
                .then(thumbFeedback)
                .size(thumbSize),
            shape = CircleShape,
            color = scheme.surface,
            contentColor = scheme.onSurface,
            shadowElevation = if (glassEnabled) 0.dp else 3.dp,
            glassMaterial = if (glassEnabled) DuskGlassMaterial.CLEAR else null,
        ) {}
    }
}
