/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:27
 * @version 2.5.0
 * @description: 底部导航栏
 *
 * 条目由宿主提供（文案、图标、选中态与回调），组件只负责排布与主题配色；
 * 每项沿用 Material 3 的 48dp 触控目标与 Tab 语义。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors
import com.lzq.dusk.ui.token.duskReducedMotion
import com.lzq.dusk.ui.token.DuskSpacing

/**
 * 底部导航条目。
 *
 * @param label 文案。
 * @param icon 图标。
 * @param selected 是否选中。
 * @param onClick 点击回调。
 * @param enabled 是否可用。
 * @param contentDescription 图标描述，可传空复用可见文案。
 */
data class DuskBottomBarItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val contentDescription: String? = null,
)

/**
 * 底部导航栏。
 *
 * @param items 条目列表，为空时渲染空导航栏。
 * @param modifier 外部修饰符。
 */
@Composable
fun DuskBottomBar(
    items: List<DuskBottomBarItem>,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = items.indexOfFirst { it.selected }
    val glassColors = duskGlassColors(DuskGlassMaterial.FROSTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    val reducedMotion = duskReducedMotion()
    BoxWithConstraints(modifier = modifier) {
        val itemWidth = if (items.isEmpty()) 0.dp else maxWidth / items.size
        val offset by animateDpAsState(
            targetValue = if (selectedIndex < 0) 0.dp else itemWidth * selectedIndex,
            animationSpec = DuskMotion.travel(reducedMotion),
            label = "DuskNavigationTravel",
        )
        val lensColors = duskGlassColors(DuskGlassMaterial.CLEAR, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
        NavigationBar(
            modifier = Modifier.fillMaxWidth()
                .duskGlass(DuskGlassMaterial.FROSTED, DuskShapes.large)
                .drawBehind {
                    if (selectedIndex >= 0 && items.isNotEmpty()) {
                        val lensWidth = itemWidth.toPx()
                        val logicalOffset = offset.toPx()
                        val x = if (layoutDirection == LayoutDirection.Ltr) logicalOffset else size.width - logicalOffset - lensWidth
                        val inset = 4.dp.toPx()
                        val top = 4.dp.toPx()
                        val lensSize = Size((lensWidth - inset * 2).coerceAtLeast(0f), (size.height - top * 2).coerceAtLeast(0f))
                        val corner = CornerRadius(lensSize.height / 2f)
                        val topLeft = Offset(x + inset, top)
                        drawRoundRect(lensColors.fill, topLeft, lensSize, corner)
                        drawRoundRect(lensColors.rim, topLeft, lensSize, corner, style = Stroke(1.dp.toPx()))
                    }
                },
            containerColor = Color.Transparent,
        ) {
            items.forEach { item ->
                NavigationBarItem(
                    selected = item.selected,
                    onClick = item.onClick,
                    icon = { DuskVectorIcon(imageVector = item.icon, contentDescription = item.contentDescription) },
                    label = { Text(item.label, Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                    enabled = item.enabled,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = glassColors.content,
                        selectedTextColor = glassColors.content,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
