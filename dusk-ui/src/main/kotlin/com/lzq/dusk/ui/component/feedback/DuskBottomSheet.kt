/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:06
 * @version 2.10.0
 * @description: 底部弹层
 *
 * 使用 Compose Foundation 与平台 Dialog 自绘底部弹层；标题可选，内容槽由宿主填充。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskDialog
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 底部弹层。
 *
 * @param onDismissRequest 关闭请求回调。
 * @param modifier 外部修饰符。
 * @param title 标题，为空时不渲染。
 * @param content 弹层内容。
 */
@UiThread
@Composable
fun DuskBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    DuskDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.fillMaxWidth().widthIn(max = 640.dp),
        alignment = Alignment.BottomCenter,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        panelPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        glassMaterial = DuskGlassMaterial.THICK,
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(36.dp).height(4.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = duskThemeTokens().density.page)
                .padding(top = duskThemeTokens().spacing.md, bottom = duskThemeTokens().spacing.md),
            verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md),
        ) {
            if (title != null) {
                DuskText(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            content()
        }
    }
}
