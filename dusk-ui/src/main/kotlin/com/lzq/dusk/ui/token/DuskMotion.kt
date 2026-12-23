/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: 动效令牌
 *
 * 时长以毫秒声明，曲线使用 Compose 内置缓动；组件不自行发明时长与曲线。
 */
package com.lzq.dusk.ui.token

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec

/** 全局动效刻度。 */
object DuskMotion {
    /** 按压膨胀与松手回弹，减少动效时直接落定。 */
    fun <T> press(reduced: Boolean = false): FiniteAnimationSpec<T> =
        DuskMotionTokens.Default.press.spec(reduced)

    /** 选择镜头跟随目标移动。 */
    fun <T> travel(reduced: Boolean = false): FiniteAnimationSpec<T> =
        DuskMotionTokens.Default.travel.spec(reduced)

    /** 内容与浮层舒展进入。 */
    fun <T> grow(reduced: Boolean = false): FiniteAnimationSpec<T> =
        DuskMotionTokens.Default.grow.spec(reduced)

    /** 退出与拖动落定不产生回摆。 */
    fun <T> settle(reduced: Boolean = false): FiniteAnimationSpec<T> =
        DuskMotionTokens.Default.settle.spec(reduced)

    /** 轻量状态切换时长（毫秒）。 */
    const val SHORT: Int = 150

    /** 常规进入与展开时长（毫秒）。 */
    const val MEDIUM: Int = 250

    /** 页面级过渡时长（毫秒）。 */
    const val LONG: Int = 400

    /** 标准缓动曲线。 */
    val standard: Easing = DuskMotionTokens.Default.standard.easing

    /** 强调缓动曲线，用于关键操作反馈。 */
    val emphasized: Easing = DuskMotionTokens.Default.emphasized.easing
}
