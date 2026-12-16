/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:06
 * @version 2.5.0
 * @description: 底部弹层
 *
 * 使用 Material 3 模态底部弹层，圆角取自形状令牌；标题可选，内容槽由宿主填充。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors

/**
 * 底部弹层。
 *
 * @param onDismissRequest 关闭请求回调。
 * @param modifier 外部修饰符。
 * @param title 标题，为空时不渲染。
 * @param content 弹层内容。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    DuskFeedbackMotion {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            // Material 在传入修饰符之后放置弹层；外层裁切会截断移动后的内容。
            // 厚材质底色交给它的 Surface，保留原生位移、拖动柄及无障碍操作。
            modifier = modifier,
            sheetState = rememberModalBottomSheetState(),
            shape = DuskShapes.extraLarge,
            containerColor = glass.fill,
            contentColor = glass.content,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DuskDensity.page)
                    .padding(bottom = DuskDensity.page),
                verticalArrangement = Arrangement.spacedBy(DuskSpacing.md),
            ) {
                if (title != null) {
                    Text(text = title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                content()
            }
        }
    }
}
