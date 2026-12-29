/**
 * @projectName com.lzq.dusk.ui.component.list
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:46
 * @version 2.10.0
 * @description: 分组异构列表与条目操作
 *
 * 分组标题和不同内容类型共享稳定键协议，分页条目可单独使用同一手势容器。
 */
package com.lzq.dusk.ui.component.list

import androidx.annotation.UiThread
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/** 连续同组共享一个标题。键须在列表中唯一，类型用于同类条目复用。 */
fun <T> LazyListScope.duskGroupedItems(
    rows: List<T>,
    key: (T) -> String,
    group: (T) -> String,
    type: (T) -> String,
    header: @Composable (String) -> Unit,
    content: @Composable (T) -> Unit,
) {
    var start = 0
    while (start < rows.size) {
        val title = group(rows[start])
        val first = key(rows[start])
        var end = start + 1
        while (end < rows.size && group(rows[end]) == title) end++
        item(key = "header:$first", contentType = "header") {
            Box(Modifier.semantics { heading() }) { header(title) }
        }
        items(rows.subList(start, end), key = { "item:" + key(it) }, contentType = { "type:" + type(it) }) { content(it) }
        start = end
    }
}

/** 条目在同组中的位置和操作。长按拖动按行高换算目标，侧滑超过半行宽触发操作。 */
@UiThread
@Composable
fun DuskActionRow(
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
    moveUp: String,
    moveDown: String,
    swipeLabel: String,
    onSwipe: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    require(index in 0 until count)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val move by rememberUpdatedState(onMove)
    val swipe by rememberUpdatedState(onSwipe)
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    Box(modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        customActions = buildList {
            if (index > 0) add(CustomAccessibilityAction(moveUp) { move(index - 1); true })
            if (index + 1 < count) add(CustomAccessibilityAction(moveDown) { move(index + 1); true })
            add(CustomAccessibilityAction(swipeLabel) { swipe(); true })
        }
    }) {
        if (dx != 0f) {
            DuskText(
                text = swipeLabel,
                modifier = Modifier.align(Alignment.CenterEnd).clearAndSetSemantics {},
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DuskSurface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .graphicsLayer { translationX = dx; translationY = dy }
                .pointerInput(direction) {
                    detectHorizontalDragGestures(
                        onDragCancel = { dx = 0f },
                        onDragEnd = {
                            val trigger = -dx * direction >= size.width / 2f
                            dx = 0f
                            if (trigger) swipe()
                        },
                    ) { change, amount ->
                        change.consume()
                        dx = ((dx + amount) * direction).coerceIn(-size.width.toFloat(), 0f) * direction
                    }
                }
                .pointerInput(index, count) {
                    detectDragGesturesAfterLongPress(
                        onDragCancel = { dy = 0f },
                        onDragEnd = {
                            val target = (index + (dy / size.height.coerceAtLeast(1)).roundToInt()).coerceIn(0, count - 1)
                            dy = 0f
                            if (index != target) move(target)
                        },
                    ) { change, amount -> change.consume(); dy += amount.y }
                },
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) { content() }
    }
}
