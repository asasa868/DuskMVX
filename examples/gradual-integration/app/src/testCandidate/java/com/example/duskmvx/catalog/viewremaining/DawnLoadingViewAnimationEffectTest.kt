package com.example.duskmvx.catalog.viewremaining

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.lzq.dawn.R
import com.lzq.dawn.view.DawnLoadingView
import com.lzq.dawn.view.ShapeLoadingView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * 离树未编译草案；不得据此登记 covered 或替换已冻结证据。
 *
 * 保留旧版八条精确 keyframe 端点断言，同时以 paused 父 AnimatorSet 的
 * 0/250/500ms 有限 seek 核对真实目标 View 的数值；不推进 Looper 时钟。
 * end() 只强制完成本次指定段，由生产 onAnimationEnd 进入相反方向，
 * 两次独立 end() 观察一轮有限循环；自然经过 500ms 的调度效果仍需另证。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@LooperMode(LooperMode.Mode.PAUSED)
class DawnLoadingViewAnimationEffectTest {
    private lateinit var view: DawnLoadingView
    private lateinit var shape: ShapeLoadingView
    private lateinit var indication: ImageView

    private fun field(name: String): Any? =
        DawnLoadingView::class.java.getDeclaredField(name).apply { isAccessible = true }.get(view)

    private fun shapeIsLoading(): Boolean =
        ShapeLoadingView::class.java.getDeclaredField("mIsLoading")
            .apply { isAccessible = true }.getBoolean(shape)

    private fun properties(set: AnimatorSet, expected: Set<String>): Map<String, ObjectAnimator> {
        val children = set.childAnimations
        assertEquals(expected.size, children.size)
        assertTrue(children.all { it is ObjectAnimator })
        val result = children.map { it as ObjectAnimator }
            .associateBy { requireNotNull(it.propertyName) }
        assertEquals(expected.size, result.size)
        assertEquals(expected, result.keys)
        return result
    }

    /**
     * SDK 33 AOSP 实际字段的只读检查，非不存在的 getFloatValues()。
     * 字段、类型、两帧、0/1 fraction、显式 Float 任一不符即失败；不捕获或回退。
     * 只用于此 pinned SDK 33 JVM 测试；不是公开 Android API。
     */
    private fun floatValues(holder: PropertyValuesHolder): FloatArray {
        val framesObject = PropertyValuesHolder::class.java.getDeclaredField("mKeyframes")
            .apply { isAccessible = true }.get(holder)
        val setClass = Class.forName("android.animation.KeyframeSet")
        assertTrue(setClass.isInstance(framesObject))
        val frames = setClass.getDeclaredField("mKeyframes")
            .apply { isAccessible = true }.get(framesObject) as List<*>
        assertEquals(2, frames.size)
        assertTrue(frames.all { it is Keyframe })
        val typed = frames.map { it as Keyframe }
        assertEquals(0f, typed[0].fraction, 0f)
        assertEquals(1f, typed[1].fraction, 0f)
        assertTrue(typed.all { it.hasValue() && it.value is Float })
        return typed.map { it.value as Float }.toFloatArray()
    }

    private fun assertTimeline(set: AnimatorSet, animators: Map<String, ObjectAnimator>) {
        assertEquals(500L, set.duration)
        assertEquals(500L, set.totalDuration)
        assertEquals(0L, set.startDelay)
        for (animator in animators.values) {
            assertEquals(500L, animator.duration)
            assertEquals(0L, animator.startDelay)
            assertEquals(0, animator.repeatCount)
            assertEquals(ValueAnimator.RESTART, animator.repeatMode)
            assertSame(set.interpolator, animator.interpolator)
            assertEquals(1, animator.values.size)
        }
    }

    private fun assertTargets(animators: Map<String, ObjectAnimator>) {
        assertSame(shape, animators.getValue("translationY").target)
        assertSame(indication, animators.getValue("scaleX").target)
        animators["rotation"]?.let { assertSame(shape, it.target) }
    }

