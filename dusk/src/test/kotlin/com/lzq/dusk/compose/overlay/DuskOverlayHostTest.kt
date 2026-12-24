/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:00
 * @version 2.11.0
 * @description: 浮层宿主交互测试
 *
 * 默认加载遮罩必须阻断底层页面的点击与滚动命中，并在 dismiss 后恢复内容交互；
 * 遮罩同时提供可访问的描述语义。
 */
package com.lzq.dusk.compose.overlay

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.ui.DuskOverlayController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskOverlayHostTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun loadingOverlayBlocksUnderlyingClicksAndRestoresAfterDismiss() {
        val controller = DuskOverlayController()
        var clicks = 0
        compose.setContent {
            DuskOverlayHost(controller = controller) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = { clicks += 1 },
                        modifier = Modifier.testTag(UNDERLYING_BUTTON),
                    ) {
                        Text("底层操作")
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(UNDERLYING_BUTTON).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals("无遮罩时底层按钮必须可点击", 1, clicks)

        controller.showLoading("加载中")
        compose.waitForIdle()

        compose.onNodeWithTag(UNDERLYING_BUTTON).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals("加载遮罩必须拦截底层点击", 1, clicks)
        compose.onNodeWithText("加载中").assertIsDisplayed()
        compose.onNodeWithContentDescription("加载中").assertIsDisplayed()

        controller.dismissLoading()
        compose.waitForIdle()
        compose.onAllNodesWithText("加载中").assertCountEquals(0)

        compose.onNodeWithTag(UNDERLYING_BUTTON).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals("关闭加载遮罩后底层按钮必须恢复点击", 2, clicks)
    }

    @Test
    fun loadingOverlayBlocksUnderlyingScrolls() {
        val controller = DuskOverlayController()
        val listState = LazyListState()
        compose.setContent {
            DuskOverlayHost(controller = controller) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize().testTag(UNDERLYING_LIST)) {
                    items((0 until 100).toList()) { index ->
                        Text("第 $index 项", Modifier.height(48.dp))
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(UNDERLYING_LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue("无遮罩时底层列表必须可以滚动", listState.firstVisibleItemIndex > 0)

        controller.showLoading("加载中")
        compose.waitForIdle()
        val indexBefore = listState.firstVisibleItemIndex
        val offsetBefore = listState.firstVisibleItemScrollOffset

        repeat(3) { compose.onNodeWithTag(UNDERLYING_LIST).performTouchInput { swipeUp() } }
        compose.waitForIdle()

        assertEquals("加载遮罩必须拦截底层滚动", indexBefore, listState.firstVisibleItemIndex)
        assertEquals(offsetBefore, listState.firstVisibleItemScrollOffset)
    }

    private companion object {
        const val UNDERLYING_BUTTON = "underlying-button"
        const val UNDERLYING_LIST = "underlying-list"
    }
}
