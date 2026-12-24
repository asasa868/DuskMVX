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
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1200dp-normal-port-mdpi")
class UiStudioInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>(
        ComposeUiTestConfig(inputMode = InputMode.Keyboard),
    )
    @Test fun plainTabAndEnterActivateFocusedPublicControls() = keyboard(false)
    @Test fun glassTabAndEnterActivateFocusedPublicControls() = keyboard(true)
    private fun keyboard(glass: Boolean) {
        var first = 0; var second = 0; val requester = FocusRequester()
        compose.setContent { UiStudioTheme(StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = glass), Modifier.size(390.dp, 760.dp)) {
            Column {
                DuskButton("First", { first++ }, Modifier.focusRequester(requester))
                DuskButton("Second", { second++ })
            }
        } }
        compose.runOnIdle { requester.requestFocus() }; compose.waitForIdle()
        compose.onNodeWithText("First").assertIsFocused().assertHeightIsAtLeast(48.dp).performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, first)
        compose.onNodeWithText("First").performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithText("Second").assertIsFocused().assertHeightIsAtLeast(48.dp).performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, second)
    }
    @Test fun validationCanFailThenRecoverAndTabsKeepSelectionAndSemantics() {
        val state = StudioFixtureState()
        compose.setContent { UiStudioFixture(state = state) }
        compose.onNodeWithTag("studio-input").performTextClearance()
        compose.onNodeWithTag("studio-apply").performScrollTo().performClick()
        compose.onNodeWithText("Name is required").assertExists()
        compose.onNodeWithTag("studio-input").performScrollTo().performTextInput("Repaired")
        compose.onNodeWithTag("studio-apply").performScrollTo().performClick()
        compose.onNodeWithText("Name is required").assertDoesNotExist()
        compose.onNodeWithText("Style").performScrollTo().performClick().assertIsSelected()
        assertEquals(1, state.selected)
        compose.onNodeWithTag("studio-switch").performScrollTo().assertIsOff().assertHeightIsAtLeast(48.dp).performClick().assertIsOn()
        compose.onNodeWithTag("studio-checkbox").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Preview scale").performSemanticsAction(SemanticsActions.SetProgress) { action -> assertTrue(action(2f)) }
        assertEquals(1f, state.slider, 0.001f)
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun largeTextKeepsEveryControlAndNoTextOverflowInBothGlassModes() {
        var scale by mutableFloatStateOf(1.6f); var glass by mutableStateOf(false)
        compose.setContent { UiStudioFixture(config = DuskThemePreviewConfig(fontScale = scale, rtl = true, glassEnabled = glass)) }
        for (value in listOf(1.6f, 2f)) for (enabled in listOf(false, true)) {
            compose.runOnIdle { scale = value; glass = enabled }
            for (text in listOf("Tokens", "Style", "Live preview", "Show labels", "Apply")) {
                val node = compose.onNodeWithText(text)
                node.performScrollTo().assertHeightIsAtLeast(48.dp)
                val results = mutableListOf<TextLayoutResult>()
                compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(results)) }
                assertTrue(results.isNotEmpty())
                results.forEach { result ->
                    assertFalse(text, result.multiParagraph.didExceedMaxLines)
                    assertFalse(text, result.didOverflowHeight)
                    // 居中段落保留整行宽度，TextLayoutResult.size 却为字形内在宽度；按实际行字形与约束核对。
                    for (line in 0 until result.lineCount) {
                        val glyphWidth = result.getLineRight(line) - result.getLineLeft(line)
                        assertTrue(text + " scale=" + value + " glyphWidth=" + glyphWidth,
                            glyphWidth <= result.layoutInput.constraints.maxWidth)
                    }
                }
            }
            compose.onNodeWithTag("studio-input").performScrollTo().assertHeightIsAtLeast(48.dp)
            compose.onNodeWithContentDescription("Preview scale").assertExists()
            compose.onNodeWithContentDescription("Export generic JSON").assertHeightIsAtLeast(48.dp)
            compose.onNodeWithContentDescription("Export Tokens Studio").assertHeightIsAtLeast(48.dp)
        }
    }
}

