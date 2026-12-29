/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:20
 * @version 2.10.0
 * @description: 进度条
 *
 * 传进度时渲染确定性进度，传空时保留不确定进度语义；减少动效时静态展示。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.lzq.dusk.ui.component.base.DuskLinearProgress

/**
 * 进度条。
 *
 * @param modifier 外部修饰符。
 * @param progress 进度，范围 0..1；为空时渲染不确定进度。
 * @param contentDescription 无障碍描述，说明该进度代表的含义。
 */
@UiThread
@Composable
fun DuskProgressBar(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    contentDescription: String? = null,
) {
    val clamped = progress?.let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
    val semanticsModifier = modifier.fillMaxWidth().semantics {
        if (contentDescription != null) this.contentDescription = contentDescription
        progressBarRangeInfo = if (clamped == null) {
            ProgressBarRangeInfo.Indeterminate
        } else {
            ProgressBarRangeInfo(clamped, 0f..1f)
        }
    }
    DuskLinearProgress(
        progress = clamped,
        modifier = semanticsModifier,
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}
