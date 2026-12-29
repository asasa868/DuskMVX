/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:24
 * @version 2.10.0
 * @description: 顶部应用栏
 *
 * 使用 Foundation 自绘系统导航栏；标题与导航图标由宿主传入，保证 48dp 触控目标。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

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
@UiThread
@Composable
fun DuskTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: ImageVector? = null,
    navigationContentDescription: String? = null,
    onNavigationClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    DuskSurface(
        modifier = modifier.fillMaxWidth(),
        shape = if (glassEnabled) duskThemeTokens().shapes.material.large else RectangleShape,
        color = scheme.surface.copy(alpha = 0.96f),
        contentColor = scheme.onSurface,
        border = if (glassEnabled) null else BorderStroke(
            1.dp,
            scheme.outlineVariant.copy(alpha = 0.52f),
        ),
        glassMaterial = DuskGlassMaterial.CLEAR,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding()
                    .heightIn(min = duskThemeTokens().density.minimumTouch).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (navigationIcon != null && onNavigationClick != null) {
                    DuskIconButton(
                        icon = navigationIcon,
                        contentDescription = navigationContentDescription,
                        onClick = onNavigationClick,
                    )
                }
                DuskText(
                    text = title,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) { actions() }
            }
            if (!glassEnabled) {
                Box(
                    Modifier.fillMaxWidth().height(1.dp)
                        .background(scheme.outlineVariant.copy(alpha = 0.55f)),
                )
            }
        }
    }
}
