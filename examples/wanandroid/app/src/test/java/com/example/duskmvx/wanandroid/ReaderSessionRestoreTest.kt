/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:12
 * @version 2.11.3
 * @description 阅读页进程恢复的返回栈回归
 *
 * 与 `WanApp` 相同的接线：初始返回栈来自持久化的阅读会话，返回栈决定会话的去留。
 * 覆盖打开后保存、进程重建后恢复、返回与结束页面后清除，记录缺失或无法打开时回到首页，
 * 以及页面重建、横屏启动与分栏下不重复恢复、不丢会话。
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.ReadingProgress
import com.example.duskmvx.wanandroid.core.ReadingSession
import com.example.duskmvx.wanandroid.core.WanFailure
import com.example.duskmvx.wanandroid.core.WanJson
import com.example.duskmvx.wanandroid.core.WanStorage
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.host.DuskNavHost
import com.lzq.dusk.navigation.host.rememberDuskNavController
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 阅读页进程恢复回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp")
class ReaderSessionRestoreTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val article = Article(7, "教程", "https://example.com/7")
    private val source = PageKey(Feed.ARTICLES, id = 22, order = 1)
    private val reference = ReaderReference(article, source)
    private val progress = ReadingProgress(y = 1600, height = 9000)
    private val reader get() = compose.onAllNodesWithText("阅读：教程")

    /** 阅读页节点的数量：0 表示不在前台，多于 1 表示被重复恢复。 */
    private fun assertReaderCount(count: Int) = assertEquals("阅读页节点数", count, reader.fetchSemanticsNodes().size)

    private fun storage(store: FakeKeyValueStore = FakeKeyValueStore()) =
        WanStorage(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

    private fun session(progress: ReadingProgress = this.progress) = ReadingSession(requireNotNull(reference.toReading()), requireNotNull(reference.toReading()), progress)

    /** 上一进程停在阅读页时被杀：持久化记录里留着会话，新进程只能从它恢复。 */
    private fun restartedStorage(): Pair<FakeKeyValueStore, WanStorage> {
        val store = FakeKeyValueStore()
        storage(store).saveReadingSession(session())
        return store to storage(store).apply { runBlocking { hydrate() } }
    }

    /**
     * 与 `WanApp` 相同的接线；[detail] 默认只显示文章标题，便于断言阅读页是否在前台。
     *
     * @param split 宽屏分栏时走真实的导航宿主，列表与阅读页同屏。
     */
    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    @Composable
    private fun Harness(
        storage: WanStorage,
        deepLinked: Boolean,
        split: Boolean,
        detail: @Composable (ReaderReference) -> Unit = { Text("阅读：" + it.title) },
        onController: (DuskNavController) -> Unit,
    ) {
        MaterialTheme {
            val nav = rememberDuskNavController(*rememberReaderRestore(storage, deepLinked).toTypedArray())
            ReaderSessionLifetime(storage, nav.stack)
            if (split) {
                DuskNavHost(nav) {
                    entry<MainRoute>(metadata = if (nav.current is MainRoute) emptyMap() else ListDetailSceneStrategy.listPane(sceneKey = READER_SCENE)) { Text("首页列表") }
                    entry<ReaderReference>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { detail(it) }
                }
            } else {
                // 手机单栏：只显示栈顶，与整页路由依次覆盖的效果一致。
                when (val top = nav.stack.last()) {
                    is MainRoute -> Text("首页列表")
                    is ReaderReference -> detail(top)
                    else -> Text("其他页面")
                }
            }
            onController(nav)
        }
    }

    private fun mount(
        storage: WanStorage,
        deepLinked: Boolean = false,
        split: Boolean = false,
        detail: @Composable (ReaderReference) -> Unit = { Text("阅读：" + it.title) },
    ): DuskNavController {
        lateinit var controller: DuskNavController
        compose.setContent { Harness(storage, deepLinked, split, detail) { controller = it } }
        return controller
    }

    @Test
    fun processRestartReopensTheSavedArticleOnTheBackStack() {
        val (_, storage) = restartedStorage()

        val controller = mount(storage)

        reader[0].assertIsDisplayed()
        compose.onNodeWithText("首页列表").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf<DuskRoute>(MainRoute, reference), controller.stack) }
    }

    @Test
    fun missingRecordStartsOnHome() {
        val controller = mount(storage())

        assertReaderCount(0)
        compose.onNodeWithText("首页列表").assertExists()
        compose.runOnIdle { assertEquals(listOf<DuskRoute>(MainRoute), controller.stack) }
    }

    @Test
    fun recordWhoseArticleCannotBeOpenedIsNotRestored() {
        val unopenable = com.example.duskmvx.wanandroid.core.ReadingReference(article.copy(link = "javascript:void(0)"), source)
        val record = ReadingSession(requireNotNull(reference.toReading()), unopenable, progress)
        val raw = WanJson.encodeToString(ReadingSession.serializer(), record)
        val storage = storage(FakeKeyValueStore(mapOf("reading-session" to raw))).apply { runBlocking { hydrate() } }

        val controller = mount(storage)

        assertReaderCount(0)
        compose.onNodeWithText("首页列表").assertExists()
        compose.runOnIdle { assertEquals(listOf<DuskRoute>(MainRoute), controller.stack) }
    }

    @Test
    fun backFromTheReaderClearsTheSessionAndKeepsTheRestOfTheStack() {
        val store = FakeKeyValueStore()
        val storage = storage(store)
        val feed = FeedRoute(WanRoutes.encodeFeed(FeedDestination(source, "教程列表")))
        val controller = mount(storage)
        compose.runOnIdle {
            controller.navigate(feed)
            controller.navigate(reference)
            // 阅读页打开后登记会话，相当于 `ReaderScreenV2` 首次组合之后。
            ReaderSessionRecorder(storage, reference).show(article)
        }
        compose.runOnIdle {
            assertEquals(session(progress = ReadingProgress()), storage.readingSession.value)
            assertTrue(store.values.value.containsKey("reading-session"))
        }

        compose.runOnIdle { controller.pop() }

        assertReaderCount(0)
        compose.runOnIdle {
            assertEquals("清除会话不能连带重置返回栈", listOf<DuskRoute>(MainRoute, feed), controller.stack)
            assertNull(storage.readingSession.value)
            assertFalse("持久化记录一并移除，下次冷启动回首页", store.values.value.containsKey("reading-session"))
        }
    }

    @Test
    fun leavingTheReaderForAnotherPageKeepsTheSessionUntilItsEntryLeavesTheStack() {
        val (_, storage) = restartedStorage()
        val controller = mount(storage)
        reader[0].assertExists()

        compose.runOnIdle { controller.navigate(SettingsRoute) }

        assertReaderCount(0)
        compose.onNodeWithText("其他页面").assertExists()
        compose.runOnIdle {
            assertEquals("阅读条目仍在返回栈里：从设置页返回还能接着读", session(), storage.readingSession.value)
            controller.pop()
        }
        reader[0].assertIsDisplayed()
        compose.runOnIdle { controller.pop() }
        compose.onNodeWithText("首页列表").assertExists()
        compose.runOnIdle {
            assertEquals(listOf<DuskRoute>(MainRoute), controller.stack)
            assertNull(storage.readingSession.value)
        }
    }

    @Test
    fun deepLinkLaunchDoesNotRestoreAndDropsTheStaleSession() {
        val store = FakeKeyValueStore()
        val storage = storage(store).apply { saveReadingSession(session()) }

        val controller = mount(storage, deepLinked = true)

        assertReaderCount(0)
        compose.onNodeWithText("首页列表").assertExists()
        compose.runOnIdle {
            assertEquals("深链启动以深链为准，不从会话恢复", listOf<DuskRoute>(MainRoute), controller.stack)
            assertNull(storage.readingSession.value)
            assertFalse(store.values.value.containsKey("reading-session"))
        }
    }

    @Test
    fun restoredReaderSurvivesSavedStateRestorationWithoutBeingRestoredTwice() {
        val tester = StateRestorationTester(compose)
        val (_, storage) = restartedStorage()
        lateinit var controller: DuskNavController
        tester.setContent { Harness(storage, deepLinked = false, split = false) { controller = it } }
        val original = controller

        tester.emulateSavedInstanceStateRestore()

        assertReaderCount(1)
        reader[0].assertIsDisplayed()
        compose.runOnIdle {
            assertNotSame(original, controller)
            assertEquals(listOf<DuskRoute>(MainRoute, reference), controller.stack)
            assertEquals("系统重建不算离开阅读页", session(), storage.readingSession.value)
        }
    }

    @Test
    @Config(qualifiers = "w598dp-h360dp-land")
    fun landscapeLaunchRestoresTheReaderAndKeepsTheSession() {
        val (_, storage) = restartedStorage()

        val controller = mount(storage)

        reader[0].assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("横屏启动同样直接回到阅读页", listOf<DuskRoute>(MainRoute, reference), controller.stack)
            assertEquals(session(), storage.readingSession.value)
        }
    }

    @Test
    fun finishingTheActivityClearsTheSession() {
        val (_, storage) = restartedStorage()
        mount(storage)
        reader[0].assertExists()

        compose.activityRule.scenario.close()

        assertNull("用户结束页面后下次冷启动回首页", storage.readingSession.value)
    }

    @Test
    fun restoredReaderWhoseSourcePageFailedStillShowsTheArticle() {
        val (_, storage) = restartedStorage()
        val page = FeedState(started = true, error = WanFailure.Offline)

        mount(storage, detail = { reference ->
            ReaderRouteContent(reference, page, emptyList(), {}, {}, {}) { Text("阅读：" + it.article.title) }
        })

        reader[0].assertIsDisplayed()
        assertTrue(compose.onAllNodesWithTag("article-error").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithTag("article-loading").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w1000dp-h640dp-land")
    fun wideLayoutRestoresTheReaderBesideTheListAndClearsItOnBack() {
        val (_, storage) = restartedStorage()

        val controller = mount(storage, split = true)

        compose.onNodeWithText("首页列表").assertExists()
        reader[0].assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf<DuskRoute>(MainRoute, reference), controller.stack)
            assertEquals(session(), storage.readingSession.value)
            controller.pop()
        }
        assertReaderCount(0)
        compose.onNodeWithText("首页列表").assertExists()
        compose.runOnIdle { assertNull(storage.readingSession.value) }
    }
}
