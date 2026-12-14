/**
 * @projectName com.example.dusk.consumer25
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14
 * @version 2.5.0
 * @description: 可选 UI 制品的外部消费示例
 *
 * 只使用 `dusk-ui` 的公开入口、令牌、主题与组件，验证发布坐标可编译。
 */
package com.example.dusk.consumer25

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.DuskUi
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.DuskSpacing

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
