/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:08
 * @version 2.5.0
 * @description: 表单页面模板
 *
 * 顶栏 + 可滚动表单 + 底部主操作按钮；提交状态由宿主控制，加载中按钮自动禁用并展示进度。
 */
package com.lzq.dusk.ui.page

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
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 表单页面模板。
 *
 * @param title 顶栏标题。
 * @param submitText 提交按钮文案，由宿主传入。
 * @param onSubmit 提交回调。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述。
 * @param actions 顶栏右侧操作槽。
 * @param submitEnabled 提交按钮是否可用。
 * @param submitting 是否提交中（按钮展示加载态并禁用）。
 * @param content 表单内容，纵向滚动。
 */
@Composable
fun DuskFormPageScaffold(
    title: String,
    submitText: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    submitEnabled: Boolean = true,
    submitting: Boolean = false,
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
        DuskButton(
            text = submitText,
            onClick = onSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = duskThemeTokens().density.page, vertical = duskThemeTokens().spacing.md),
            enabled = submitEnabled,
            loading = submitting,
        )
    }
}
