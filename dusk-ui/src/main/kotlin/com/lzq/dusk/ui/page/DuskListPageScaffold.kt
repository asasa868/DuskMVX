/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:00
 * @version 2.5.0
 * @description: 列表页面模板
 *
 * 顶栏 + 下拉刷新 + 四态容器的固定骨架，列表内容由宿主以可滚动布局填充；
 * 四态直接复用 A 线 `DuskPageState`/`DuskPageStateHost`，模板不新造状态体系。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.compose.adaptive.DuskListDetailScaffold
import com.lzq.dusk.compose.adaptive.DuskWindow
import com.lzq.dusk.compose.adaptive.currentDuskWindow
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.compose.page.DuskPageStateHost
import com.lzq.dusk.ui.component.scaffold.DuskPullRefresh
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/** 模板共享素净画布，内容和交互仍由原槽位及状态协议承载。 */
@UiThread
@Composable
internal fun Modifier.duskPageCanvas(): Modifier = background(MaterialTheme.colorScheme.background)

/** 列表沿用原模板的状态和下拉刷新，详情独立承载标题、返回与滚动状态。 */
@UiThread
@Composable
fun DuskListDetailPageScaffold(
    title: String,
    showDetail: Boolean,
    modifier: Modifier = Modifier,
    window: DuskWindow = currentDuskWindow(),
    state: DuskPageState = DuskPageState.Content,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    emptyText: String? = null,
    errorText: String? = null,
    retryText: String? = null,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
) {
    DuskListDetailScaffold(showDetail, modifier, window, list = {
        DuskListPageScaffold(
            title = title, state = state, isRefreshing = isRefreshing, onRefresh = onRefresh,
            emptyText = emptyText, errorText = errorText, retryText = retryText, content = list,
        )
    }, detail = detail)
}

/**
 * 列表页面模板。
 *
 * @param title 顶栏标题。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述，由宿主传入。
 * @param actions 顶栏右侧操作槽。
 * @param state 页面四态。
 * @param isRefreshing 是否正在刷新。
 * @param onRefresh 下拉刷新回调，为空时禁用下拉。
 * @param emptyText 空态文案。
 * @param errorText 错误态文案。
 * @param retryText 重试按钮文案。
 * @param content 列表内容，通常是一个 `LazyColumn`。
 */
@UiThread
@Composable
fun DuskListPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    state: DuskPageState = DuskPageState.Content,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    emptyText: String? = null,
    errorText: String? = null,
    retryText: String? = null,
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
        Box(modifier = Modifier.fillMaxSize()) {
            val body: @Composable () -> Unit = {
                DuskPageStateHost(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    emptyText = emptyText,
                    errorText = errorText,
                    retryLabel = retryText,
                    content = content,
                )
            }
            if (onRefresh == null) {
                body()
            } else {
                DuskPullRefresh(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    content = { body() },
                )
            }
        }
    }
}
