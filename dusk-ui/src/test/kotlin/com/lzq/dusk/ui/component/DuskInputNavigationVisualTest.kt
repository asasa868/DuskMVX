/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:00
 * @version 2.9.0
 * @description: 输入与导航视觉改造边界测试
 *
 * 覆盖空标签、越界选中、减少动效环境下的旧 Tab 交互，避免视觉容器改造破坏公开语义。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import com.lzq.dusk.ui.component.input.DuskTextField
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskInputNavigationVisualTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun inputKeepsParentWeightAndEditableSemanticsWithSupportingText() {
        var value = ""
        compose.setContent {
            DuskTheme {
                Row(Modifier.width(320.dp)) {
                    DuskTextField("", { value = it }, Modifier.weight(1f).testTag("weighted-input"), supportingText = "Hint")
                    DuskTextField("", {}, Modifier.weight(1f).testTag("second-input"))
                }
            }
        }
        compose.onNodeWithTag("weighted-input").assertWidthIsEqualTo(160.dp).performTextInput("hello")
        compose.onNodeWithTag("second-input").assertWidthIsEqualTo(160.dp)
        compose.onNodeWithText("Hint").assertExists()
        assertEquals("hello", value)
    }

    @Test
    fun emptyTabsKeepAnAccessibleRoot() {
        compose.setContent {
            DuskTheme {
                DuskTabRow(tabs = emptyList(), selectedIndex = 3, onSelect = {}, modifier = Modifier.testTag("empty-tab-row"))
            }
        }

        compose.onNodeWithTag("empty-tab-row").assertExists().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun outOfRangeSelectionUsesTheNearestTabAndKeepsCallback() {
        var selected = -1
        compose.setContent {
            DuskTheme {
                DuskTabRow(
                    tabs = listOf("首页", "设置"),
                    selectedIndex = 9,
                    onSelect = { selected = it },
                )
            }
        }

        compose.onNodeWithText("设置").assertExists().performClick()

        assertEquals(1, selected)
    }

    @Test
    fun reducedMotionPreservesTabInteraction() {
        var selected = -1
        compose.setContent {
            CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                DuskTheme {
                    DuskTabRow(
                        tabs = listOf("推荐", "消息"),
                        selectedIndex = 0,
                        onSelect = { selected = it },
                    )
                }
            }
        }

        compose.onNodeWithText("消息").performClick()

        assertEquals(1, selected)
    }
}
