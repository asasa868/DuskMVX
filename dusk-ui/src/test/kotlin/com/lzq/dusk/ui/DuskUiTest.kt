/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: UI 制品骨架的纯逻辑单测
 *
 * 只验证令牌与版本标记，不加载 Compose 组合或 Android 运行时。
 */
package com.lzq.dusk.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.util.DuskVersion
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskUiTest {
    @Test
    fun facadeVersionTracksFrameworkVersion() {
        assertEquals(DuskVersion.CURRENT, DuskUi.VERSION)
    }

    @Test
    fun spacingScaleIsStrictlyIncreasing() {
        val scale = listOf(
            DuskSpacing.none,
            DuskSpacing.xs,
            DuskSpacing.sm,
            DuskSpacing.md,
            DuskSpacing.lg,
            DuskSpacing.xl,
            DuskSpacing.xxl,
            DuskSpacing.xxxl,
        )
        assertEquals(0.dp, scale.first())
        scale.zipWithNext().forEach { (smaller, larger) ->
            assertTrue("间距刻度必须递增：$smaller -> $larger", larger > smaller)
        }
    }

    @Test
    fun shapesAndMotionTokensAreComplete() {
        assertTrue(DuskShapes.material.extraSmall is RoundedCornerShape)
        assertTrue(DuskShapes.material.medium is RoundedCornerShape)
        assertTrue(DuskMotion.SHORT < DuskMotion.MEDIUM)
        assertTrue(DuskMotion.MEDIUM < DuskMotion.LONG)
    }
}
