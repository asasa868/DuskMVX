/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:33
 * @version 2.5.0
 * @description: 下拉刷新容器
 *
 * 直接复用 Material 3 的 PullToRefreshBox，只统一主题配色与回调形状；
 * 刷新状态由宿主控制，容器不发起任何请求。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 下拉刷新容器。
 *
 * @param isRefreshing 是否正在刷新。
 * @param onRefresh 触发刷新回调。
 * @param modifier 外部修饰符。
 * @param enabled 是否启用下拉手势。
 * @param content 可滚动内容。
 */
@Composable
fun DuskPullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}
