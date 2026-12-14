/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 00:05
 * @version 2.6.0
 * @description: 发布构建仅保留调试面板的兼容签名
 *
 * 发布制品不引用调试视图、抓包记录或导出动作。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.ui.Modifier

/** 发布构建不显示调试面板。 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DuskDebugPanel(modifier: Modifier = Modifier) = Unit

/** 2.5 的 ABI 已暴露 Compose 生成的五个回调。旧调用方仍可链接，所有回调均为空操作。 */
@Suppress("ClassName", "FunctionName", "unused")
class `ComposableSingletons$DuskDebugPanelKt` {
    private companion object {
        @JvmField val INSTANCE = `ComposableSingletons$DuskDebugPanelKt`()
    }

    fun `getLambda$-362875877$dusk`(): (RowScope, Composer, Int) -> Unit = { _, _, _ -> }
    fun `getLambda$2079459012$dusk`(): (RowScope, Composer, Int) -> Unit = { _, _, _ -> }
    fun `getLambda$1414486042$dusk`(): (Composer, Int) -> Unit = { _, _ -> }
    fun `getLambda$-678127869$dusk`(): (Composer, Int) -> Unit = { _, _ -> }
    fun `getLambda$1781170052$dusk`(): (RowScope, Composer, Int) -> Unit = { _, _, _ -> }
}
