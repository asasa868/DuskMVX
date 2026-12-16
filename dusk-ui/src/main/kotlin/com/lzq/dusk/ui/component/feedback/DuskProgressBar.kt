/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:20
 * @version 2.5.0
 * @description: 进度条
 *
 * 传进度时渲染确定性进度，传空时保留不确定进度语义；减少动效时静态展示。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 进度条。
 *
 * @param modifier 外部修饰符。
 * @param progress 进度，范围 0..1；为空时渲染不确定进度。
 * @param contentDescription 无障碍描述，说明该进度代表的含义。
 */
@Composable
fun DuskProgressBar(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription == null) {
        modifier.fillMaxWidth()
    } else {
        modifier.fillMaxWidth().semantics { this.contentDescription = contentDescription }
    }
    if (progress == null && duskReducedMotion()) {
        // 静态占位仍保留不确定进度语义，不冒充已完成百分比。
        Box(semanticsModifier.height(6.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
            Box(Modifier.fillMaxWidth(0.4f).height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    } else if (progress == null) {
        LinearProgressIndicator(modifier = semanticsModifier, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    } else {
        LinearProgressIndicator(
            progress = { if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f) },
            modifier = semanticsModifier,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}
