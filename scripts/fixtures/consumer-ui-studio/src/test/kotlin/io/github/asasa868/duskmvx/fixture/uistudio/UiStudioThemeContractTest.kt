/**
 * @projectName io.github.asasa868.duskmvx.fixture.uistudio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uistudio

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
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
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1600dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiStudioThemeContractTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun allStructuralCategoriesAffectRealComponentsAndTemplate() {
        var skin by mutableStateOf(StudioSkinFixture.Compact)
        compose.setContent { DuskSkinTheme(skin, false) {
            Column(Modifier.width(390.dp).background(Color.Green)) {
                DuskButton("Action", {}, Modifier.testTag("button"))
                DuskCard(Modifier.testTag("card")) { Box(Modifier.size(20.dp)) }
                DuskTextField("Value", {}, Modifier.testTag("input"))
                DuskSwitch(false, {}, Modifier.testTag("switch"), label = "Switch")
                DuskTabRow(listOf("One", "Two"), 0, {}, Modifier.testTag("tabs"))
                Spacer(Modifier.height(duskThemeTokens().spacing.md).testTag("spacing"))
                Box(Modifier.size(390.dp, 260.dp)) { DuskDetailPageScaffold("Template") { DuskButton("Page", {}, Modifier.testTag("page-button")) } }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        fun height(tag: String) = bounds(tag).let { it.bottom - it.top }
        val firstHeights = listOf("button", "input", "switch", "tabs").associateWith(::height)
        val firstText = compose.onNodeWithText("Action", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val firstInputText = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("input").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(firstInputText)) }
        val firstCard = bounds("card"); val firstPage = bounds("page-button").left
        val firstPixels = compose.onNodeWithTag("button").captureToImage().toPixelMap()
        val firstColor = firstPixels[firstPixels.width / 2, 8]
        val firstCorner = compose.onNodeWithTag("card").captureToImage().toPixelMap()[6, 6]
        assertEquals(10.dp, height("spacing")); compose.onNodeWithTag("button").assertHeightIsAtLeast(48.dp)
        compose.runOnIdle { skin = StudioSkinFixture.Spacious }
        listOf("button", "switch", "tabs").forEach { assertTrue(it, height(it) > firstHeights.getValue(it)) }
        val nextInputText = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("input").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(nextInputText)) }
        assertTrue(nextInputText.single().getBoundingBox(0).height > firstInputText.single().getBoundingBox(0).height)
        compose.onNodeWithTag("input").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("switch").assertHeightIsAtLeast(60.dp)
        val text = compose.onNodeWithText("Action", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(text.bottom - text.top > firstText.bottom - firstText.top)
        assertTrue(bounds("card").right - bounds("card").left > firstCard.right - firstCard.left)
        assertEquals(18.dp, height("spacing")); assertEquals(16.dp, bounds("page-button").left - firstPage)
        val pixels = compose.onNodeWithTag("button").captureToImage().toPixelMap()
        assertNotEquals(firstColor, pixels[pixels.width / 2, 8])
        assertNotEquals(firstCorner, compose.onNodeWithTag("card").captureToImage().toPixelMap()[6, 6])
    }
    @Test fun nestedSkinsLegacyWrappersAndSiblingsRestoreSameTokens() {
        val samples = mutableMapOf<String, Pair<DuskTokenSet, Color>>()
        compose.setContent {
            DuskSkinTheme(StudioSkinFixture.Compact, false) {
                Probe("outer", samples)
                DuskTheme(true) { Probe("legacy", samples) }
                DuskUiTheme(DuskThemeMode.DARK, false) { Probe("ui", samples) }
                DuskBrandTheme(Color.Magenta, false) { Probe("brand", samples) }
                DuskSkinTheme(StudioSkinFixture.Spacious, false) { Probe("inner", samples) }
                Probe("restored", samples)
            }
            DuskTheme(false) { Probe("sibling", samples) }
        }
        compose.waitForIdle()
        listOf("outer", "legacy", "ui", "brand", "restored").forEach { assertSame(StudioSkinFixture.Compact.tokens, samples.getValue(it).first) }
        assertSame(StudioSkinFixture.Spacious.tokens, samples.getValue("inner").first)
        assertSame(DuskTokenSet.Default, samples.getValue("sibling").first)
        assertEquals(StudioSkinFixture.Dark.primary, samples.getValue("legacy").second)
        assertEquals(StudioSkinFixture.Dark.primary, samples.getValue("ui").second)
        assertEquals(DuskBrandPalette(Color.Magenta).light.primary, samples.getValue("brand").second)
    }
    @Test fun motionAndGlassConfigurationAffectPixelsAndReducedMotionSettlesImmediately() {
        val source = MutableInteractionSource(); var reduced by mutableStateOf(false)
        val skin = StudioSkinFixture.Compact
        compose.setContent { CompositionLocalProvider(LocalDuskReducedMotion provides reduced) { DuskSkinTheme(skin, false) {
            Box(Modifier.size(180.dp).background(Color.White).testTag("motion-stage"), contentAlignment = Alignment.Center) {
                Box(Modifier.size(100.dp).duskPressEffect(source).background(Color.Blue))
            }
        } } }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { assertTrue(source.tryEmit(PressInteraction.Press(Offset.Zero))) }
        compose.mainClock.advanceTimeBy(1500)
        val expanded = compose.onNodeWithTag("motion-stage").captureToImage().toPixelMap()
        assertTrue(expanded[38, 90].red < 0.2f)
        compose.runOnIdle { reduced = true }; compose.mainClock.autoAdvance = true; compose.waitForIdle()
        val settled = compose.onNodeWithTag("motion-stage").captureToImage().toPixelMap()
        assertTrue(settled[38, 90].red > 0.9f)
    }
    @Test fun accessibilityCannotBeWeakenedAndGlassNestingIsReal() {
        val policies = mutableMapOf<String, Pair<Boolean, Boolean>>()
        compose.setContent { CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(highContrast = true), LocalDuskReducedMotion provides true) {
            DuskSkinTheme(StudioSkinFixture.Compact, false) {
                DuskGlassTheme(true) {
                    Box(Modifier.background(Color.Green)) { DuskButton("Outer", {}, Modifier.testTag("outer-glass")) }
                    DuskGlassTheme(false) { DuskButton("Inner", {}, Modifier.testTag("inner-plain")) }
                }
                DuskGlassTheme(false) { DuskGlassTheme(true) { DuskButton("Enabled", {}, Modifier.testTag("inner-glass")) } }
                CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(), LocalDuskReducedMotion provides false, LocalDuskGlassPolicy provides DuskGlassPolicy()) {
                    DuskSkinTheme(StudioSkinFixture.Spacious, false) {
                        val value = LocalDuskGlassPolicy.current.highContrast to duskReducedMotion()
                        SideEffect { policies["nested"] = value }
                    }
                }
            }
        } }
        compose.waitForIdle(); assertEquals(true to true, policies.getValue("nested"))
        for (tag in listOf("outer-glass", "inner-plain", "inner-glass")) compose.onNodeWithTag(tag).assertHeightIsAtLeast(48.dp)
        assertTrue(compose.onNodeWithTag("inner-glass").captureToImage().width > 0)
    }
    @Test @Config(sdk = [26]) fun lowApiDynamicRequestFallsBackToCustomSkin() {
        var color = Color.Unspecified
        compose.setContent { CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(dynamicColor = true)) {
            DuskSkinTheme(StudioSkinFixture.Compact, false) { val primary = MaterialTheme.colorScheme.primary; SideEffect { color = primary } }
        } }
        compose.waitForIdle(); assertEquals(StudioSkinFixture.Light.primary, color)
        assertFalse(duskGlassUsesBackdrop(26, true, true, false, DuskGlassPolicy()))
        assertFalse(duskGlassUsesBackdrop(34, false, true, false, DuskGlassPolicy()))
    }
    @Test fun glassDecisionMatrixChecksEveryFallbackIndependently() {
        val enabled = DuskGlassPolicy(effectsEnabled = true)
        assertTrue(duskGlassUsesBackdrop(34, true, true, false, enabled))
        assertFalse(duskGlassUsesBackdrop(26, true, true, false, enabled))
        assertFalse(duskGlassUsesBackdrop(34, false, true, false, enabled))
        assertFalse(duskGlassUsesBackdrop(34, true, false, false, enabled))
        assertFalse(duskGlassUsesBackdrop(34, true, true, true, enabled))
        assertFalse(duskGlassUsesBackdrop(34, true, true, false, enabled.copy(effectsEnabled = false)))
        assertFalse(duskGlassUsesBackdrop(34, true, true, false, enabled.copy(scrolling = true)))
        assertFalse(duskGlassUsesBackdrop(34, true, true, false, enabled.copy(highContrast = true)))
    }
    @Test fun changingCustomGlassBaseChangesActualButtonFill() {
        // 隔离基础填充：关闭高光和边缘，使用不透明材质，避免把叠加绘制误当成基础色。
        fun isolated(source: DuskSkin): DuskSkin {
            val glass = source.tokens.glass
            return DuskSkin(source.id, source.light, source.dark, source.tokens.copy(glass = glass.copy(
                tinted = glass.tinted.copy(lightAlpha = 1f, darkAlpha = 1f),
                highlightWhiteAlpha = 0f, highlightBlackAlpha = 0f, edgeWidth = 0.dp,
            )))
        }
        val compact = isolated(StudioSkinFixture.Compact)
        val spacious = isolated(StudioSkinFixture.Spacious)
        var skin by mutableStateOf(compact)
        var expected = Color.Unspecified
        compose.setContent { UiStudioTheme(skin, com.lzq.dusk.ui.preview.DuskThemePreviewConfig(glassEnabled = true), Modifier.size(390.dp, 300.dp)) {
            val colors = duskThemeGlassColors(DuskGlassMaterial.TINTED)
            SideEffect { expected = colors.fill }
            DuskButton("Glass material", {}, Modifier.testTag("material-button"))
        } }
        fun painted(): Color { val pixels = compose.onNodeWithTag("material-button").captureToImage().toPixelMap(); return pixels[pixels.width / 2, 8] }
        compose.waitForIdle(); val first = painted()
        assertEquals(expected, first)
        compose.runOnIdle { skin = spacious }; compose.waitForIdle()
        val second = painted(); assertEquals(expected, second); assertNotEquals(first, second)
    }
    @Composable private fun Probe(key: String, samples: MutableMap<String, Pair<DuskTokenSet, Color>>) {
        val tokens = duskThemeTokens(); val primary = MaterialTheme.colorScheme.primary
        SideEffect { samples[key] = tokens to primary }
    }
}

