/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:10
 * @version 2.5.0
 * @description: 分页列表到四态的 Compose 桥
 *
 * 直接复用既有 `PageListController` 的分页快照：首屏加载映射加载态、空结果映射空态、
 * 无数据失败映射错误态（可重试）、有数据失败保留列表并在底部给出重试入口；
 * 下拉刷新走 Material3 既有实现，滚动接近底部时自动请求下一页，控制器自身保证同一时刻只有一个任务。
 */
package com.lzq.dusk.compose.page

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.compose.activity.collectPageState
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.state.PageListState
import kotlinx.coroutines.flow.distinctUntilChanged

/** 距列表末尾还有多少项时触发下一页加载。 */
private const val LoadMoreThreshold = 3

/**
 * 分页列表容器。
 *
 * 四态来源与 [PageListController] 一一对应，宿主只需提供条目渲染与文案：
 *
 * - 未加载过、首屏刷新中：加载态；
 * - 首屏空结果：空态（仍可下拉刷新）；
 * - 首屏失败：错误态，错误态的重试直接调用 [PageListController.retry]；
 * - 已有数据：内容态，加载更多失败时在列表底部显示错误与重试，不覆盖已有条目。
 *
 * 加载更多由容器在滚动接近末尾时自动触发，控制器会忽略重复请求；
 * 需要自定义滚动位置时把 [listState] 提到宿主侧统一管理，并可交给
 * [rememberDuskPageState] 与 `LazyListState.Saver` 一起做进程重建后的滚动恢复。
 * 与 `DuskViewModel` 配合时，控制器与加载逻辑放在 ViewModel 内，页面只负责传参与渲染。
 *
 * @param controller 分页控制器，由宿主创建并在页面销毁时关闭。
 * @param modifier 外层修饰符。
 * @param listState 列表滚动状态，宿主可提出用于保存滚动位置。
 * @param emptyText 空态文案，为空时不显示文字。
 * @param errorText 错误文案，优先于异常自带的 `message`。
 * @param retryLabel 重试按钮文案，为空时不渲染重试入口。
 * @param endText 到底提示，为空时到底不显示任何文字。
 * @param contentPadding 列表内边距，常用于给底部导航栏留白。
 * @param itemKey 条目稳定键，为空时按位置复用。
 * @param itemContent 条目渲染。
 */
@UiThread
@Composable
fun <T> DuskPagedContent(
    controller: PageListController<T>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    emptyText: String? = null,
    errorText: String? = null,
    retryLabel: String? = null,
    endText: String? = null,
    contentPadding: PaddingValues = PaddingValues(),
    itemKey: ((T) -> Any)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    val page by controller.collectPageState()

    LaunchedEffect(controller, listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val current = controller.state.value
                // 正在刷新、正在加载或上一次失败时不再自动请求，避免失败后立刻重入。
                if (current.isRefreshing || current.isLoadingMore || current.error != null) return@collect
                val total = listState.layoutInfo.totalItemsCount
                if (lastVisible >= 0 && total > 0 && lastVisible >= total - 1 - LoadMoreThreshold) {
                    controller.loadMore()
                }
            }
    }

    PullToRefreshBox(
        isRefreshing = page.isRefreshing && page.items.isNotEmpty(),
        onRefresh = { controller.refresh() },
        modifier = modifier,
    ) {
        when (val state = page.toDuskPageState(errorText = errorText, retry = { controller.retry() })) {
            DuskPageState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DuskPageLoadingIndicator()
            }
            DuskPageState.Empty -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                item {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        DuskPageEmptyMessage(emptyText)
                    }
                }
            }
            is DuskPageState.Error -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                item {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        DuskPageErrorMessage(state.message, retryLabel, state.retry)
                    }
                }
            }
            DuskPageState.Content -> LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(DuskPageTags.List),
                state = listState,
                contentPadding = contentPadding,
            ) {
                items(items = page.items, key = itemKey) { item -> itemContent(item) }
                if (page.isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { DuskPageLoadingIndicator(Modifier.size(24.dp)) }
                    }
                } else if (page.error != null) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            DuskPageErrorMessage(
                                message = errorText ?: page.error?.message,
                                retryLabel = retryLabel,
                                onRetry = { controller.retry() },
                            )
                        }
                    }
                } else if (!page.hasMore && endText != null) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = endText,
                                modifier = Modifier.testTag(DuskPageTags.End),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 分页快照到四态的纯映射。
 *
 * `page == 0` 表示控制器尚未加载过任何一页，因此空列表在首次刷新完成前保持加载态，
 * 而不是提前显示空态；有数据时即使失败也保持内容态，由列表底部展示失败与重试。
 *
 * @param errorText 宿主提供的错误文案，优先于异常自带文案。
 * @param retry 错误态的默认重试动作。
 */
internal fun <T> PageListState<T>.toDuskPageState(
    errorText: String? = null,
    retry: (() -> Unit)? = null,
): DuskPageState = when {
    error != null && items.isEmpty() -> DuskPageState.Error(errorText ?: error.message, retry)
    items.isEmpty() && (isRefreshing || page == 0) -> DuskPageState.Loading
    items.isEmpty() -> DuskPageState.Empty
    else -> DuskPageState.Content
}
