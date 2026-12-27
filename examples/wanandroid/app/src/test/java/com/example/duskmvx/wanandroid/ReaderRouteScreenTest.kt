/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:08"
 * @version 2.11.3
 * @description 阅读路由的返回栈与交互回归
 *
 * 通过真实导航控制器保存和恢复返回栈，验证阅读失败时的重试和返回操作。
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.PendingWanEffect
import com.example.duskmvx.wanandroid.core.WanEffect
import com.example.duskmvx.wanandroid.core.WanFailure
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.host.rememberDuskNavController
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp")
class ReaderRouteScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val source = PageKey(Feed.ARTICLES, id = 22, order = 1)
    private val article = Article(7, "教程", "https://example.com/7")

    @Test
    fun legacyReaderHasOnlyOneRetryAfterRestoration() {
        val tester = StateRestorationTester(compose)
        tester.setContent { MaterialTheme { WebArticle("invalid", 100) } }
        compose.onNodeWithText("重试原文").performClick()
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("重试原文").assertExists()
        compose.onNodeWithText("重新加载").assertDoesNotExist()
        assertEquals("未知时间", cachedAt(0))
    }

    @Test
    fun loginRestoresOpenSheetWithoutConfirmingTheSameEventTwice() {
        val login = PendingWanEffect(1, WanEffect.Login)
        val ordinary = PendingWanEffect(2, WanEffect.Notice("网络提示"))
        val pending = MutableStateFlow(listOf(login, ordinary))
        val confirmed = mutableListOf<Long>()
        val tester = StateRestorationTester(compose)
        lateinit var open: MutableState<Boolean>
        tester.setContent {
            open = rememberWanLogin(pending) { id ->
                confirmed += id
                pending.value = pending.value.filterNot { it.id == id }
            }
            if (open.value) Text("登录弹层")
        }
        compose.onNodeWithText("登录弹层").assertExists()
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("登录弹层").assertExists()
        compose.runOnIdle {
            assertEquals(listOf(login.id), confirmed)
            assertEquals(listOf(ordinary), pending.value)
            open.value = false
        }
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("登录弹层").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(login.id), confirmed) }
    }

    @Test
    fun largeTutorialRestoresReaderAndReturnsToOriginalFeed() {
        val tester = StateRestorationTester(compose)
        lateinit var controller: DuskNavController
        tester.setContent { controller = rememberDuskNavController(MainRoute) }
        val original = controller
        val feed = FeedRoute(WanRoutes.encodeFeed(FeedDestination(source, "教程列表")))
        val rows = List(5000) { article.copy(id = it, link = "https://example.com/$it") }
        val reference = ReaderReference(rows[7], source)
        compose.runOnIdle {
            controller.navigate(feed)
            controller.navigate(reference)
        }
        tester.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertNotSame(original, controller)
            assertEquals(listOf(MainRoute, feed, reference), controller.stack)
            val restored = controller.current as ReaderReference
            assertEquals(ReaderDestination(article), resolveReader(restored, null, emptyList()))
            val page = FeedState(items = rows, started = true)
            assertEquals(ReaderDestination(article, rows), resolveReader(restored, page, emptyList()))
            controller.pop()
            assertEquals(feed, controller.current)
        }
    }

    @Test
    @Config(qualifiers = "w1000dp-h640dp-land")
    fun widePaneRestoresExternalLinkWithoutAListOrNetwork() {
        val tester = StateRestorationTester(compose)
        val link = Article.linkEntry("项目网站", "https://example.com/project")
        val key = PageKey(Feed.PROJECTS, id = 23)
        lateinit var pane: MutableState<String>
        val loads = mutableListOf<PageKey>()
        tester.setContent {
            pane = rememberSaveable { mutableStateOf("") }
            AdaptiveSplit(true, list = { Text("项目列表") }, detail = {
                WanRoutes.decodeReference(pane.value)?.let { reference ->
                    ReaderRouteContent(reference, null, emptyList(), { loads.add(it) }, { loads.add(it) }, {}) {
                        Text(it.article.title)
                    }
                }
            })
        }
        compose.runOnIdle { pane.value = WanRoutes.encodeReference(ReaderReference(link, key)) }
        compose.onNodeWithText(link.title).assertExists()
        val original = pane
        tester.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertNotSame(original, pane)
            assertEquals(key, WanRoutes.decodeReference(pane.value)?.source)
            assertEquals(emptyList<PageKey>(), loads)
        }
        compose.onNodeWithText("项目列表").assertExists()
        compose.onNodeWithText(link.title).assertExists()
    }

    @Test
    fun missingArticleRetriesOriginalPageAndRendersUpdatedResult() {
        val page = mutableStateOf<FeedState?>(null)
        val reference = ReaderReference(article.copy(link = ""), source)
        val entries = mutableListOf<PageKey>()
        val retries = mutableListOf<PageKey>()
        var backs = 0
        compose.setContent {
            MaterialTheme {
                ReaderRouteContent(reference, page.value, emptyList(), { entries.add(it) }, { retries.add(it) }, { backs++ }) {
                    Text(it.article.title)
                }
            }
        }
        compose.onNodeWithTag("article-loading").assertExists()
        compose.runOnIdle {
            assertEquals(listOf(source), entries)
            page.value = FeedState(started = true, error = WanFailure.Offline)
        }
        compose.onNodeWithTag("article-retry").performClick()
        compose.runOnIdle {
            assertEquals(listOf(source), retries)
            page.value = FeedState(started = true, loading = true)
        }
        compose.onNodeWithTag("article-loading").assertExists()
        page.value = FeedState(started = true)
        compose.onNodeWithTag("article-back").performClick()
        compose.onNodeWithTag("article-retry").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(listOf(source, source), retries)
            page.value = FeedState(items = listOf(article), started = true)
        }
        compose.onNodeWithText(article.title).assertExists()
        compose.onNodeWithTag("article-error").assertDoesNotExist()
    }
}
