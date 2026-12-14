/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: 间距令牌
 *
 * 采用 4dp 基准刻度，组件只引用令牌而不写裸数值，便于后续统一调整密度。
 */
package com.lzq.dusk.ui.token

import androidx.compose.ui.unit.dp

/** 全局间距刻度。 */
object DuskSpacing {
    /** 无间距。 */
    val none = 0.dp

    /** 极紧凑间距。 */
    val xs = 4.dp

    /** 紧凑间距。 */
    val sm = 8.dp

    /** 常规间距。 */
    val md = 12.dp

    /** 内容块间距。 */
    val lg = 16.dp

    /** 分区间距。 */
    val xl = 24.dp

    /** 页面级间距。 */
    val xxl = 32.dp

    /** 大区块间距。 */
    val xxxl = 48.dp
}
