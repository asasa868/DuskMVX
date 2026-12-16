/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:30
 * @version 2.5.0
 * @description: 顶部标签页
 *
 * 只承载标签切换，不管理页面内容；选中下标由宿主控制，点击通过回调回传。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 顶部标签页。
 *
 * @param tabs 标签文案列表，由宿主传入。
 * @param selectedIndex 当前选中下标。
 * @param onSelect 选中回调。
 * @param modifier 外部修饰符。
 * @param enabled 是否可切换。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) {
        Box(modifier.heightIn(min = DuskDensity.touch))
        return
    }
    val safeIndex = selectedIndex.coerceIn(tabs.indices)
    val reducedMotion = duskReducedMotion()
    val glassColors = duskGlassColors(DuskGlassMaterial.CLEAR, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    SecondaryScrollableTabRow(
        selectedTabIndex = safeIndex,
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        indicator = {
            val indicatorModifier = if (reducedMotion) {
                Modifier.tabIndicatorLayout { measurable, constraints, positions ->
                    val selectedPosition = positions.getOrNull(safeIndex)
                    val width = selectedPosition?.width?.roundToPx()?.coerceAtMost(constraints.maxWidth) ?: 0
                    val height = constraints.maxHeight
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(constraints.maxWidth, height) {
                        if (selectedPosition != null) {
                            placeable.placeRelative(selectedPosition.left.roundToPx(), 0)
                        }
                    }
                }
            } else {
                Modifier.tabIndicatorOffset(safeIndex, matchContentSize = true)
            }
            Box(
                indicatorModifier.fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .duskGlass(DuskGlassMaterial.CLEAR, DuskShapes.extraLarge),
            )
        },
    ) {
        tabs.forEachIndexed { index, label ->
            Tab(
                selected = index == safeIndex,
                onClick = { onSelect(index) },
                enabled = enabled,
                text = { Text(label, textAlign = TextAlign.Center) },
                selectedContentColor = glassColors.content,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
