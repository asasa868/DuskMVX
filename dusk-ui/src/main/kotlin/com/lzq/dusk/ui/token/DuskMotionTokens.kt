/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 结构化动效令牌
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.token

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Immutable

/**
 * 弹簧参数，阻尼比和刚度均为正有限值，不额外引入可见阈值。
 *
 * @param dampingRatio 阻尼比。
 * @param stiffness 刚度。
 * @throws IllegalArgumentException 参数不合法时抛出。
 */
@Immutable
data class DuskSpringToken(val dampingRatio: Float, val stiffness: Float) {
    init {
        require(dampingRatio.isFinite() && dampingRatio > 0f) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_spring_damping_ratio_must_positive_finite")
        }
        require(stiffness.isFinite() && stiffness > 0f) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_spring_stiffness_must_positive_finite")
        }
    }

    /**
     * 生成有限动画规格，减少动效时立即完成。
     * @param reduced 是否减少动效。
     * @return 弹簧或立即完成的规格。
     */
    fun <T> spec(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = dampingRatio, stiffness = stiffness)
}

/**
 * 三次贝塞尔控制点，横坐标限制在零到一之间。
 *
 * @throws IllegalArgumentException 控制点非有限或横坐标越界时抛出。
 */
@Immutable
data class DuskBezierToken(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    init {
        require(listOf(x1, y1, x2, y2).all { it.isFinite() } && x1 in 0f..1f && x2 in 0f..1f) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_bezier_control_points_are_invalid")
        }
    }
    /** 由结构控制点生成可执行曲线。 */
    val easing: Easing = CubicBezierEasing(x1, y1, x2, y2)
}

/**
 * 完整动效集合，依次接收四类弹簧、三档时长和两条曲线。
 *
 * @throws IllegalArgumentException 时长为负数时抛出。
 */
@Immutable
data class DuskMotionTokens(
    val press: DuskSpringToken = DuskSpringToken(0.68f, 650f),
    val travel: DuskSpringToken = DuskSpringToken(0.82f, 450f),
    val grow: DuskSpringToken = DuskSpringToken(0.85f, 380f),
    val settle: DuskSpringToken = DuskSpringToken(1f, 700f),
    val shortMillis: Int = DuskMotion.SHORT,
    val mediumMillis: Int = DuskMotion.MEDIUM,
    val longMillis: Int = DuskMotion.LONG,
    val standard: DuskBezierToken = DuskBezierToken(0.4f, 0f, 0.2f, 1f),
    val emphasized: DuskBezierToken = DuskBezierToken(0.2f, 0f, 0f, 1f),
) {
    init {
        require(listOf(shortMillis, mediumMillis, longMillis).all { it >= 0 }) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_motion_durations_must_not_negative")
        }
    }
    companion object {
        /** 既有弹簧和曲线的唯一结构来源。 */
        val Default = DuskMotionTokens()
    }
}

