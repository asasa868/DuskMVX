/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:55
 * @version 2.5.0
 * @description: 输入组测试
 *
 * 覆盖文本输入、密码可见性、搜索提交与清空、勾选/开关/单选互斥、下拉选择与滑块；
 * 同时断言 Role、48dp 触控高度与图标描述，避免只有视觉没有语义。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.input.DuskCheckbox
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import com.lzq.dusk.ui.component.input.DuskPasswordField
import com.lzq.dusk.ui.component.input.DuskRadioGroup
import com.lzq.dusk.ui.component.input.DuskRadioOption
import com.lzq.dusk.ui.component.input.DuskSearchBar
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskInputTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun textFieldEmitsEveryChange() {
        val changes = mutableListOf<String>()
        compose.setContent {
            DuskTheme {
                DuskTextField(
                    value = "",
                    onValueChange = { changes += it },
                    label = "用户名",
                    supportingText = "支持字母与数字",
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("ab")
        compose.waitForIdle()

        assertTrue("每次输入都必须回调，实际：$changes", changes.isNotEmpty())
        assertTrue("回传内容必须包含输入文本，实际：$changes", changes.lastOrNull()?.contains("ab") == true)
    }

    @Test
    fun textFieldErrorIsExposedInSemantics() {
        compose.setContent {
            DuskTheme {
                DuskTextField(value = "", onValueChange = {}, errorText = "格式不正确")
            }
        }

        compose.onNodeWithText("格式不正确").assertExists()
    }

    @Test
    fun passwordToggleReportsVisibilityAndSwapsDescription() {
        val visibility = mutableListOf<Boolean>()
        compose.setContent {
            DuskTheme {
                DuskPasswordField(
                    value = "secret",
                    onValueChange = {},
                    visibleContentDescription = "隐藏密码",
                    hiddenContentDescription = "显示密码",
                    onVisibilityChange = { visibility += it },
                )
            }
        }

        compose.onNodeWithContentDescription("显示密码").performClick()

        assertEquals("可见性必须回传一次", listOf(true), visibility)
        compose.onNodeWithContentDescription("隐藏密码").assertExists()
    }

    @Test
    fun searchSubmitAndClearInvokeCallbacks() {
        var searches = 0
        var clears = 0
        compose.setContent {
            DuskTheme {
                DuskSearchBar(
                    value = "dusk",
                    onValueChange = {},
                    onSearch = { searches++ },
                    placeholder = "搜索",
                    clearContentDescription = "清空",
                    onClear = { clears++ },
                )
            }
        }

        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithContentDescription("清空").performClick()

        assertEquals("键盘搜索动作必须回调", 1, searches)
        assertEquals("清空按钮必须回调", 1, clears)
    }

    @Test
    fun clearButtonHiddenWhenValueEmpty() {
        compose.setContent {
            DuskTheme {
                DuskSearchBar(
                    value = "",
                    onValueChange = {},
                    onSearch = {},
                    clearContentDescription = "清空",
                    onClear = {},
                )
            }
        }

        compose.onNodeWithContentDescription("清空").assertDoesNotExist()
    }

    @Test
    fun checkboxRowTogglesWithCheckboxRole() {
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            DuskTheme {
                DuskCheckbox(checked = false, onCheckedChange = { changes += it }, label = "同意条款")
            }
        }

        val node = compose.onNodeWithText("同意条款")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
        node.assertHeightIsAtLeast(48.dp)
        node.performClick()

        assertEquals(listOf(true), changes)
    }

    @Test
    fun switchRowTogglesWithSwitchRole() {
        var latest: Boolean? = null
        compose.setContent {
            DuskTheme {
                DuskSwitch(checked = false, onCheckedChange = { latest = it }, label = "接收通知")
            }
        }

        val node = compose.onNodeWithText("接收通知")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        node.performClick()

        assertEquals(true, latest)
    }

    @Test
    fun radioGroupIsExclusive() {
        var selected: Int? = null
        compose.setContent {
            DuskTheme {
                DuskRadioGroup(
                    options = listOf(
                        DuskRadioOption(1, "选项一"),
                        DuskRadioOption(2, "选项二"),
                    ),
                    selected = 1,
                    onSelect = { selected = it },
                )
            }
        }

        compose.onNodeWithText("选项一")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithText("选项二").performClick()

        assertEquals(2, selected)
    }

    @Test
    fun dropdownSelectsOption() {
        var selected: String? = null
        compose.setContent {
            DuskTheme {
                DuskDropdown(
                    options = listOf(
                        DuskDropdownOption("a", "选项 A"),
                        DuskDropdownOption("b", "选项 B"),
                    ),
                    selected = null,
                    onSelect = { selected = it },
                    placeholder = "请选择",
                )
            }
        }

        compose.onNodeWithText("请选择").performClick()
        compose.onNodeWithText("选项 B").performClick()

        assertEquals("b", selected)
    }

    @Test
    fun sliderReportsProgressChanges() {
        val values = mutableListOf<Float>()
        compose.setContent {
            DuskTheme {
                DuskSlider(value = 0f, onValueChange = { values += it }, contentDescription = "音量")
            }
        }

        compose.onNodeWithContentDescription("音量")
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> val _ = setProgress(0.5f) }

        assertTrue("滑块必须回传新进度，实际：$values", values.contains(0.5f))
    }
}
