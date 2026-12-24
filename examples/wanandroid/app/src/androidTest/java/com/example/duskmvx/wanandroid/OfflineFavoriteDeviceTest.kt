package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 离线阅读与断网收藏的整链路验证：
 * 在线读到正文并落缓存 → 服务不可用时回退缓存正文 → 收藏进入待同步 → 恢复后用队列自动重放。
 */
class OfflineFavoriteDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private lateinit var backend: MockWanServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication

    @Before fun setup() {
        backend = MockWanServer()
        app.storage.updateSettings { WanSettings(darkMode = "light", offlineReading = true) }
        app.storage.saveUser(User(id = 99))
        app.cookies.clear()
        app.featureFlags.setOfflineReading(true)
        scenario = ActivityScenario.launch(
            Intent(app, MainActivity::class.java).putExtra("wan_base_url", backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isNotEmpty() }
    }

    @After fun cleanup() {
        closeScenario(compose, scenario)
        backend.close()
    }

    @Test
    fun cachedArticleAndQueuedFavoriteReplayAfterNetworkReturns() {
        val article = Article(1, "阅读文章 1", backend.base + "web/ok?id=1")
        openArticle()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
        // 正文缓存由阅读页在后台写入，等它真正落盘再模拟断网。
        compose.waitUntilEvidence(15000) { app.client.articleResource(article).state.value.data?.html?.isNotBlank() == true }
        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        backend.fail.set(true)
        openArticle()
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithText("离线缓存", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.READER_OFFLINE).fetchSemanticsNodes().isNotEmpty() }

        // 断网收藏：本地立即选中，队列保留待同步记录。
        compose.onNodeWithContentDescription("收藏文章").performClick()
        compose.waitUntilEvidence(30000) { compose.onAllNodesWithTag(WanTestTags.FAVORITE_SYNC).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(60000) { compose.onAllNodesWithText("收藏同步失败", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("断网时服务端不应收到收藏", backend.collectionRows.isEmpty())
        assertTrue("待同步记录必须落本地", app.favoriteGateway.pending.value.isNotEmpty())

        // 恢复网络：框架退避重试自动重放，成功后清理待同步标记。
        backend.fail.set(false)
        compose.waitUntilEvidence(90000) { backend.collectionRows.size == 1 }
        compose.waitUntilEvidence(30000) { compose.onAllNodesWithTag(WanTestTags.FAVORITE_SYNC).fetchSemanticsNodes().isEmpty() }
        assertTrue("待同步记录应在成功后清理", app.favoriteGateway.pending.value.isEmpty())
        assertTrue(backend.paths.any { it == "/lg/collect/1/json" })
    }

    @Test
    fun disablingOfflineReadingFallsBackToPlainNetworkMode() {
        val article = Article(1, "阅读文章 1", backend.base + "web/ok?id=1")
        openArticle()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(15000) { app.client.articleResource(article).state.value.data?.html?.isNotBlank() == true }
        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        // 关闭离线阅读后，服务不可用时不再展示缓存正文，回到原有网络失败提示。
        app.featureFlags.setOfflineReading(false)
        backend.fail.set(true)
        openArticle()
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithText("原文服务器返回 503，请重试").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodesWithText("离线缓存", substring = true).fetchSemanticsNodes().isEmpty())
    }

    private fun openArticle() {
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + 1))
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag(WanTestTags.ARTICLE + 1).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.ARTICLE + 1).performClick()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isNotEmpty() }
    }
}
