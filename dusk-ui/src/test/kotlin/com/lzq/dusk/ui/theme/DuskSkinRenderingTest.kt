/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 材质、动效及模板的真实绘制测试
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1000dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskSkinRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun themeGlassColorsAreReusedUntilContrastOrTokensChange() {
        val firstSkin = DuskSkin(
            "glass-cache-a",
            DuskLightColorScheme,
            DuskDarkColorScheme,
            DuskTokenSet(
                glass = DuskGlassTokens.Default.copy(
                    tinted = DuskGlassTokens.Default.tinted.copy(elevation = 7.dp),
                ),
            ),
        )
        val nextSkin = DuskSkin(
            "glass-cache-b",
            DuskLightColorScheme,
            DuskDarkColorScheme,
            DuskTokenSet(
                glass = DuskGlassTokens.Default.copy(
                    tinted = DuskGlassTokens.Default.tinted.copy(elevation = 13.dp),
                ),
            ),
        )
        var revision by mutableStateOf(0)
        var high by mutableStateOf(false)
        var skin by mutableStateOf(firstSkin)
        val samples = mutableListOf<DuskGlassColors>()
        compose.setContent {
            CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(highContrast = high)) {
                DuskSkinTheme(skin, false) {
                    val colors = duskThemeGlassColors(DuskGlassMaterial.TINTED)
                    SideEffect { samples += colors }
                    Box(Modifier.size((100 + revision).dp))
                }
            }
        }
        compose.waitForIdle()
        val initial = samples.last()

        val beforeRecompose = samples.size
        compose.runOnIdle { revision++ }
        compose.waitForIdle()
        assertTrue("主题输入未变时也必须完成重组验证", samples.size > beforeRecompose)
        assertSame("主题输入未变时必须复用已解析玻璃颜色", initial, samples.last())

        compose.runOnIdle { high = true }
        compose.waitForIdle()
        val highContrast = samples.last()
        assertNotSame("高对比策略变化后必须重新解析", initial, highContrast)
        assertEquals(
            resolveDuskGlassColors(DuskGlassMaterial.TINTED, firstSkin.light, true, firstSkin.tokens.glass),
            highContrast,
        )

        compose.runOnIdle { skin = nextSkin }
        compose.waitForIdle()
        val custom = samples.last()
        assertNotSame("令牌变化后必须重新解析", highContrast, custom)
        assertEquals(
            resolveDuskGlassColors(DuskGlassMaterial.TINTED, nextSkin.light, true, nextSkin.tokens.glass),
            custom,
        )
    }

    @Test fun customGlassUsesSameResolvedInkInButtonAndHostDrawing() {
        val tokens = DuskTokenSet(glass = DuskGlassTokens(
            tinted = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 17.dp),
            highlightWhiteAlpha = 0f, highlightBlackAlpha = 0f, rimLightAlpha = 0f, shadeLightAlpha = 0f,
        ))
        val skin = DuskSkin("glass-custom", DuskLightColorScheme, DuskDarkColorScheme, tokens)
        var colors: DuskGlassColors? = null
        compose.setContent {
            DuskSkinTheme(skin, false) {
                val resolved = duskThemeGlassColors(DuskGlassMaterial.TINTED)
                SideEffect { colors = resolved }
                Column {
                    DuskGlassTheme { DuskButton("Readable", {}, Modifier.testTag("glass-button")) }
                    Box(Modifier.size(100.dp).duskGlass(DuskGlassMaterial.TINTED).testTag("manual-glass"))
                }
            }
        }
        compose.waitForIdle()
        assertEquals(resolveDuskGlassColors(DuskGlassMaterial.TINTED, skin.light, false, tokens.glass), colors)
        val manual = compose.onNodeWithTag("manual-glass").captureToImage().toPixelMap()
        assertEquals(Color.White, manual[50, 50])
        val button = compose.onNodeWithTag("glass-button").captureToImage().toPixelMap()
        var darkPixels = 0
        for (y in button.height / 4 until button.height * 3 / 4) for (x in button.width / 4 until button.width * 3 / 4) {
            val pixel = button[x, y]
            if (pixel.red < 0.3f && pixel.green < 0.3f && pixel.blue < 0.3f) darkPixels++
        }
        assertTrue("自定义白色玻璃上的按钮文字必须保持深色，实际深色像素 $darkPixels", darkPixels > 15)
    }

    @Test fun customPressScaleAndSpringAffectPixelsAndReducedMotionStopsThem() {
        val source = MutableInteractionSource()
        var reduced by mutableStateOf(false)
        var resolvedReduced = false
        val skin = DuskSkin("motion-custom", DuskLightColorScheme, DuskDarkColorScheme,
            DuskTokenSet(motion = DuskMotionTokens(press = DuskSpringToken(1f, 1200f)), glass = DuskGlassTokens(pressScale = 1.4f)))
        compose.setContent {
            CompositionLocalProvider(LocalDuskReducedMotion provides reduced) {
                DuskSkinTheme(skin, false) {
                    val currentReduced = duskReducedMotion()
                    SideEffect { resolvedReduced = currentReduced }
                    Box(Modifier.size(180.dp).background(Color.White).testTag("motion-stage"), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(100.dp).duskPressEffect(source).background(Color.Blue))
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { assertTrue(source.tryEmit(PressInteraction.Press(Offset.Zero))) }
        compose.mainClock.advanceTimeBy(1500)
        val pressed = compose.onNodeWithTag("motion-stage").captureToImage().toPixelMap()
        assertTrue("皮肤的膨胀比例必须真实影响绘制", pressed[25, 90].blue > 0.9f && pressed[25, 90].red < 0.1f)
        compose.runOnIdle { reduced = true }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue("减少动效必须传递至真实组件子树", resolvedReduced)
        val still = compose.onNodeWithTag("motion-stage").captureToImage().toPixelMap()
        assertTrue("减少动效必须立即恢复静态边界", still[25, 90].red > 0.9f)
    }

    @Test fun pagePaddingTracksSkinAndSmallTouchTokenCannotShrinkButton() {
        var wide by mutableStateOf(false)
        val first = DuskSkin("narrow-page", DuskLightColorScheme, DuskDarkColorScheme,
            DuskTokenSet(density = DuskDensityTokens(touch = 1.dp, page = 4.dp)))
        val second = DuskSkin("wide-page", DuskLightColorScheme, DuskDarkColorScheme,
            DuskTokenSet(density = DuskDensityTokens(page = 40.dp)))
        compose.setContent {
            DuskSkinTheme(if (wide) second else first, false) {
                DuskDetailPageScaffold("Page") {
                    DuskButton("Action", {}, Modifier.testTag("page-button"))
                }
            }
        }
        compose.onNodeWithTag("page-button").assertHeightIsAtLeast(48.dp)
        val before = compose.onNodeWithTag("page-button").getUnclippedBoundsInRoot().left
        compose.runOnIdle { wide = true }
        val after = compose.onNodeWithTag("page-button").getUnclippedBoundsInRoot().left
        assertEquals(36.dp, after - before)
    }
}

