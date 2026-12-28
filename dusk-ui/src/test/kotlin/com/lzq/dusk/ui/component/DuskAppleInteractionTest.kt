/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 13:05
 * @version 2.10.0
 * @description: 自绘组件交互与适配契约测试
 *
 * 覆盖键盘焦点激活、滑块边界夹取、RTL 1.6x 文本不溢出以及底栏选中禁用语义。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.scaffold.DuskBottomBar
import com.lzq.dusk.ui.component.scaffold.DuskBottomBarItem
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.theme.DuskLightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskAppleInteractionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(
        ComposeUiTestConfig(inputMode = InputMode.Keyboard),
    )

    @Test
    fun buttonCanBeFocusedAndActivatedByKeyboard() {
        var clicks = 0
        val requester = FocusRequester()
        compose.setContent {
            DuskTheme {
                DuskButton(
                    text = "确认",
                    onClick = { clicks++ },
                    modifier = Modifier.focusRequester(requester),
                )
            }
        }
        compose.runOnIdle { requester.requestFocus() }
        compose.waitForIdle()
        compose.onNodeWithText("确认").performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun sliderClampsSemanticsProgressToDeclaredRange() {
        val values = mutableListOf<Float>()
        compose.setContent {
            DuskTheme {
                DuskSlider(
                    value = 100f,
                    onValueChange = { values += it },
                    valueRange = 100f..145f,
                    steps = 8,
                    contentDescription = "阅读字号",
                )
            }
        }
        compose.onNodeWithContentDescription("阅读字号")
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> val _ = setProgress(200f) }
        assertEquals(145f, values.last(), 0.01f)
    }

    @Test
    @Config(qualifiers = "en-rUS-w420dp-h1000dp-normal-port-mdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun sliderThumbFollowsTrackTouchesAndHorizontalKeysInBothDirections() {
        var value by mutableStateOf(0f)
        var direction by mutableStateOf(LayoutDirection.Rtl)
        val requester = FocusRequester()
        compose.setContent {
            DuskTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    DuskSlider(value, { value = it }, Modifier.width(200.dp).background(Color.Magenta).focusRequester(requester),
                        contentDescription = "滑块位置")
                }
            }
        }
        val slider = compose.onNodeWithContentDescription("滑块位置")
        val scheme = DuskLightColorScheme
        val left = 14f
        val right = 186f

        fun assertPosition(expected: Float, center: Float, active: Boolean) {
            assertEquals(expected, compose.runOnIdle { value }, 0.001f)
            slider.assertRangeInfoEquals(ProgressBarRangeInfo(expected, 0f..1f))
            val pixels = slider.captureToImage().toPixelMap()
            val thumbRow = pixels.height / 2 + 8
            val thumbPixels = (0 until pixels.width).filter { pixels[it, thumbRow] == scheme.surface }
            assertTrue("滑块应有可见拇指，方向 $direction，进度 $expected", thumbPixels.isNotEmpty())
            val actualCenter = (thumbPixels.first() + thumbPixels.last() + 1) / 2f
            assertEquals("拇指中心应对齐轨道，方向 $direction，进度 $expected", center, actualCenter, 1f)
            assertEquals(if (active) scheme.primary else scheme.surfaceContainerHighest,
                pixels[pixels.width / 2, pixels.height / 2])
        }

        for (layout in listOf(LayoutDirection.Rtl, LayoutDirection.Ltr)) {
            val rtl = layout == LayoutDirection.Rtl
            val start = if (rtl) right else left
            val end = if (rtl) left else right
            compose.runOnIdle { direction = layout }
            slider.performTouchInput { click(Offset(start, center.y)) }
            assertPosition(0f, start, active = false)
            slider.performTouchInput { click(Offset(end, center.y)) }
            assertPosition(1f, end, active = true)
            slider.performTouchInput { click(Offset(start + (end - start) * 0.25f, center.y)) }
            assertPosition(0.25f, start + (end - start) * 0.25f, active = false)

            compose.runOnIdle { requester.requestFocus() }
            slider.assertIsFocused()
            slider.performKeyInput { pressKey(if (rtl) Key.DirectionLeft else Key.DirectionRight) }
            assertPosition(0.3f, start + (end - start) * 0.3f, active = false)
            slider.performKeyInput { pressKey(if (rtl) Key.DirectionRight else Key.DirectionLeft) }
            assertPosition(0.25f, start + (end - start) * 0.25f, active = false)
        }
    }

    @Test
    fun controlsRemainReadableUnderRtlAndLargeFont() {
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalDensity provides Density(1f, 1.6f),
                ) {
                    Column(Modifier.width(320.dp).padding(16.dp)) {
                        DuskButton("继续阅读", onClick = {})
                        DuskTextField(
                            value = "示例内容",
                            onValueChange = {},
                            label = "阅读标题",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DuskSwitch(checked = true, onCheckedChange = {}, label = "夜间模式")
                        DuskDropdown(
                            options = listOf(
                                DuskDropdownOption("a", "最新"),
                                DuskDropdownOption("b", "热门"),
                            ),
                            selected = "a",
                            onSelect = {},
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DuskSlider(value = 0.5f, onValueChange = {}, contentDescription = "字号")
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("继续阅读").assertHeightIsAtLeast(48.dp)
        compose.onNode(hasSetTextAction()).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("夜间模式").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("字号").assertHeightIsAtLeast(48.dp)
        listOf("继续阅读", "阅读标题", "示例内容", "夜间模式", "最新").forEach(::assertNoTextOverflow)
        compose.onNodeWithText("最新").performClick()
        compose.onNodeWithText("热门").assertExists()
    }

    @Test
    fun bottomBarExposesSelectedAndDisabledSemantics() {
        compose.setContent {
            DuskTheme {
                DuskBottomBar(
                    items = listOf(
                        DuskBottomBarItem("首页", DuskIcons.Search, selected = true, onClick = {}),
                        DuskBottomBarItem(
                            label = "设置",
                            icon = DuskIcons.MoreVert,
                            selected = false,
                            onClick = {},
                            enabled = false,
                        ),
                    ),
                )
            }
        }
        compose.onNodeWithText("首页").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("设置").assertIsNotEnabled()
    }

    private fun assertNoTextOverflow(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                assertTrue("未取得文字排版结果：$text", action(results))
            }
        assertTrue("缺少文字排版结果：$text", results.isNotEmpty())
        results.forEach { result ->
            val detail = "size=${result.size}, paragraph=${result.multiParagraph.width}x${result.multiParagraph.height}, " +
                "constraints=${result.layoutInput.constraints}, lines=${result.lineCount}"
            assertFalse("文字不应超出最大行数：$text；$detail", result.multiParagraph.didExceedMaxLines)
            assertFalse("文字高度不应溢出：$text；$detail", result.didOverflowHeight)
            assertTrue(
                "文字宽度不应超过约束：$text；$detail",
                result.size.width <= result.layoutInput.constraints.maxWidth,
            )
        }
    }
}