    private fun assertSample(
        set: AnimatorSet,
        animators: Map<String, ObjectAnimator>,
        playTime: Long,
        expected: Map<String, Float>
    ) {
        assertTrue(set.isPaused)
        set.currentPlayTime = playTime
        assertEquals(playTime, set.currentPlayTime)
        for ((property, value) in expected) {
            val actual = when (property) {
                "translationY" -> shape.translationY
                "scaleX" -> indication.scaleX
                "rotation" -> shape.rotation
                else -> throw AssertionError("unexpected sampled property")
            }
            assertEquals(property + " actual target", value, actual, 0.0001f)
            assertEquals(
                property + " animator value", value,
                (animators.getValue(property).animatedValue as Float), 0.0001f
            )
        }
        assertTrue(set.isPaused)
        assertTrue(set.isRunning)
    }

    private class EndCounter : AnimatorListenerAdapter() {
        var ends = 0
        override fun onAnimationEnd(animation: Animator) { ends += 1 }
    }

    @Before
    fun setUp() {
        // Fail if an external environment disabled or rescaled animations.
        assertEquals(1f, ValueAnimator.getDurationScale(), 0f)
        view = DawnLoadingView(ApplicationProvider.getApplicationContext<Context>())
        shape = requireNotNull(view.findViewById<ShapeLoadingView>(R.id.dawn_loading_dialog))
        indication = requireNotNull(view.findViewById<ImageView>(R.id.dawn_iv_indication))
        assertSame(shape, field("mShapeLoadingView"))
        assertSame(indication, field("mIndicationIm"))
        assertFalse(shapeIsLoading())
    }

    @After
    fun tearDown() {
        if (::view.isInitialized) {
            // Production stopLoading sets mStopped before cancelling owned animators.
            // No listener is removed until all sampled effects and chain edges were asserted.
            val stop = DawnLoadingView::class.java.getDeclaredMethod("stopLoading")
            stop.isAccessible = true
            stop.invoke(view)
            assertNull(field("mDownAnimatorSet"))
            assertNull(field("mUpAnimatorSet"))
            assertEquals(true, field("mStopped"))
        }
    }

    @Test
    fun freeFallStartsDownAnimatorWithTranslationAndScale() {
        shape.translationY = -321f
        shape.rotation = 37f
        indication.scaleX = -7f
        assertNull(field("mDownAnimatorSet"))
        assertNull(field("mUpAnimatorSet"))
        view.freeFall()
        val down = field("mDownAnimatorSet") as AnimatorSet?
        assertNotNull(down)
        assertTrue(down!!.isRunning)
        val animators = properties(down, setOf("translationY", "scaleX"))
        assertEquals(setOf("translationY", "scaleX"), animators.keys)
        assertEquals(500L, down.duration)
        assertTrue(down.interpolator is AccelerateInterpolator)
        assertTimeline(down, animators)
        assertTargets(animators)

        val distance = (54f * view.resources.displayMetrics.density + 0.5f).toInt().toFloat()
        assertTrue(distance > 0f)
        val translation = animators.getValue("translationY").values.single().let { floatValues(it) }
        assertEquals(0f, translation.first(), 0f)
        assertTrue(translation.last() != 0f)
        val scale = animators.getValue("scaleX").values.single().let { floatValues(it) }
        assertEquals(0.2f, scale.first(), 0f)
        assertEquals(1f, scale.last(), 0f)
        assertEquals(distance, translation.last(), 0f)

        down.pause()
        assertTrue(down.isPaused)
        assertSample(down, animators, 0L, mapOf("translationY" to 0f, "scaleX" to 0.2f))
        val midpoint = AccelerateInterpolator(1.2f).getInterpolation(0.5f)
        assertSample(down, animators, 250L, mapOf(
            "translationY" to distance * midpoint,
            "scaleX" to 0.2f + 0.8f * midpoint
        ))
        assertSample(down, animators, 500L, mapOf("translationY" to distance, "scaleX" to 1f))
        assertEquals(37f, shape.rotation, 0f)
        assertNull(field("mUpAnimatorSet"))
        assertFalse(shapeIsLoading())

        val downEnds = EndCounter()
        down.addListener(downEnds)
        down.end()
        val up = field("mUpAnimatorSet") as AnimatorSet?
        assertNotNull(up)
        assertTrue(!down.isRunning)
        assertEquals(1, downEnds.ends)
        assertTrue(up!!.isRunning)
        assertFalse(up.isPaused)
        assertTrue(shapeIsLoading())
        val upAnimators = properties(up, setOf("translationY", "rotation", "scaleX"))
        assertTimeline(up, upAnimators)
        assertTargets(upAnimators)
        val upEnds = EndCounter()
        up.addListener(upEnds)
        up.end()
        assertTrue(!up.isRunning)
        assertEquals(1, upEnds.ends)
        assertEquals(1, downEnds.ends)
        assertSame(down, field("mDownAnimatorSet"))
        assertTrue(down.isRunning)
        assertFalse(down.isPaused)
    }

