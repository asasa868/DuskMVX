/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:50
 * @version 2.10.0
 * @description: 文字头像
 *
 * 不引入图片加载库：展示 1-2 个字符的缩写，颜色默认取主题主容器色；
 * 语义整体合并为一条，读屏只播报一次描述。
 */
package com.lzq.dusk.ui.component.display

import androidx.annotation.UiThread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskText

/** 头像尺寸。 */
enum class DuskAvatarSize(val size: Dp) {
    /** 32dp，用于紧凑列表。 */
    SMALL(32.dp),

    /** 40dp，常规。 */
    MEDIUM(40.dp),

    /** 56dp，详情页。 */
    LARGE(56.dp),
}

/**
 * 文字头像。
 *
 * @param initials 展示的缩写文本，由宿主决定（通常取姓名首字）。
 * @param modifier 外部修饰符。
 * @param size 尺寸。
 * @param contentDescription 无障碍描述，读屏将整块头像视为一个节点播报。
 * @param backgroundColor 背景色，默认取主题主容器色。
 * @param contentColor 文本颜色，默认取主题主容器内容色。
 */
@UiThread
@Composable
fun DuskAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: DuskAvatarSize = DuskAvatarSize.MEDIUM,
    contentDescription: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val semanticsModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
    }
    Box(
        modifier = semanticsModifier.sizeIn(minWidth = size.size, minHeight = size.size)
            .background(color = backgroundColor, shape = CircleShape).padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        DuskText(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
