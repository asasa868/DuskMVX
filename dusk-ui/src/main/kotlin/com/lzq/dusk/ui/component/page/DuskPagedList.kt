/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:36
 * @version 2.5.0
 * @description: 分页列表（UI 层）
 *
 * 直接委托 A 线 `DuskPagedContent`，不重复实现四态容器与加载更多；
 * 本层只补设计系统默认值（列表内边距、到底文案位）以便页面模板复用。
 */
package com.lzq.dusk.ui.component.page

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.compose.page.DuskPagedContent
import com.lzq.dusk.core.state.PageListController

/**
 * 分页列表。
 *
 * 四态、下拉刷新与加载更多全部来自 [DuskPagedContent]；文案与条目渲染由宿主传入。
 *
 * @param controller 分页控制器。
 * @param modifier 外部修饰符。
 * @param listState 列表滚动状态。
 * @param emptyText 空态文案。
 * @param errorText 错误文案。
 * @param retryText 重试按钮文案。
 * @param endText 到底文案。
 * @param contentPadding 列表内边距，默认左右留出页面级边距。
 * @param itemKey 条目稳定键。
 * @param itemContent 条目渲染。
 */
@UiThread
@Composable
fun <T> DuskPagedList(
    controller: PageListController<T>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    emptyText: String? = null,
    errorText: String? = null,
    retryText: String? = null,
    endText: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = duskThemeTokens().density.page),
    itemKey: ((T) -> Any)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    DuskPagedContent(
        controller = controller,
        modifier = modifier,
        listState = listState,
        emptyText = emptyText,
        errorText = errorText,
        retryLabel = retryText,
        endText = endText,
        contentPadding = contentPadding,
        itemKey = itemKey,
        itemContent = itemContent,
    )
}
