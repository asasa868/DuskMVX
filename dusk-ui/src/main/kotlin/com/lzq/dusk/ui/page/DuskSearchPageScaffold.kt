/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:14
 * @version 2.5.0
 * @description: 搜索页面模板
 *
 * 顶栏 + 搜索条 + 四态结果区；关键词与提交动作由宿主控制，结果区复用 A 线四态容器。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.compose.page.DuskPageStateHost
import com.lzq.dusk.ui.component.input.DuskSearchBar
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 搜索页面模板。
 *
 * @param title 顶栏标题。
 * @param query 当前关键词。
 * @param onQueryChange 关键词变化回调。
 * @param onSearch 提交搜索回调。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述。
 * @param actions 顶栏右侧操作槽。
 * @param placeholder 搜索条占位文案。
 * @param clearContentDescription 清空按钮描述，为空时不渲染清空按钮。
 * @param onClear 清空回调。
 * @param state 结果区四态。
 * @param emptyText 空态文案。
 * @param errorText 错误态文案。
 * @param retryText 重试按钮文案。
 * @param retry 错误态重试回调。
 * @param content 结果内容，为空时只渲染状态区。
 */
@UiThread
@Composable
fun DuskSearchPageScaffold(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    placeholder: String? = null,
    clearContentDescription: String? = null,
    onClear: (() -> Unit)? = null,
    state: DuskPageState = DuskPageState.Content,
    emptyText: String? = null,
    errorText: String? = null,
    retryText: String? = null,
    retry: (() -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val resolvedState = if (state is DuskPageState.Error && state.retry == null && retry != null) {
        DuskPageState.Error(state.message, retry)
    } else {
        state
    }
    Column(modifier = modifier.fillMaxSize().duskPageCanvas()) {
        DuskTopAppBar(
            title = title,
            navigationIcon = if (onBack == null) null else DuskIcons.ArrowBack,
            navigationContentDescription = backContentDescription,
            onNavigationClick = onBack,
            actions = actions,
        )
        DuskSearchBar(
            value = query,
            onValueChange = onQueryChange,
            onSearch = onSearch,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = duskThemeTokens().density.page, vertical = duskThemeTokens().spacing.sm),
            placeholder = placeholder,
            clearContentDescription = clearContentDescription,
            onClear = onClear,
        )
        DuskPageStateHost(
            state = resolvedState,
            modifier = Modifier.fillMaxSize(),
            emptyText = emptyText,
            errorText = errorText,
            retryLabel = retryText,
            content = { content?.invoke() },
        )
    }
}
