/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:10
 * @version 2.5.0
 * @description: 加载指示
 *
 * 圆环 + 可选文案居中排布；文案由宿主传入，组件不内置「加载中」之类的业务文案。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.token.duskReducedMotion

/**
 * 加载指示。
 *
 * @param modifier 外部修饰符。
 * @param text 文案，为空时不显示。
 * @param size 圆环直径。
 */
@Composable
fun DuskLoading(
    modifier: Modifier = Modifier,
    text: String? = null,
    size: Dp = 40.dp,
) {
    Column(
        modifier = modifier.padding(DuskDensity.panel).semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (duskReducedMotion()) {
            CircularProgressIndicator(
                progress = { 0.75f },
                modifier = Modifier.size(size).clearAndSetSemantics {},
                strokeWidth = 3.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(size).clearAndSetSemantics {},
                strokeWidth = 3.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
        if (text != null) {
            Text(
                text = text,
                modifier = Modifier.padding(top = DuskSpacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
