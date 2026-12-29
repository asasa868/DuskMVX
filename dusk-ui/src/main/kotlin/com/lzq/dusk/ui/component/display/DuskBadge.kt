/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:52
 * @version 2.10.0
 * @description: 角标
 *
 * 计数为空时渲染小圆点，超过上限显示 `上限+`；颜色取自主题错误容器色，保证亮暗都有对比度。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskText

/**
 * 角标。
 *
 * @param modifier 外部修饰符。
 * @param count 计数，为空时渲染圆点。
 * @param maxCount 显示上限，超过时展示 `maxCount+`。
 * @param contentDescription 无障碍描述，建议由宿主传入「N 条未读」这类完整说法。
 */
@UiThread
@Composable
fun DuskBadge(
    modifier: Modifier = Modifier,
    count: Int? = null,
    maxCount: Int = 99,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
    }
    if (count == null) {
        Box(
            modifier = semanticsModifier
                .defaultMinSize(minWidth = 8.dp, minHeight = 8.dp)
                .background(color = MaterialTheme.colorScheme.error, shape = CircleShape),
        )
    } else {
        val label = if (count > maxCount) "$maxCount+" else count.toString()
        Box(
            modifier = semanticsModifier
                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                .background(color = MaterialTheme.colorScheme.error, shape = CircleShape)
                .padding(horizontal = duskThemeTokens().spacing.sm, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            DuskText(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onError,
                maxLines = 1,
            )
        }
    }
}
