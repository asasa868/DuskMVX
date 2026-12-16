/**
 * @projectName com.lzq.dusk.ui.component.feedback
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:50
 * @version 2.9.0
 * @description: 浮层和菜单共用动效适配
 *
 * 继承宿主颜色、形状与字号，仅将浮层过渡接入共享动效和减少动效设置。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.duskReducedMotion

/** 浮层使用共享弹簧，减少动效时所有过渡立即落定。 */
@Composable
internal fun DuskFeedbackMotion(content: @Composable () -> Unit) {
    val reduced = duskReducedMotion()
    val scheme = remember(reduced) { DuskFeedbackMotionScheme(reduced) }
    MaterialTheme(motionScheme = scheme, content = content)
}

/** 将材质组件的空间与透明度过渡映射到同一套动效。 */
internal class DuskFeedbackMotionScheme(private val reduced: Boolean) : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = DuskMotion.grow(reduced)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = DuskMotion.travel(reduced)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = DuskMotion.grow(reduced)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = DuskMotion.settle(reduced)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = DuskMotion.settle(reduced)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = DuskMotion.settle(reduced)
}
