/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:51
 * @version 2.8.0
 * @description 按可用区域分配列表和详情
 *
 * 在窗口坐标中切出安全区域，回到局部坐标布局，左右顺序跟随书写方向。
 */
package com.lzq.dusk.compose.adaptive

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.compose.activity.DuskWindowWidthClass
import com.lzq.dusk.compose.activity.EXPANDED_BREAKPOINT_DP
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlin.math.ceil
import kotlin.math.floor

internal fun safePanes(frame: IntRect, hinges: List<DuskHinge>, origin: Offset, rtl: Boolean): List<IntRect> {
    var panes = listOf(frame)
    for (hinge in hinges) {
        val rect = hinge.bounds.translate(-origin)
        panes = panes.flatMap { pane ->
            if (rect.right <= pane.left || rect.left >= pane.right || rect.bottom <= pane.top || rect.top >= pane.bottom) {
                listOf(pane)
            } else if (hinge.vertical) {
                listOf(pane.copy(right = floor(rect.left).toInt()), pane.copy(left = ceil(rect.right).toInt()))
            } else {
                listOf(pane.copy(bottom = floor(rect.top).toInt()), pane.copy(top = ceil(rect.bottom).toInt()))
            }
        }.filter { it.width > 0 && it.height > 0 }
    }
    return panes.sortedByDescending { it.width.toLong() * it.height }.take(2)
        .sortedWith(compareBy({ it.top }, { if (rtl) -it.left else it.left }))
}

/** 有界容器内，窄屏由 [showDetail] 选页，展开屏或分隔铰链两侧同时显示。选中项和返回由宿主管理。 */
@UiThread
@Composable
fun DuskListDetailScaffold(
    showDetail: Boolean,
    modifier: Modifier = Modifier,
    window: DuskWindow = currentDuskWindow(),
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        with(LocalDensity.current) {
            require(constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
                DuskErrorText.resolveKey("dusk_error_adaptive_bounded_size_required")
            }
            val frame = IntRect(0, 0, constraints.maxWidth, constraints.maxHeight)
            val safe = safePanes(frame, window.hinges, origin, rtl)
            val panes = when {
                safe.size == 2 && safe.all { it.width >= 240.dp.roundToPx() && it.height >= 160.dp.roundToPx() } -> safe
                safe == listOf(frame) && window.width == DuskWindowWidthClass.EXPANDED && maxWidth >= EXPANDED_BREAKPOINT_DP.dp -> {
                    val split = frame.width / 2
                    val halves = listOf(frame.copy(right = split), frame.copy(left = split))
                    if (rtl) halves.reversed() else halves
                }
                else -> listOfNotNull(safe.maxByOrNull { it.width.toLong() * it.height })
            }
            panes.forEachIndexed { index, pane ->
                val isDetail = if (panes.size == 1) showDetail else index == 1
                key(isDetail) {
                    val start = if (rtl) frame.width - pane.right else pane.left
                    Box(Modifier.offset { IntOffset(start, pane.top) }
                        .size(pane.width.toDp(), pane.height.toDp()).clipToBounds()
                        .semantics { isTraversalGroup = true }) {
                        if (isDetail) detail() else list()
                    }
                }
            }
        }
    }
}
