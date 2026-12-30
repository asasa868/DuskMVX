/**
 * @projectName com.lzq.dusk.ui.component.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:38
 * @version 2.8.0
 * @description: 图片缩放与平移
 *
 * 按等比完整显示后的图片尺寸约束偏移，原始比例下单指交给画廊翻页。
 */
package com.lzq.dusk.ui.component.media

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

/** 坐标均以可视区左上角为原点，图片图层以自身中心缩放。 */
internal class GalleryTransform(val viewport: IntSize, image: IntSize) {
    private val fit = min(viewport.width.toFloat() / image.width, viewport.height.toFloat() / image.height)
    private val fitted = Offset(image.width * fit, image.height * fit)
    private val center = Offset(viewport.width / 2f, viewport.height / 2f)
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    fun toggle(anchor: Offset = center) {
        if (scale > 1f) {
            scale = 1f
            offset = Offset.Zero
        } else {
            transform(anchor, 2f, Offset.Zero)
        }
    }

    fun transform(anchor: Offset, zoom: Float, pan: Offset) {
        val next = (scale * zoom).coerceIn(1f, 5f)
        // 保持触点下的像素不变，再叠加本帧的双指中心位移。
        val target = offset + (anchor - center - offset) * (1f - next / scale) + pan
        val bounds = fitted * (next / 2f) - center
        val x = bounds.x.coerceAtLeast(0f)
        val y = bounds.y.coerceAtLeast(0f)
        offset = if (next == 1f) Offset.Zero else Offset(target.x.coerceIn(-x, x), target.y.coerceIn(-y, y))
        scale = next
    }
}

internal fun Modifier.galleryGestures(state: GalleryTransform): Modifier = this
    .pointerInput(state) { detectTapGestures(onDoubleTap = { state.toggle(it) }) }
    .pointerInput(state) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var captured = state.scale > 1f
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) captured = true
                if (captured && event.changes.any { it.pressed && it.previousPressed }) {
                    state.transform(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan())
                    // 缩回原始比例后仍持有本轮手势，避免最后一指抬起时误翻页。
                    event.changes.filter { it.position != it.previousPosition }.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
