/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:24
 * @version 2.5.0
 * @description: 顶部应用栏
 *
 * 标题与导航图标都由宿主传入；导航按钮只在图标与回调同时存在时渲染，保证 48dp 触控目标。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.lzq.dusk.ui.icon.DuskVectorIcon
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.duskGlassColors

/**
 * 顶部应用栏。
 *
 * @param title 标题。
 * @param modifier 外部修饰符。
 * @param navigationIcon 导航图标。
 * @param navigationContentDescription 导航图标描述。
 * @param onNavigationClick 导航回调，为空时不渲染导航按钮。
 * @param actions 右侧操作槽。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: ImageVector? = null,
    navigationContentDescription: String? = null,
    onNavigationClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val glassColors = duskGlassColors(DuskGlassMaterial.CLEAR, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier.duskGlass(DuskGlassMaterial.CLEAR, DuskShapes.large),
        navigationIcon = if (navigationIcon != null && onNavigationClick != null) {
            {
                IconButton(onClick = onNavigationClick) {
                    DuskVectorIcon(imageVector = navigationIcon, contentDescription = navigationContentDescription)
                }
            }
        } else {
            {}
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            navigationIconContentColor = glassColors.content,
            titleContentColor = glassColors.content,
            actionIconContentColor = glassColors.content,
        ),
    )
}
