/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:30
 * @version 2.5.0
 * @description: 四态容器渲染与重试行为测试
 *
 * 覆盖四种状态的互斥渲染、文案与重试入口的缺省边界，以及重试动作抛异常时页面不崩溃。
 */
package com.lzq.dusk.compose.page

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPageStateHostTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loadingShowsIndicatorAndHidesOtherStates() {
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Loading,
                emptyText = "暂无数据",
                errorText = "加载失败",
                retryLabel = "重试",
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(DuskPageTags.Loading).assertIsDisplayed()
        compose.onNodeWithText("正文").assertDoesNotExist()
        compose.onNodeWithText("暂无数据").assertDoesNotExist()
        compose.onNodeWithText("加载失败").assertDoesNotExist()
    }

    @Test
    fun emptyShowsHostTextOnly() {
        compose.setContent {
            DuskPageStateHost(state = DuskPageState.Empty, emptyText = "暂无数据") { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(DuskPageTags.Empty).assertIsDisplayed()
        compose.onNodeWithText("暂无数据").assertIsDisplayed()
        compose.onNodeWithText("正文").assertDoesNotExist()
        compose.onNodeWithTag(DuskPageTags.Loading).assertDoesNotExist()
    }

    @Test
    fun contentRendersSlotAndHidesStateViews() {
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Content,
                emptyText = "暂无数据",
                errorText = "加载失败",
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithText("正文").assertIsDisplayed()
        compose.onNodeWithTag(DuskPageTags.Loading).assertDoesNotExist()
        compose.onNodeWithTag(DuskPageTags.Empty).assertDoesNotExist()
        compose.onNodeWithTag(DuskPageTags.Error).assertDoesNotExist()
    }

    @Test
    fun errorInvokesRetryCallback() {
        var retries = 0
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Error(message = "网络异常", retry = { retries++ }),
                errorText = null,
                retryLabel = "重试",
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithText("网络异常").assertIsDisplayed()
        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        assertEquals("点击重试必须回调一次", 1, retries)
    }

    @Test
    fun hostErrorTextOverridesThrowableMessage() {
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Error(message = "HTTP 500", retry = null),
                errorText = "加载失败，请稍后再试",
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithText("加载失败，请稍后再试").assertIsDisplayed()
        compose.onNodeWithText("HTTP 500").assertDoesNotExist()
    }

    @Test
    fun errorWithoutRetryLabelHidesRetryButton() {
        var retries = 0
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Error(message = "网络异常", retry = { retries++ }),
                retryLabel = null,
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithText("重试").assertDoesNotExist()
        assertEquals("未渲染重试入口时不得触发回调", 0, retries)
    }

    @Test
    fun errorWithNullMessageRendersNothingButKeepsContainer() {
        compose.setContent {
            DuskPageStateHost(state = DuskPageState.Error()) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(DuskPageTags.Error).assertExists()
        compose.onNodeWithText("正文").assertDoesNotExist()
    }

    @Test
    fun retryThrowingDoesNotCrashPage() {
        compose.setContent {
            DuskPageStateHost(
                state = DuskPageState.Error(
                    message = "网络异常",
                    retry = { throw IllegalStateException("重试动作内部失败") },
                ),
                retryLabel = "重试",
            ) { Text("正文") }
        }
        compose.waitForIdle()

        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("网络异常").assertIsDisplayed()
        compose.onNodeWithText("正文").assertDoesNotExist()
    }
}
