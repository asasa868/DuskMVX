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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.lzq.dusk.ui.icon.DuskVectorIcon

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
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        items.forEach { item ->
            NavigationBarItem(
                selected = item.selected,
                onClick = item.onClick,
                icon = { DuskVectorIcon(imageVector = item.icon, contentDescription = item.contentDescription) },
                label = { Text(item.label) },
                enabled = item.enabled,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
