/**
 * @projectName com.lzq.dusk.ui.component.feedback
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:50
 * @version 2.9.0
 * @description: 浮层减少动效契约测试
 *
 * 校验所有空间及透明度过渡在减少动效时立即完成，常规模式仍有有限过渡。
 */
package com.lzq.dusk.ui.component.feedback

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.MotionScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskFeedbackMotionTest {
    @Test
    fun reducedMotionCompletesEveryMaterialTransitionWithoutIntermediateFrames() {
        specs(DuskFeedbackMotionScheme(reduced = true)).forEach { spec ->
            val animation = TargetBasedAnimation(spec, Float.VectorConverter, 0f, 1f)

            assertEquals(0L, animation.durationNanos)
            assertEquals(1f, animation.getValueFromNanos(0L), 0f)
        }
    }

    @Test
    fun standardMotionRetainsFiniteTransitionsAndReachesTheirTarget() {
        specs(DuskFeedbackMotionScheme(reduced = false)).forEach { spec ->
            val animation = TargetBasedAnimation(spec, Float.VectorConverter, 0f, 1f)

            assertTrue(animation.durationNanos > 0L)
            assertEquals(1f, animation.getValueFromNanos(animation.durationNanos), 0f)
        }
    }

    private fun specs(scheme: MotionScheme): List<FiniteAnimationSpec<Float>> = listOf(
        scheme.defaultSpatialSpec(), scheme.fastSpatialSpec(), scheme.slowSpatialSpec(),
        scheme.defaultEffectsSpec(), scheme.fastEffectsSpec(), scheme.slowEffectsSpec(),
    )
}
