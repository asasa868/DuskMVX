/**
 * @projectName io.github.asasa868.duskmvx.fixture.uicore
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uicore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.*
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.input.*
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1400dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiCoreScopeAccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun trueNestedGlassOffAndOnRestoreOuterPixels() {
        compose.setContent { DuskTheme(false) { Column(Modifier.background(Color.Red)) {
            DuskGlassTheme(true) {
                Tile("outer")
                DuskGlassTheme(false) { Tile("inner-off") }
                Tile("restored")
            }
            DuskGlassTheme(false) { DuskGlassTheme(true) { Tile("inner-on") } }
            Tile("sibling")
        } } }
        fun pixel(tag: String): Color { val p = compose.onNodeWithTag(tag).captureToImage().toPixelMap(); return p[p.width / 2, p.height / 2] }
        val outer = pixel("outer"); val plain = pixel("inner-off")
        assertTrue("真正内层关闭必须恢复不透明表面", plain.green > outer.green + 0.02f)
        assertEquals(outer, pixel("restored")); assertEquals(outer, pixel("inner-on")); assertEquals(plain, pixel("sibling"))
    }
    @Test fun sameAllControlsRemainAccessibleAtBothLargeScalesWithoutOmission() {
        var scale by mutableFloatStateOf(1.6f)
        compose.setContent { DuskGlassTheme { DuskTheme(false) {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale), LocalLayoutDirection provides LayoutDirection.Rtl, LocalDuskReducedMotion provides true) {
                Column(Modifier.width(390.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    DuskButton("Apply", {})
                    DuskTextField("Value", {}, label = "Name", modifier = Modifier.testTag("large-input"))
                    DuskSwitch(true, {}, label = "Motion")
                    DuskCheckbox(true, {}, label = "Details")
                    DuskSlider(0.5f, {}, contentDescription = "Scale")
                    DuskTabRow(listOf("One", "Two"), 0, {})
                }
            }
        } } }
        for (value in listOf(1.6f, 2f)) {
            compose.runOnIdle { scale = value }
            for (text in listOf("Apply", "Motion", "Details", "One", "Two")) {
                compose.onNodeWithText(text).performScrollTo().assertHeightIsAtLeast(48.dp)
                val results = mutableListOf<TextLayoutResult>()
                compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(results)) }
                assertTrue(results.isNotEmpty())
                results.forEach { result ->
                    assertFalse(result.didOverflowHeight); assertFalse(result.multiParagraph.didExceedMaxLines)
                    for (line in 0 until result.lineCount) assertTrue(result.getLineRight(line) - result.getLineLeft(line) <= result.layoutInput.constraints.maxWidth)
                }
            }
            compose.onNodeWithTag("large-input").performScrollTo().assertHeightIsAtLeast(48.dp)
            compose.onNodeWithContentDescription("Scale").assertExists()
        }
    }
    @Composable private fun Tile(tag: String) { DuskCard(Modifier.testTag(tag)) { Box(Modifier.size(80.dp, 40.dp)) } }
}

