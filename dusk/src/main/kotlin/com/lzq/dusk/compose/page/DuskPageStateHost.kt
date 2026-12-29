/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:00
 * @version 2.5.0
 * @description: 四态容器与默认渲染件
 *
 * 宿主传入状态、文案与内容槽，容器负责按态切换；空态与错误态文案、重试按钮文案都由宿主提供，
 * 库内不留任何业务文案。默认渲染件同时供分页桥复用，避免两套观感漂移。
 */
package com.lzq.dusk.compose.page

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.plugin.builtin.DuskLog

/** 错误态日志标签。 */
private const val LogTag = "DuskPageStateHost"

/** 四态渲染用的语义标签，供宿主与测试稳定定位，不随皮肤变化。 */
internal object DuskPageTags {
    const val Loading = "DuskPageLoading"
    const val Empty = "DuskPageEmpty"
    const val Error = "DuskPageError"
    const val End = "DuskPageEnd"
    const val List = "DuskPageList"
}

/**
 * 四态容器。
 *
 * `Content` 态直接渲染宿主内容槽，其余三态渲染默认件；状态由宿主计算，
 * 典型写法是 `DuskViewModel.uiState` 映射到 [DuskPageState] 后交给本容器。
 *
 * @param state 当前页面状态。
 * @param modifier 外层修饰符，通常传 `Modifier.fillMaxSize()`。
 * @param emptyText 空态文案，为空时不显示文字。
 * @param errorText 错误态文案，优先于 [DuskPageState.Error.message]；两者都为空时不显示文字。
 * @param retryLabel 重试按钮文案，为空时不渲染重试入口（即使状态携带了重试动作）。
 * @param content 内容态要渲染的页面主体。
 */
@UiThread
@Composable
fun DuskPageStateHost(
    state: DuskPageState,
    modifier: Modifier = Modifier,
    emptyText: String? = null,
    errorText: String? = null,
    retryLabel: String? = null,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (state) {
            DuskPageState.Loading -> DuskPageLoadingIndicator()
            DuskPageState.Empty -> DuskPageEmptyMessage(emptyText)
            is DuskPageState.Error -> DuskPageErrorMessage(
                message = errorText ?: state.message,
                retryLabel = retryLabel,
                onRetry = state.retry,
            )
            DuskPageState.Content -> content()
        }
    }
}

/** 默认加载件。 */
@UiThread
@Composable
internal fun DuskPageLoadingIndicator(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier = modifier.testTag(DuskPageTags.Loading))
}

/** 默认空态件；文案为空时只占位不显示文字。 */
@UiThread
@Composable
internal fun DuskPageEmptyMessage(text: String?, modifier: Modifier = Modifier) {
    Text(
        text = text.orEmpty(),
        modifier = modifier.testTag(DuskPageTags.Empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 默认错误态件：文案与重试入口都按宿主传参决定是否出现。 */
@UiThread
@Composable
internal fun DuskPageErrorMessage(
    message: String?,
    retryLabel: String?,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.testTag(DuskPageTags.Error),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onRetry != null && retryLabel != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = {
                    // 重试动作由宿主提供，单个动作失败不应连带页面崩溃；记录后保持当前错误态即可。
                    runCatching(onRetry).onFailure { DuskLog.w(LogTag, "重试动作执行失败", it) }
                },
            ) { Text(retryLabel) }
        }
    }
}
