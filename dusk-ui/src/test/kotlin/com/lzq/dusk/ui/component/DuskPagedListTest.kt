/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 18:15
 * @version 2.5.0
 * @description: 分页列表封装测试
 *
 * 验证 UI 层封装确实委托 A 线四态容器：加载中、空结果、失败重试、内容与到底文案
 * 都由 `PageListController` 状态驱动，而不是在 UI 层另写一套状态机。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.ui.component.page.DuskPagedList
import com.lzq.dusk.ui.theme.DuskTheme
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPagedListTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controllers = mutableListOf<PageListController<*>>()

    @After
    fun tearDown() {
        controllers.forEach { it.close() }
        controllers.clear()
    }

    @Test
    fun contentAndEndTextFollowControllerState() {
        val controller = controller(pageSize = 2) { page, _ ->
            if (page == 1) listOf("第一条", "第二条") else listOf("第三条")
        }
        compose.setContent {
            DuskTheme {
                DuskPagedList(
                    controller = controller,
                    emptyText = "暂无数据",
                    endText = "没有更多了",
                    itemContent = { Text(it) },
                )
            }
        }

        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        compose.onNodeWithText("第一条").assertExists()
        compose.onNodeWithText("第三条").assertExists()
        compose.onNodeWithText("没有更多了").assertExists()
    }

    @Test
    fun emptyResultShowsHostText() {
        val controller = controller { _, _ -> emptyList() }
        compose.setContent {
            DuskTheme {
                DuskPagedList(controller = controller, emptyText = "暂无数据", itemContent = { Text(it) })
            }
        }

        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        compose.onNodeWithText("暂无数据").assertExists()
    }

    @Test
    fun firstPageFailureShowsErrorAndRetryRecovers() {
        var fail = true
        val controller = controller { _, _ ->
            if (fail) {
                fail = false
                throw IOException("首屏失败")
            }
            listOf("恢复数据")
        }
        compose.setContent {
            DuskTheme {
                DuskPagedList(
                    controller = controller,
                    errorText = "加载失败",
                    retryText = "重试",
                    itemContent = { Text(it) },
                )
            }
        }

        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()
        compose.onNodeWithText("加载失败").assertExists()

        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("恢复数据").assertExists()
        compose.onNodeWithText("加载失败").assertDoesNotExist()
    }

    @Test
    fun footerRetriesRefreshEvenAfterReachingEnd() {
        val requested = mutableListOf<Int>()
        val controller = controller { page, _ ->
            requested += page
            when (requested.size) {
                1 -> listOf("旧内容")
                2 -> throw IOException("刷新失败")
                else -> listOf("新内容")
            }
        }
        compose.setContent {
            DuskTheme {
                DuskPagedList(
                    controller = controller,
                    retryText = "再试一次",
                    endText = "已到底",
                    itemContent = { Text(it) },
                )
            }
        }
        compose.runOnIdle { controller.refresh() }
        compose.onNodeWithText("已到底").assertExists()
        compose.runOnIdle { controller.refresh() }
        compose.onNodeWithText("旧内容").assertExists()
        compose.onNodeWithText("刷新失败").assertExists()

        compose.onNodeWithText("再试一次").performClick()
        compose.waitForIdle()

        assertEquals(listOf(1, 1, 1), requested)
        compose.onNodeWithText("新内容").assertExists()
        compose.onNodeWithText("旧内容").assertDoesNotExist()
        compose.onNodeWithText("刷新失败").assertDoesNotExist()
        compose.onNodeWithText("已到底").assertExists()
    }

    @Test
    fun loadingStateHidesEmptyTextBeforeFirstLoad() {
        val controller = controller { _, _ -> listOf("数据") }
        compose.setContent {
            DuskTheme {
                DuskPagedList(controller = controller, emptyText = "暂无数据", itemContent = { Text(it) })
            }
        }

        compose.waitForIdle()

        compose.onNodeWithText("暂无数据").assertDoesNotExist()
        assertTrue("首屏加载前控制器不得有数据", controller.state.value.items.isEmpty())
    }

    private fun controller(
        pageSize: Int = 20,
        loader: suspend (page: Int, pageSize: Int) -> List<String>,
    ): PageListController<String> = PageListController(
        pageSize = pageSize,
        dispatchers = InlineDispatchers,
        loader = loader,
    ).also { controllers += it }

    /** 组合测试里分页协程就地执行，把线程调度从断言里排除。 */
    private object InlineDispatchers : DuskDispatchers {
        private val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined

        override val main: CoroutineDispatcher get() = dispatcher

        override val mainImmediate: CoroutineDispatcher get() = dispatcher

        override val io: CoroutineDispatcher get() = dispatcher

        override val default: CoroutineDispatcher get() = dispatcher
    }
}
