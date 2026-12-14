/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:20
 * @version 2.5.0
 * @description: 进度条
 *
 * 传进度时渲染确定性进度，传空时渲染不确定进度；语义中的进度范围由 Material 3 组件提供。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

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
    if (progress == null) {
        LinearProgressIndicator(modifier = semanticsModifier)
    } else {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = semanticsModifier,
        )
    }
}
