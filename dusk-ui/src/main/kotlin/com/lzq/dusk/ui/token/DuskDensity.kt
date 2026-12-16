/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 15:00
 * @version 2.9.0
 * @description: 控件密度与触控刻度
 *
 * 视觉尺寸与触控面积分离，文字高度始终按内容增长。
 */
package com.lzq.dusk.ui.token

import androidx.compose.ui.unit.dp

/** 同一操作行只采用一个视觉高度，交互高度不得小于触控刻度。 */
object DuskDensity {
    /** 紧凑视觉高度。 */
    val compact = 32.dp
    /** 常规视觉高度。 */
    val regular = 40.dp
    /** 手机触控最小高度。 */
    val touch = 48.dp
    /** 带辅助信息的列表行最小高度。 */
    val row = 64.dp
    /** 阅读与表单页面的水平留白。 */
    val page = 24.dp
    /** 内容卡片内边距。 */
    val panel = 20.dp
}
