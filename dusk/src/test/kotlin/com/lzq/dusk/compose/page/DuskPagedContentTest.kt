/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:40
 * @version 2.5.0
 * @description: 分页桥四态映射与加载更多测试
 *
 * 覆盖首屏加载/空/错误/内容四种映射、错误重试恢复、加载更多失败保留既有数据，
 * 以及真实组合下的渲染结果；映射纯函数单独断言，避免只靠界面猜状态。
 */
package com.lzq.dusk.compose.page

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.state.PageListState
import com.lzq.dusk.core.util.DuskDispatchers
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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
class DuskPagedContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controllers = mutableListOf<PageListController<*>>()

    @After
    fun tearDown() {
        controllers.forEach { it.close() }
        controllers.clear()
    }

    @Test
    fun initialSnapshotMapsToLoading() {
        assertEquals("尚未加载过任何一页时必须保持加载态", DuskPageState.Loading, PageListState<String>().toDuskPageState())
        assertEquals(
            "首屏刷新中同样是加载态",
            DuskPageState.Loading,
            PageListState<String>(isRefreshing = true).toDuskPageState(),
        )
    }

    @Test
    fun loadedEmptyMapsToEmpty() {
        assertEquals(
            "加载完成且没有数据时是空态",
            DuskPageState.Empty,
            PageListState<String>(page = 1).toDuskPageState(),
        )
    }

    @Test
    fun firstPageErrorMapsToErrorWithRetry() {
        val retry: () -> Unit = {}
        val mapping = PageListState<String>(error = IOException("连接超时")).toDuskPageState(retry = retry)

        assertTrue("无数据失败必须映射错误态，实际：$mapping", mapping is DuskPageState.Error)
        assertEquals("文案回退到异常信息", "连接超时", (mapping as DuskPageState.Error).message)
        assertEquals("重试动作必须原样传递", retry, mapping.retry)
    }

    @Test
    fun hostErrorTextWinsOverThrowableMessage() {
        val mapping = PageListState<String>(error = IOException("HTTP 500"))
            .toDuskPageState(errorText = "加载失败，请稍后再试")

        assertEquals("加载失败，请稍后再试", (mapping as DuskPageState.Error).message)
    }

    @Test
    fun itemsWithErrorStayContent() {
        val mapping = PageListState<String>(items = listOf("a"), page = 1, error = IOException("下一页失败"))
            .toDuskPageState()

        assertEquals("已有数据时失败不得清空内容态", DuskPageState.Content, mapping)
    }

    @Test
    fun initialShowsLoadingBeforeFirstRefresh() {
        val controller = controller { _, _ -> listOf("a") }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                emptyText = "暂无数据",
                itemContent = { Text(it) },
            )
        }
        compose.waitForIdle()

        compose.onNodeWithTag(DuskPageTags.Loading).assertIsDisplayed()
        compose.onNodeWithText("暂无数据").assertDoesNotExist()
    }

    @Test
    fun successfulRefreshRendersItems() {
        val controller = controller { _, _ -> listOf("a", "b") }
        compose.setContent {
            DuskPagedContent(controller = controller, itemContent = { Text(it) })
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        compose.onNodeWithText("a").assertIsDisplayed()
        compose.onNodeWithText("b").assertIsDisplayed()
        compose.onNodeWithTag(DuskPageTags.Loading).assertDoesNotExist()
    }

    @Test
    fun emptyResultShowsHostEmptyText() {
        val controller = controller { _, _ -> emptyList() }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                emptyText = "暂无数据",
                itemContent = { Text(it) },
            )
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        compose.onNodeWithText("暂无数据").assertIsDisplayed()
        compose.onNodeWithTag(DuskPageTags.Loading).assertDoesNotExist()
    }

    @Test
    fun firstPageFailureShowsErrorAndRetryRecovers() {
        var failFirstPage = true
        val controller = controller { _, _ ->
            if (failFirstPage) {
                failFirstPage = false
                throw IOException("首屏失败")
            }
            listOf("a")
        }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                errorText = "加载失败",
                retryLabel = "重试",
                itemContent = { Text(it) },
            )
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        compose.onNodeWithText("加载失败").assertIsDisplayed()

        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        assertTrue("重试后必须重新加载出数据，实际：${controller.state.value}", controller.state.value.items.contains("a"))

        compose.onNodeWithText("a").assertIsDisplayed()
        compose.onNodeWithText("加载失败").assertDoesNotExist()
    }

    @Test
    fun reachingEndLoadsNextPageAndShowsEndText() {
        val requested = mutableListOf<Int>()
        val controller = controller(pageSize = 2) { page, _ ->
            requested += page
            if (page == 1) listOf("a", "b") else listOf("c")
        }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                endText = "没有更多了",
                itemContent = { Text(it) },
            )
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        assertEquals("滚动到底部必须自动请求第二页，实际：$requested", listOf(1, 2), requested)
        compose.onNodeWithText("c").assertIsDisplayed()
        compose.onNodeWithText("没有更多了").assertIsDisplayed()
    }

    @Test
    fun loadMoreFailureKeepsItemsAndRetryDoesNotCrash() {
        val requested = mutableListOf<Int>()
        val controller = controller(pageSize = 2) { page, _ ->
            requested += page
            if (page == 1) listOf("a", "b") else throw IOException("第二页失败")
        }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                errorText = "加载失败",
                retryLabel = "重试",
                itemContent = { Text(it) },
            )
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        assertEquals("加载更多失败前必须先请求过第二页，实际：$requested", listOf(1, 2), requested)
        compose.onNodeWithText("a").assertIsDisplayed()
        compose.onNodeWithText("b").assertIsDisplayed()
        compose.onNodeWithText("加载失败").assertIsDisplayed()

        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        assertEquals("重试必须重新请求下一页，实际：$requested", listOf(1, 2, 2), requested)
        compose.onNodeWithText("a").assertIsDisplayed()
        compose.onNodeWithText("加载失败").assertIsDisplayed()
    }

    @Test
    fun footerRetriesRefreshAfterTwoFullPages() {
        val requested = mutableListOf<Int>()
        val controller = controller(pageSize = 2) { page, _ ->
            requested += page
            when (requested.size) {
                1 -> listOf("甲", "乙")
                2 -> listOf("丙", "丁")
                3 -> throw IOException("刷新失败")
                else -> listOf("新首页")
            }
        }
        // 先准备两页数据和刷新错误，避免组合初次布局触发自动翻页。
        controller.refresh()
        controller.loadMore()
        controller.refresh()
        compose.setContent {
            DuskPagedContent(controller = controller, retryLabel = "重试", itemContent = { Text(it) })
        }
        compose.onNodeWithText("丁").assertIsDisplayed()
        compose.onNodeWithText("刷新失败").assertIsDisplayed()

        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()

        assertEquals(listOf(1, 2, 1, 1), requested)
        compose.onNodeWithText("新首页").assertIsDisplayed()
        compose.onNodeWithText("丁").assertDoesNotExist()
        compose.onNodeWithText("重试").assertDoesNotExist()
    }

    @Test
    fun refreshWithExistingItemsKeepsContent() {
        val gate = CompletableDeferred<Unit>()
        var gated = false
        val controller = controller { _, _ ->
            if (gated) gate.await()
            listOf("a")
        }
        compose.setContent {
            DuskPagedContent(
                controller = controller,
                emptyText = "暂无数据",
                itemContent = { Text(it) },
            )
        }
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()
        compose.onNodeWithText("a").assertIsDisplayed()

        gated = true
        compose.runOnIdle { controller.refresh() }
        compose.waitForIdle()

        assertTrue("刷新请求必须处于进行中", controller.state.value.isRefreshing)
        compose.onNodeWithText("a").assertIsDisplayed()
        compose.onNodeWithText("暂无数据").assertDoesNotExist()

        gate.complete(Unit)
        compose.waitForIdle()
    }

    private fun controller(
        pageSize: Int = 20,
        loader: suspend (page: Int, pageSize: Int) -> List<String>,
    ): PageListController<String> = PageListController(
        pageSize = pageSize,
        dispatchers = InlineDispatchers,
        loader = loader,
    ).also { controllers += it }

    /** 组合测试里分页协程就地执行，把线程调度从断言里排除，只验证状态映射。 */
    private object InlineDispatchers : DuskDispatchers {
        private val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined

        override val main: CoroutineDispatcher get() = dispatcher

        override val mainImmediate: CoroutineDispatcher get() = dispatcher

        override val io: CoroutineDispatcher get() = dispatcher

        override val default: CoroutineDispatcher get() = dispatcher
    }
}
