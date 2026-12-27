/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:25
 * @version 2.5.0
 * @description: 七个页面模板测试
 *
 * 验证模板只做骨架：标题/返回/操作回调、四态透传、提交与登录按钮状态、
 * 搜索提交与错误重试，以及关于页信息渲染。
 */
package com.lzq.dusk.ui.page

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPageScaffoldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun listScaffoldRendersTitleBackAndContent() {
        var backs = 0
        compose.setContent {
            DuskTheme {
                DuskListPageScaffold(
                    title = "文章列表",
                    onBack = { backs++ },
                    backContentDescription = "返回",
                ) { Text("列表内容") }
            }
        }

        compose.onNodeWithText("文章列表").assertExists()
        compose.onNodeWithText("列表内容").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun listScaffoldShowsEmptyTextInsteadOfContent() {
        compose.setContent {
            DuskTheme {
                DuskListPageScaffold(
                    title = "文章列表",
                    state = DuskPageState.Empty,
                    emptyText = "暂无文章",
                ) { Text("列表内容") }
            }
        }

        compose.onNodeWithText("暂无文章").assertExists()
        compose.onNodeWithText("列表内容").assertDoesNotExist()
    }

    @Test
    fun detailScaffoldRendersContentAndBottomBar() {
        compose.setContent {
            DuskTheme {
                DuskDetailPageScaffold(
                    title = "详情",
                    bottomBar = { Text("底部操作") },
                ) { Text("正文内容") }
            }
        }

        compose.onNodeWithText("详情").assertExists()
        compose.onNodeWithText("正文内容").assertExists()
        compose.onNodeWithText("底部操作").assertExists()
    }

    @Test
    fun detailKeepsNavigationAndBottomBarVisibleWhileScrollingLargeRtlContent() {
        verifyScrollingPage { back, content ->
            DuskDetailPageScaffold(
                title = "资料",
                onBack = back,
                backContentDescription = "返回",
                actions = { Text("更多") },
                bottomBar = { Text("保存") },
                content = content,
            )
        }
    }

    @Test
    fun formKeepsNavigationAndDisabledSubmitVisibleWhileScrollingLargeRtlContent() {
        var submits = 0
        verifyScrollingPage { back, content ->
            DuskFormPageScaffold(
                title = "资料",
                onBack = back,
                backContentDescription = "返回",
                actions = { Text("更多") },
                submitText = "保存",
                submitEnabled = false,
                onSubmit = { submits++ },
                content = content,
            )
        }
        compose.onNodeWithText("保存").assertIsNotEnabled().performClick()
        assertEquals(0, submits)
    }

    private fun verifyScrollingPage(
        page: @Composable (back: () -> Unit, content: @Composable ColumnScope.() -> Unit) -> Unit,
    ) {
        var backs = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale = 1.6f),
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDuskReducedMotion provides true,
            ) {
                DuskTheme {
                    page({ backs++ }) {
                        repeat(50) { Text("字段$it") }
                    }
                }
            }
        }

        compose.onNodeWithText("字段0").assertIsDisplayed()
        val bottom = compose.onNodeWithText("保存").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("字段49").performScrollTo().assertIsDisplayed()
        assertEquals(bottom, compose.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("资料").assertIsDisplayed()
        val action = compose.onNodeWithText("更多").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val back = compose.onNodeWithContentDescription("返回").assertIsDisplayed()
        assertTrue(action.right <= back.fetchSemanticsNode().boundsInRoot.left)
        back.performClick()
        assertEquals(1, backs)
    }

    @Test
    fun formScaffoldBlocksSubmitWhileSubmitting() {
        var submits = 0
        compose.setContent {
            DuskTheme {
                DuskFormPageScaffold(
                    title = "编辑资料",
                    submitText = "保存",
                    onSubmit = { submits++ },
                    submitting = true,
                ) { Text("表单字段") }
            }
        }

        compose.onNodeWithText("表单字段").assertExists()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        compose.onNodeWithText("保存").performClick()

        assertEquals("提交中不得回调", 0, submits)
    }

    @Test
    fun formScaffoldSubmitsWhenIdle() {
        var submits = 0
        compose.setContent {
            DuskTheme {
                DuskFormPageScaffold(
                    title = "编辑资料",
                    submitText = "保存",
                    onSubmit = { submits++ },
                ) { Text("表单字段") }
            }
        }

        compose.onNodeWithText("保存").performClick()

        assertEquals(1, submits)
    }

    @Test
    fun settingsScaffoldRendersContent() {
        compose.setContent {
            DuskTheme {
                DuskSettingsPageScaffold(title = "设置") { Text("设置项") }
            }
        }

        compose.onNodeWithText("设置").assertExists()
        compose.onNodeWithText("设置项").assertExists()
    }

    @Test
    fun searchScaffoldEmitsQueryAndSearch() {
        val queries = mutableListOf<String>()
        var searches = 0
        compose.setContent {
            DuskTheme {
                DuskSearchPageScaffold(
                    title = "搜索",
                    query = "",
                    onQueryChange = { queries += it },
                    onSearch = { searches++ },
                    placeholder = "输入关键词",
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("dusk")
        compose.onNode(hasSetTextAction()).performImeAction()

        assertEquals("关键词变化必须回传", true, queries.isNotEmpty())
        assertEquals("搜索动作必须回调", 1, searches)
    }

    @Test
    fun searchScaffoldErrorStateUsesRetry() {
        var retries = 0
        compose.setContent {
            DuskTheme {
                DuskSearchPageScaffold(
                    title = "搜索",
                    query = "dusk",
                    onQueryChange = {},
                    onSearch = {},
                    state = DuskPageState.Error(message = "搜索失败"),
                    errorText = "搜索失败",
                    retryText = "重试",
                    retry = { retries++ },
                )
            }
        }

        compose.onNodeWithText("搜索失败").assertExists()
        compose.onNodeWithText("重试").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun loginScaffoldPrimaryAndSecondaryCallbacks() {
        var primaries = 0
        var secondaries = 0
        compose.setContent {
            DuskTheme {
                DuskLoginPageScaffold(
                    title = "欢迎回来",
                    subtitle = "登录后继续阅读",
                    primaryText = "登录",
                    onPrimaryClick = { primaries++ },
                    secondaryText = "游客浏览",
                    onSecondaryClick = { secondaries++ },
                ) { Text("账号输入") }
            }
        }

        compose.onNodeWithText("欢迎回来").assertExists()
        compose.onNodeWithText("账号输入").assertExists()
        compose.onNodeWithText("登录").performClick()
        compose.onNodeWithText("游客浏览").performClick()

        assertEquals(1, primaries)
        assertEquals(1, secondaries)
    }

    @Test
    fun aboutScaffoldRendersVersionAndFooter() {
        compose.setContent {
            DuskTheme {
                DuskAboutPageScaffold(
                    title = "关于",
                    appName = "示例应用",
                    version = "2.5.0",
                    description = "示例描述",
                    footer = { Text("开源许可") },
                ) { Text("用户协议") }
            }
        }

        compose.onNodeWithText("示例应用").assertExists()
        compose.onNodeWithText("2.5.0").assertExists()
        compose.onNodeWithText("用户协议").assertExists()
        compose.onNodeWithText("开源许可").assertExists()
    }
}
