/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 主题优先级矩阵与玻璃渲染约束测试
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.theme

import android.app.Application
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.ui.token.*
import java.util.Locale
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskSkinResolverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Locale.setDefault(originalLocale)
    }

    @Test fun contrastIsSymmetricAndRejectsEitherTranslucentInput() {
        val gray = Color(0xFF808080)
        assertEquals(1f, duskContrast(gray, gray), 0f)
        assertEquals(5.3172f, duskContrast(gray, Color.Black), 0.001f)
        assertEquals(duskContrast(gray, Color.Black), duskContrast(Color.Black, gray), 0f)
        val translucent = gray.copy(alpha = 0.99f)
        assertThrows(IllegalArgumentException::class.java) { duskContrast(translucent, gray) }
        assertThrows(IllegalArgumentException::class.java) { duskContrast(gray, translucent) }
    }

    @Test fun everyContrastAndReducedMotionSourceIsMonotone() {
        for (options in listOf(false, true)) for (system in listOf(false, true)) for (policy in listOf(false, true)) {
            for (explicitReduced in listOf(false, true)) for (systemReduced in listOf(false, true)) {
                val result = resolveDuskTheme(DuskSkins.Neutral, false, DuskThemeOptions(highContrast = options),
                    DuskGlassPolicy(highContrast = policy), system, explicitReduced, systemReduced)
                assertEquals(options || system || policy, result.highContrast)
                assertEquals(explicitReduced || systemReduced, result.reducedMotion)
                if (result.highContrast) assertTrue(result.colors.onSurface == Color.Black || result.colors.onSurface == Color.White)
                assertSame(DuskTokenSet.Default, result.tokens)
            }
        }
    }

    @Test fun skinRejectsTranslucentHighContrastBackgroundsInEitherMode() {
        DuskMVX.initialize(application)
        val fills = mapOf<String, (ColorScheme) -> ColorScheme>(
            "background" to { it.copy(background = it.background.copy(alpha = 0.5f)) },
            "surface" to { it.copy(surface = it.surface.copy(alpha = 0.5f)) },
            "surfaceVariant" to { it.copy(surfaceVariant = it.surfaceVariant.copy(alpha = 0.5f)) },
            "primary" to { it.copy(primary = it.primary.copy(alpha = 0.5f)) },
            "primaryContainer" to { it.copy(primaryContainer = it.primaryContainer.copy(alpha = 0.5f)) },
            "secondaryContainer" to { it.copy(secondaryContainer = it.secondaryContainer.copy(alpha = 0.5f)) },
        )
        for ((role, makeTranslucent) in fills) for (dark in listOf(false, true)) {
            val mode = if (dark) "dark" else "light"
            val failure = assertThrows("$mode 的 $role 应在构造时被拒绝", IllegalArgumentException::class.java) {
                val light = if (dark) DuskLightColorScheme else makeTranslucent(DuskLightColorScheme)
                val darkScheme = if (dark) makeTranslucent(DuskDarkColorScheme) else DuskDarkColorScheme
                DuskSkin("translucent-fill", light, darkScheme)
            }
            assertTrue(failure.message.orEmpty(), failure.message.orEmpty().contains("dusk.color.$role"))
            assertTrue(failure.message.orEmpty(), failure.message.orEmpty().contains(mode))
        }
    }

    @Test fun highContrastCustomSkinSelectsReadableInkAndKeepsLegalTransparency() {
        val translucentOutline = Color.Black.copy(alpha = 0.3f)
        val light = DuskLightColorScheme.copy(background = Color.Black, scrim = Color.Transparent,
            outlineVariant = translucentOutline)
        val dark = DuskDarkColorScheme.copy(background = Color.White, scrim = Color.Transparent,
            outlineVariant = translucentOutline)
        val skin = DuskSkin("transparent-roles", light, dark)

        for (darkMode in listOf(false, true)) {
            val original = if (darkMode) dark else light
            assertSame(original, resolveDuskTheme(skin, darkMode).colors)
            val colors = resolveDuskTheme(skin, darkMode, DuskThemeOptions(highContrast = true)).colors
            assertEquals(original.background, colors.background)
            assertEquals(Color.Transparent, colors.scrim)
            assertEquals(translucentOutline, colors.outlineVariant)
            val pairs = listOf(colors.surface to colors.onSurface, colors.background to colors.onBackground,
                colors.surfaceVariant to colors.onSurfaceVariant, colors.primary to colors.onPrimary,
                colors.primaryContainer to colors.onPrimaryContainer, colors.secondaryContainer to colors.onSecondaryContainer)
            for ((fill, ink) in pairs) {
                assertTrue(ink == Color.Black || ink == Color.White)
                assertEquals(maxOf(duskContrast(fill, Color.Black), duskContrast(fill, Color.White)),
                    duskContrast(fill, ink), 0f)
            }
        }
    }

    @Test fun dynamicSelectionRecordsApplicationAndBrandOverrideRetainsTokens() {
        val skin = DuskSkins.brand("custom", Color.Red)
        val injected = DuskBrandPalette(Color.Green).light
        for (dark in listOf(false, true)) for (requested in listOf(false, true)) for (available in listOf(false, true)) {
            val result = resolveDuskTheme(skin, dark, DuskThemeOptions(dynamicColor = requested), dynamicScheme = if (available) injected else null)
            assertEquals(requested, result.dynamicColorRequested)
            assertEquals(requested && available, result.dynamicColorApplied)
            assertEquals((if (requested && available) injected else if (dark) skin.dark else skin.light).primary, result.colors.primary)
            assertSame(skin.tokens, result.tokens)
        }
        val brand = resolveDuskTheme(skin, false, DuskThemeOptions(dynamicColor = true), dynamicScheme = injected,
            consumeDynamic = false, schemeOverride = DuskBrandPalette(Color.Blue).light)
        assertFalse(brand.dynamicColorRequested)
        assertFalse(brand.dynamicColorApplied)
        assertEquals(DuskBrandPalette(Color.Blue).light.primary, brand.colors.primary)
    }

    @Test fun customGlassUsesRegisteredBaseElevationAndRejectsImpossibleHighlights() {
        val material = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 19.dp)
        val glass = DuskGlassTokens(tinted = material, highlightWhiteAlpha = 0f, highlightBlackAlpha = 0f)
        val colors = resolveDuskGlassColors(DuskGlassMaterial.TINTED, DuskLightColorScheme, false, glass)
        assertEquals(DuskLightColorScheme.surface, colors.fill)
        assertEquals(DuskLightColorScheme.onSurface, colors.content)
        assertEquals(19.dp, colors.elevation)
        assertEquals(1f, resolveDuskGlassColors(DuskGlassMaterial.TINTED, DuskLightColorScheme, true, glass).fill.alpha, 0f)
        DuskMVX.initialize(application)
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskSkin("impossible", DuskLightColorScheme, DuskDarkColorScheme,
                DuskTokenSet(glass = DuskGlassTokens(highlightWhiteAlpha = 1f, highlightBlackAlpha = 1f)))
        }
        assertTrue(error.message.orEmpty().contains("dusk.glass.material."))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun pureValidationMessagesFollowContextLocale() {
        DuskMVX.initialize(application)

        val shape = assertThrows(IllegalArgumentException::class.java) {
            DuskShapeTokens(large = (-1).dp)
        }
        assertEquals("dusk.shape.large must be a non-negative finite dimension", shape.message)

        val motion = assertThrows(IllegalArgumentException::class.java) {
            DuskSpringToken(0f, 1f)
        }
        assertEquals("Spring damping ratio must be positive and finite", motion.message)

        val skin = assertThrows(IllegalArgumentException::class.java) {
            DuskSkin(
                "translucent",
                DuskLightColorScheme.copy(surface = DuskLightColorScheme.surface.copy(alpha = 0.5f)),
                DuskDarkColorScheme,
            )
        }
        assertEquals(
            "dusk.color.surface must be opaque to calculate high contrast: light",
            skin.message,
        )

        val glass = assertThrows(IllegalArgumentException::class.java) {
            DuskSkin(
                "impossible",
                DuskLightColorScheme,
                DuskDarkColorScheme,
                DuskTokenSet(glass = DuskGlassTokens(highlightWhiteAlpha = 1f, highlightBlackAlpha = 1f)),
            )
        }
        assertTrue(
            glass.message.orEmpty().startsWith("dusk.glass.material.") &&
                glass.message.orEmpty().endsWith("cannot satisfy fixed readability constraints"),
        )
    }
}

