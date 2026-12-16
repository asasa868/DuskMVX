/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14
 * @version 2.7.0
 * @description: 可选 UI 制品的外部消费示例
 *
 * 只使用 `dusk-ui` 的公开入口、令牌、主题与组件，验证发布坐标可编译。
 */
package com.example.dusk.consumer27

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.ui.page.DuskListPageScaffold
import com.lzq.dusk.ui.DuskUi
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.DuskSpacing

// region snippet:consumer27.button
/** UI 基础版入口示例：主题、间距令牌与按钮组件一起使用。 */
@Composable
fun DuskUiSample(modifier: Modifier = Modifier) {
    DuskTheme {
        DuskButton(
            text = "Dusk UI " + DuskUi.VERSION,
            onClick = {},
            modifier = modifier.padding(DuskSpacing.md),
        )
    }
}
// endregion

// region snippet:consumer27.theme
@Composable
fun ReadingTheme(dark: Boolean, dynamic: Boolean, content: @Composable () -> Unit) {
    DuskTheme(darkTheme = dark) {
        val context = LocalContext.current
        val colors = when {
            !dynamic || Build.VERSION.SDK_INT < 31 -> MaterialTheme.colorScheme
            dark -> dynamicDarkColorScheme(context)
            else -> dynamicLightColorScheme(context)
        }
        MaterialTheme(colorScheme = colors, content = content)
    }
}
// endregion

// region snippet:consumer27.list
@Composable
fun ReadingList(state: DuskPageState, onBack: () -> Unit, rows: @Composable () -> Unit) {
    DuskListPageScaffold(
        title = "我的收藏",
        state = state,
        onBack = onBack,
        backContentDescription = "返回上一页",
        emptyText = "还没有收藏文章",
        retryText = "重新加载",
        content = rows,
    )
}
// endregion
