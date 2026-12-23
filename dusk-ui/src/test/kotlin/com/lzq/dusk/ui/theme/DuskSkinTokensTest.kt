/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 14:30"
 * @version 2.11.0
 * @description 皮肤结构与默认令牌契约测试
 *
 * 校验默认单一来源、非法参数拒绝和动效解析。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Test

class DuskSkinTokensTest {
    @Test fun defaultsRetainEveryLegacyTokenAndTypographyRole() {
        val tokens = DuskTokenSet.Default
        assertEquals(listOf(DuskSpacing.none, DuskSpacing.xs, DuskSpacing.sm, DuskSpacing.md, DuskSpacing.lg, DuskSpacing.xl, DuskSpacing.xxl, DuskSpacing.xxxl),
            with(tokens.spacing) { listOf(none, xs, sm, md, lg, xl, xxl, xxxl) })
        assertEquals(listOf(DuskDensity.compact, DuskDensity.regular, DuskDensity.touch, DuskDensity.row, DuskDensity.page, DuskDensity.panel),
            with(tokens.density) { listOf(compact, regular, touch, row, page, panel) })
        val corners = listOf(DuskShapes.extraSmall, DuskShapes.small, DuskShapes.medium, DuskShapes.large, DuskShapes.extraLarge)
        val values = with(tokens.shapes) { listOf(extraSmall, small, medium, large, extraLarge) }
        corners.zip(values).forEach { (shape, value) ->
            assertEquals(value.value, shape.topStart.toPx(Size(100f, 100f), Density(1f)), 0f)
        }
        assertEquals(DuskTypography.material, tokens.typography.material)
        assertEquals(30, tokens.typography.roles.size)
        assertEquals(DuskMotion.SHORT, tokens.motion.shortMillis)
        assertEquals(DuskMotion.MEDIUM, tokens.motion.mediumMillis)
        assertEquals(DuskMotion.LONG, tokens.motion.longMillis)
        for (index in 0..100) assertEquals(FastOutSlowInEasing.transform(index / 100f), tokens.motion.standard.easing.transform(index / 100f), 0.00001f)
        for (scheme in listOf(DuskLightColorScheme, DuskDarkColorScheme)) {
            DuskGlassMaterial.entries.forEach { material ->
                assertEquals(duskGlassColors(material, scheme), resolveDuskGlassColors(material, scheme, false, tokens.glass))
            }
        }
    }

    @Test fun brandsAreDeterministicAndReuseNeutralTokens() {
        val first = DuskSkins.brand("brand-a", Color(0xFF146C63))
        val second = DuskSkins.brand("brand-a", Color(0xFF146C63))
        assertEquals(first.light.primary, second.light.primary)
        assertEquals(first.dark.primary, second.dark.primary)
        assertSame(DuskSkins.Neutral.tokens, first.tokens)
        assertSame(DuskLightColorScheme, DuskSkins.Neutral.light)
    }

    @Test fun invalidIdentifiersDimensionsFontsCurvesAndMissingColorsAreRejected() {
        listOf("", "A", "../escape", "含中文", "a b").forEach { id -> reject { DuskSkin(id, DuskLightColorScheme, DuskDarkColorScheme) } }
        reject { DuskSkin("missing", DuskLightColorScheme.copy(onTertiaryFixed = Color.Unspecified), DuskDarkColorScheme) }
        reject { DuskShapeTokens(large = (-1).dp) }
        reject { DuskSpacingTokens(md = Float.NaN.dp) }
        reject { DuskDensityTokens(page = Float.POSITIVE_INFINITY.dp) }
        reject { DuskTextToken(14.sp, 20.sp, fontWeight = 0) }
        reject { DuskTextToken(androidx.compose.ui.unit.TextUnit.Unspecified, 20.sp) }
        reject { DuskFontToken.Named("", "Family", FontFamily.Serif) }
        reject { DuskFontToken.Named("named", " ", FontFamily.Serif) }
        reject { DuskBezierToken(-0.1f, 0f, 1f, 1f) }
        reject { DuskSpringToken(Float.NaN, 10f) }
        reject { DuskGlassTokens(highlightWhiteAlpha = 1.1f) }
        val first = DuskFontToken.Named("same", "Serif", FontFamily.Serif)
        val second = DuskFontToken.Named("same", "Mono", FontFamily.Monospace)
        reject { DuskTypographyTokens(bodyLarge = DuskTextToken(14.sp, 20.sp, fontFamily = first), bodySmall = DuskTextToken(12.sp, 16.sp, fontFamily = second)) }
    }

    @Test fun reducedMotionOverridesCustomSpringsAndZeroSpacingRemainsValid() {
        val motion = DuskMotionTokens(press = DuskSpringToken(0.1f, 1f))
        val animation = TargetBasedAnimation(motion.press.spec<Float>(true), Float.VectorConverter, 0f, 1f)
        assertEquals(0L, animation.durationNanos)
        assertEquals(1f, animation.getValueFromNanos(0), 0f)
        assertEquals(0.dp, DuskSpacingTokens(md = 0.dp).md)
    }

    private fun reject(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java, block)
    }
}
