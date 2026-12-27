/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 14:30"
 * @version 2.11.0
 * @description 皮肤作用域与实际组件换肤测试
 *
 * 通过真实布局和绘制验证颜色、排版、尺寸、圆角及嵌套恢复。
 */
package com.lzq.dusk.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1200dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskSkinScopeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun directOptionsWithoutThemeUpdateGlassAndRestoreSiblingDefaults() {
        var high by mutableStateOf(false)
        val policy = DuskGlassPolicy(effectsEnabled = true, scrolling = true)
        val samples = mutableMapOf<String, Pair<DuskGlassPolicy, DuskGlassColors>>()
        compose.setContent {
            MaterialTheme(colorScheme = DuskDarkColorScheme) {
                CompositionLocalProvider(LocalDuskGlassPolicy provides policy) {
                    CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(highContrast = high)) {
                        GlassProbe("host", samples)
                        CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions()) {
                            GlassProbe("override", samples)
                        }
                    }
                    GlassProbe("sibling", samples)
                }
            }
        }
        val normal = policy to duskGlassColors(DuskGlassMaterial.CLEAR, DuskDarkColorScheme)
        val opaque = policy.copy(highContrast = true) to duskGlassColors(DuskGlassMaterial.CLEAR, DuskDarkColorScheme, true)
        for (enabled in listOf(false, true, false)) {
            compose.runOnIdle { high = enabled }
            compose.runOnIdle {
                assertEquals(if (enabled) opaque else normal, samples.getValue("host"))
                assertEquals(normal, samples.getValue("override"))
                assertEquals(normal, samples.getValue("sibling"))
            }
        }
    }

    @Test fun resolvedContrastSurvivesNestedPolicyAndOptionsOverridesWithCustomGlass() {
        val glass = DuskGlassTokens(clear = DuskGlassTokens.Default.clear.copy(elevation = 13.dp))
        val inner = DuskSkin("inner", DuskLightColorScheme, DuskDarkColorScheme, DuskTokenSet(glass = glass))
        val policy = DuskGlassPolicy(effectsEnabled = true)
        val samples = mutableMapOf<String, Pair<DuskGlassPolicy, DuskGlassColors>>()
        compose.setContent {
            CompositionLocalProvider(
                LocalDuskThemeOptions provides DuskThemeOptions(highContrast = true),
                LocalDuskReducedMotion provides true,
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(1f, 2f),
            ) {
                DuskGlassTheme {
                    DuskTheme(false) {
                        CompositionLocalProvider(
                            LocalDuskGlassPolicy provides policy,
                            LocalDuskThemeOptions provides DuskThemeOptions(),
                        ) {
                            GlassProbe("outer", samples)
                            DuskSkinTheme(inner, true) {
                                GlassProbe("inner", samples)
                                assertTrue(LocalDuskGlassThemeEnabled.current)
                                assertTrue(duskReducedMotion())
                                assertEquals(LayoutDirection.Rtl, LocalLayoutDirection.current)
                                assertEquals(2f, LocalDensity.current.fontScale, 0f)
                            }
                            GlassProbe("restored", samples)
                        }
                    }
                }
            }
            DuskTheme(false) { GlassProbe("neutral", samples) }
        }
        compose.waitForIdle()
        val strict = policy.copy(highContrast = true)
        val light = DuskLightColorScheme.copy(onSurface = Color.Black)
        val dark = DuskDarkColorScheme.copy(onSurface = Color.White)
        assertEquals(strict to duskGlassColors(DuskGlassMaterial.CLEAR, light, true), samples.getValue("outer"))
        assertEquals(strict to duskGlassColors(DuskGlassMaterial.CLEAR, dark, true).copy(elevation = 13.dp), samples.getValue("inner"))
        assertEquals(samples.getValue("outer"), samples.getValue("restored"))
        assertEquals(DuskGlassPolicy() to duskGlassColors(DuskGlassMaterial.CLEAR, DuskLightColorScheme), samples.getValue("neutral"))
    }

    @Composable private fun GlassProbe(key: String, samples: MutableMap<String, Pair<DuskGlassPolicy, DuskGlassColors>>) {
        val policy = duskThemeGlassPolicy()
        val colors = duskThemeGlassColors(DuskGlassMaterial.CLEAR)
        SideEffect { samples[key] = policy to colors }
    }

    @Test fun skinChangesRealButtonCardInputSwitchAndTabLayouts() {
        var alternate by mutableStateOf(false)
        val compact = skin("compact", 0, 48, Color.Blue)
        val spacious = skin("spacious", 30, 80, Color.Red)
        compose.setContent {
            DuskSkinTheme(if (alternate) spacious else compact, darkTheme = false) {
                Column(Modifier.width(400.dp).background(Color.Green)) {
                    DuskButton("Action", {}, Modifier.testTag("button"))
                    DuskCard(Modifier.testTag("card")) { Box(Modifier.size(20.dp).testTag("card-child")) }
                    DuskTextField("value", {}, modifier = Modifier.testTag("input"))
                    DuskSwitch(true, {}, Modifier.testTag("switch"), label = "Switch")
                    DuskTabRow(listOf("One", "Two"), 0, {}, Modifier.testTag("tabs"))
                }
            }
        }
        val firstButton = compose.onNodeWithTag("button").getUnclippedBoundsInRoot()
        val firstCard = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val firstInput = compose.onNodeWithTag("input").getUnclippedBoundsInRoot()
        val firstCorner = compose.onNodeWithTag("card").captureToImage().toPixelMap()[1, 1]
        compose.runOnIdle { alternate = true }
        compose.onNodeWithTag("button").assertHeightIsAtLeast(80.dp)
        compose.onNodeWithTag("switch").assertHeightIsAtLeast(80.dp)
        compose.onNodeWithTag("tabs").assertHeightIsAtLeast(80.dp)
        assertTrue(with(compose.onNodeWithTag("button").getUnclippedBoundsInRoot()) { bottom - top } > firstButton.bottom - firstButton.top)
        assertTrue(with(compose.onNodeWithTag("card").getUnclippedBoundsInRoot()) { right - left } > firstCard.right - firstCard.left)
        assertTrue(with(compose.onNodeWithTag("input").getUnclippedBoundsInRoot()) { bottom - top } > firstInput.bottom - firstInput.top)
        val corner = compose.onNodeWithTag("card").captureToImage().toPixelMap()[1, 1]
        assertTrue("圆角变化应暴露绿色背景，之前 $firstCorner，之后 $corner", corner.red < firstCorner.red - 0.2f && corner.green > 0.9f)
        val pixels = compose.onNodeWithTag("button").captureToImage().toPixelMap()
        assertTrue("按钮必须使用皮肤红色", pixels[pixels.width / 2, 8].red > 0.9f)
    }

    @Test fun legacyWrappersInheritTokensAndNestedSkinsRestoreSiblings() {
        val outer = skin("outer", 4, 60, Color.Blue)
        val inner = skin("inner", 20, 90, Color.Red)
        val samples = mutableMapOf<String, Pair<DuskTokenSet, Color>>()
        compose.setContent {
            DuskSkinTheme(outer, false) {
                Probe("outer", samples)
                DuskTheme(true) { Probe("legacy", samples) }
                DuskBrandTheme(Color.Magenta, false) { Probe("brand", samples) }
                DuskSkinTheme(inner, false) { Probe("inner", samples) }
                Probe("restored", samples)
            }
            DuskTheme(false) { Probe("sibling", samples) }
        }
        compose.waitForIdle()
        listOf("outer", "legacy", "brand", "restored").forEach { assertSame(outer.tokens, samples.getValue(it).first) }
        assertSame(inner.tokens, samples.getValue("inner").first)
        assertSame(DuskTokenSet.Default, samples.getValue("sibling").first)
        assertEquals(outer.dark.primary, samples.getValue("legacy").second)
        assertEquals(DuskBrandPalette(Color.Magenta).light.primary, samples.getValue("brand").second)
        assertEquals(outer.light.primary, samples.getValue("restored").second)
    }

    @Test fun namedFontsAndLargeTextReachRealButtonWithoutClipping() {
        var large by mutableStateOf(false)
        var named by mutableStateOf(false)
        val font = DuskFontToken.Named("mono", "Roboto Mono", FontFamily.Monospace)
        val system = DuskSkin("system-font", DuskLightColorScheme, DuskDarkColorScheme,
            DuskTokenSet(typography = DuskTypographyTokens(labelLarge = DuskTextToken(24.sp, 36.sp))))
        val custom = DuskSkin("named-font", DuskLightColorScheme, DuskDarkColorScheme,
            DuskTokenSet(typography = DuskTypographyTokens(labelLarge = DuskTextToken(24.sp, 36.sp, fontFamily = font))))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, if (large) 2f else 1f), LocalLayoutDirection provides LayoutDirection.Rtl) {
                DuskSkinTheme(if (named) custom else system, false) { DuskButton("Font", {}, Modifier.testTag("font-button")) }
            }
        }
        val first = compose.onNodeWithTag("font-button").getUnclippedBoundsInRoot()
        val firstText = compose.onNodeWithText("Font", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("文字边界与上下内边距必须完整容纳", first.bottom - first.top >= firstText.bottom - firstText.top + 24.dp)
        compose.runOnIdle { named = true }
        val registered = compose.onNodeWithTag("font-button").getUnclippedBoundsInRoot()
        assertNotEquals("登记字体必须改变实际文字度量", first.right - first.left, registered.right - registered.left)
        compose.runOnIdle { large = true }
        val second = compose.onNodeWithTag("font-button").getUnclippedBoundsInRoot()
        assertTrue("系统大字号必须增加真实按钮高度", second.bottom - second.top > first.bottom - first.top)
        val secondText = compose.onNodeWithText("Font", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("大字号文字边界与上下内边距必须完整容纳", second.bottom - second.top >= secondText.bottom - secondText.top + 24.dp)
    }

    @Composable private fun Probe(key: String, samples: MutableMap<String, Pair<DuskTokenSet, Color>>) {
        val tokens = duskThemeTokens()
        val color = MaterialTheme.colorScheme.primary
        SideEffect { samples[key] = tokens to color }
    }

    private fun skin(id: String, corner: Int, touch: Int, color: Color): DuskSkin = DuskSkin(
        id, DuskLightColorScheme.copy(primary = color), DuskDarkColorScheme.copy(primary = color),
        DuskTokenSet(shapes = DuskShapeTokens(large = corner.dp), spacing = DuskSpacingTokens(xl = (corner + 4).dp),
            density = DuskDensityTokens(touch = touch.dp, panel = (corner + 2).dp),
            typography = DuskTypographyTokens(bodyLarge = DuskTextToken((corner + 12).sp, (corner + 16).sp))),
    )
}
