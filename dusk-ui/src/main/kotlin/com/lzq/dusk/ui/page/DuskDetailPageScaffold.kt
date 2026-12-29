/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:05
 * @version 2.5.0
 * @description: 详情页面模板
 *
 * 顶栏 + 纵向滚动内容 + 可选底栏；滚动与底栏之间的层级固定，宿主只填内容槽。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 详情页面模板。
 *
 * @param title 顶栏标题。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述，由宿主传入。
 * @param actions 顶栏右侧操作槽。
 * @param bottomBar 底部操作栏，为空时不渲染。
 * @param content 详情内容，纵向滚动。
 */
@UiThread
@Composable
fun DuskDetailPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize().duskPageCanvas()) {
        DuskTopAppBar(
            title = title,
            navigationIcon = if (onBack == null) null else DuskIcons.ArrowBack,
            navigationContentDescription = backContentDescription,
            onNavigationClick = onBack,
            actions = actions,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(duskThemeTokens().density.page),
            content = content,
        )
        if (bottomBar != null) {
            bottomBar()
        }
    }
}