    @Test
    fun upThrowStartsUpAnimatorWithRotationAndScale() {
        shape.translationY = -321f
        shape.rotation = -45f
        indication.scaleX = -7f
        assertNull(field("mUpAnimatorSet"))
        assertNull(field("mDownAnimatorSet"))
        view.upThrow()
        val up = field("mUpAnimatorSet") as AnimatorSet?
        assertNotNull(up)
        assertTrue(up!!.isRunning)
        val animators = properties(up, setOf("translationY", "rotation", "scaleX"))
        assertEquals(setOf("translationY", "rotation", "scaleX"), animators.keys)
        assertEquals(500L, up.duration)
        assertTrue(up.interpolator is DecelerateInterpolator)
        assertTimeline(up, animators)
        assertTargets(animators)

        val distance = (54f * view.resources.displayMetrics.density + 0.5f).toInt().toFloat()
        assertTrue(distance > 0f)
        val rotation = animators.getValue("rotation").values.single().let { floatValues(it) }
        assertEquals(0f, rotation.first(), 0f)
        assertEquals(180f, rotation.last(), 0f)
        val scale = animators.getValue("scaleX").values.single().let { floatValues(it) }
        assertEquals(1f, scale.first(), 0f)
        assertEquals(0.2f, scale.last(), 0f)
        val translation = animators.getValue("translationY").values.single().let { floatValues(it) }
        assertEquals(distance, translation.first(), 0f)
        assertEquals(0f, translation.last(), 0f)

        up.pause()
        assertTrue(up.isPaused)
        assertSample(up, animators, 0L, mapOf(
            "translationY" to distance, "rotation" to 0f, "scaleX" to 1f
        ))
        val midpoint = DecelerateInterpolator(1.2f).getInterpolation(0.5f)
        assertSample(up, animators, 250L, mapOf(
            "translationY" to distance * (1f - midpoint),
            "rotation" to 180f * midpoint,
            "scaleX" to 1f - 0.8f * midpoint
        ))
        assertSample(up, animators, 500L, mapOf(
            "translationY" to 0f, "rotation" to 180f, "scaleX" to 0.2f
        ))
        assertNull(field("mDownAnimatorSet"))
        assertFalse(shapeIsLoading())

        val upEnds = EndCounter()
        up.addListener(upEnds)
        up.end()
        assertTrue(!up.isRunning)
        assertNotNull(field("mDownAnimatorSet"))
        val down = field("mDownAnimatorSet") as AnimatorSet
        assertEquals(1, upEnds.ends)
        assertTrue(down.isRunning)
        assertFalse(down.isPaused)
        assertFalse(shapeIsLoading())
        val downAnimators = properties(down, setOf("translationY", "scaleX"))
        assertTimeline(down, downAnimators)
        assertTargets(downAnimators)
        val downEnds = EndCounter()
        down.addListener(downEnds)
        down.end()
        assertTrue(!down.isRunning)
        assertEquals(1, downEnds.ends)
        assertEquals(1, upEnds.ends)
        assertSame(up, field("mUpAnimatorSet"))
        assertTrue(up.isRunning)
        assertFalse(up.isPaused)
        assertTrue(shapeIsLoading())
    }
}
