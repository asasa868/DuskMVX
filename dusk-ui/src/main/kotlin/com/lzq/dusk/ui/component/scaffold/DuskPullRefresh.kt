/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:33
 * @version 2.10.0
 * @description: 下拉刷新容器
 *
 * 基于 Foundation nestedScroll 自绘下拉手势与指示环；
 * 刷新状态由宿主控制，容器不发起任何请求。
 */
package com.lzq.dusk.ui.component.scaffold

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskCircularSpinner

/**
 * 下拉刷新容器。
 *
 * @param isRefreshing 是否正在刷新。
 * @param onRefresh 触发刷新回调。
 * @param modifier 外部修饰符。
 * @param enabled 是否启用下拉手势。
 * @param content 可滚动内容。
 */
@UiThread
@Composable
fun DuskPullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val pull = remember { mutableFloatStateOf(0f) }
    val latestEnabled = rememberUpdatedState(enabled)
    val latestRefreshing = rememberUpdatedState(isRefreshing)
    val latestOnRefresh = rememberUpdatedState(onRefresh)
    val connection = remember(threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && pull.floatValue > 0f) {
                    val consumed = (-available.y).coerceAtMost(pull.floatValue)
                    pull.floatValue -= consumed
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!latestEnabled.value || latestRefreshing.value || available.y <= 0f) return Offset.Zero
                pull.floatValue = (pull.floatValue + available.y * 0.55f).coerceAtMost(threshold * 1.6f)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val trigger = pull.floatValue >= threshold && latestEnabled.value && !latestRefreshing.value
                pull.floatValue = 0f
                if (trigger) latestOnRefresh.value()
                return Velocity.Zero
            }
        }
    }
    Box(modifier = modifier.nestedScroll(connection), contentAlignment = Alignment.TopCenter) {
        content()
        if (isRefreshing || pull.floatValue > 0f) {
            val indicator = if (isRefreshing) 1f else (pull.floatValue / threshold).coerceIn(0f, 1f)
            Box(
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(top = duskThemeTokens().density.minimumTouch / 2f)
                    .graphicsLayer {
                        alpha = indicator
                        translationY = if (isRefreshing) 0f else pull.floatValue * 0.22f
                    }
                    .semantics {
                        if (isRefreshing) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    },
            ) {
                DuskCircularSpinner(
                    size = 22.dp,
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
