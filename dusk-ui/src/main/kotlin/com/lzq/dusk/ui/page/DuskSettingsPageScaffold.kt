/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:11
 * @version 2.5.0
 * @description: 设置页面模板
 *
 * 顶栏 + 设置列表容器；分组标题、行与开关由宿主用展示/输入组组件拼装。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 设置页面模板。
 *
 * @param title 顶栏标题。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述。
 * @param actions 顶栏右侧操作槽。
 * @param content 设置列表，通常是一个 `LazyColumn`。
 */
@UiThread
@Composable
fun DuskSettingsPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxSize().duskPageCanvas()) {
        DuskTopAppBar(
            title = title,
            navigationIcon = if (onBack == null) null else DuskIcons.ArrowBack,
            navigationContentDescription = backContentDescription,
            onNavigationClick = onBack,
            actions = actions,
        )
        content()
    }
}
