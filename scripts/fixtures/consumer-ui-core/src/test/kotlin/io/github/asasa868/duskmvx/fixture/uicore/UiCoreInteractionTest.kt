/**
 * @projectName io.github.asasa868.duskmvx.fixture.uicore
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具无障碍、触控、焦点与 RTL 大字号交互测试
 *
 * 交互测试使用 Robolectric 默认图形模式以保留真实窗口焦点，覆盖玻璃与普通主题的键盘激活及语义。
 */
package io.github.asasa868.duskmvx.fixture.uicore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.input.DuskCheckbox
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.scaffold.DuskBottomBar
import com.lzq.dusk.ui.component.scaffold.DuskBottomBarItem
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
class UiCoreInteractionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(
        ComposeUiTestConfig(inputMode = InputMode.Keyboard),
    )

    @Test
    fun pageTemplateContentRemainsVisibleAboveBottomBar() {
        compose.setContent {
            DuskTheme {
                Box(Modifier.size(320.dp, 400.dp)) {
                    DuskDetailPageScaffold(
                        title = "Template",
                        bottomBar = {
                            DuskBottomBar(
                                items = listOf(
                                    DuskBottomBarItem(
                                        label = "Home",
                                        icon = DuskIcons.Search,
                                        selected = true,
                                        onClick = {},
                                    ),
                                ),
                            )
                        },
                    ) {
                        DuskListItem(headline = "Body marker")
                    }
                }
            }
        }
        compose.onNodeWithText("Template").assertIsDisplayed()
        compose.onNodeWithText("Body marker").assertIsDisplayed()
        compose.onNodeWithText("Home").assertIsDisplayed()
    }

    @Test
    fun plainButtonAcceptsKeyboardActivation() {
        var clicks = 0
        val requester = FocusRequester()
        compose.setContent {
            DuskTheme {
                DuskButton(
                    text = "Plain focus",
                    onClick = { clicks++ },
                    modifier = Modifier.focusRequester(requester),
                )
            }
        }
        compose.runOnIdle { requester.requestFocus() }
        compose.waitForIdle()
        compose.onNode(hasClickAction() and hasText("Plain focus")).assertIsFocused()
        compose.onNodeWithText("Plain focus").performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, clicks)
    }

    @Test
    fun glassButtonAcceptsKeyboardActivation() {
        var clicks = 0
        val requester = FocusRequester()
        compose.setContent {
            DuskGlassTheme {
                DuskTheme {
                    DuskButton(
                        text = "Glass focus",
                        onClick = { clicks++ },
                        modifier = Modifier.focusRequester(requester),
                    )
                }
            }
        }
        compose.runOnIdle { requester.requestFocus() }
        compose.waitForIdle()
        compose.onNode(hasClickAction() and hasText("Glass focus")).assertIsFocused()
        compose.onNodeWithText("Glass focus").performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, clicks)
    }

    @Test
    fun controlsKeepSemanticsTouchAndRtlLargeText() {
        var clicks = 0
        var switchChecked by mutableStateOf(true)
        var text by mutableStateOf("Quiet")
        val sliderValues = mutableListOf<Float>()
        compose.setContent {
            DuskGlassTheme {
                DuskTheme(darkTheme = true) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Rtl,
                        LocalDensity provides Density(1f, 1.6f),
                    ) {
                        Column(Modifier.width(320.dp).padding(16.dp)) {
                            DuskButton(
                                text = "Continue",
                                onClick = { clicks++ },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DuskTextField(
                                value = text,
                                onValueChange = { text = it },
                                label = "Title",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DuskSwitch(
                                checked = switchChecked,
                                onCheckedChange = { switchChecked = it },
                                label = "Reduce motion",
                            )
                            DuskCheckbox(checked = true, onCheckedChange = {}, label = "Include summary")
                            DuskSlider(
                                value = 0.5f,
                                onValueChange = { sliderValues += it },
                                contentDescription = "Text scale",
                            )
                            DuskTabRow(
                                tabs = listOf("Overview", "Style"),
                                selectedIndex = 0,
                                onSelect = {},
                            )
                            DuskBottomBar(
                                items = listOf(
                                    DuskBottomBarItem("Home", DuskIcons.Search, selected = true, onClick = {}),
                                    DuskBottomBarItem(
                                        label = "Settings",
                                        icon = DuskIcons.MoreVert,
                                        selected = false,
                                        onClick = {},
                                        enabled = false,
                                    ),
                                ),
                            )
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Continue")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, clicks)
        compose.onNode(hasSetTextAction()).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Reduce motion")
            .assertIsOn()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.onNodeWithText("Reduce motion").assertIsOff()
        compose.onNodeWithText("Include summary").assertIsOn().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Text scale")
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                assertTrue("滑块应接受语义进度更新", setProgress(2f))
            }
        assertEquals(1f, sliderValues.last(), 0.01f)
        compose.onNodeWithText("Overview").assertIsSelected()
        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("Settings").assertIsNotEnabled()
        listOf("Continue", "Reduce motion", "Include summary", "Overview", "Home").forEach(::assertNoTextOverflow)
    }

    private fun assertNoTextOverflow(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                assertTrue("未取得文字排版结果：$text", action(results))
            }
        assertTrue("缺少文字排版结果：$text", results.isNotEmpty())
        results.forEach { result ->
            assertFalse("文字不应超出最大行数：$text", result.multiParagraph.didExceedMaxLines)
            assertFalse("文字高度不应溢出：$text", result.didOverflowHeight)
            assertTrue(
                "文字宽度不应超过约束：$text",
                result.size.width <= result.layoutInput.constraints.maxWidth,
            )
        }
    }
}
