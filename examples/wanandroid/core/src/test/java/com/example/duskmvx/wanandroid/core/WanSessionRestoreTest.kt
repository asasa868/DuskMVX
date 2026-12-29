/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 冷启动恢复与全局反馈回归
 *
 * 用 2.0 的 `DuskTestHarness` 隔离运行时，验证进程重建后设置、用户、浏览记录与
 * 加密会话都能从同一份 `KeyValueStore` 恢复，并确认全局提示走统一浮层事件源。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.Dusk
import com.lzq.dusk.testing.harness.DuskTestHarness
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 冷启动恢复与全局反馈回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanSessionRestoreTest {
    private lateinit var harness: DuskTestHarness

    @Before
    fun setUp() {
        harness = DuskTestHarness()
    }

    @After
    fun tearDown() {
        harness.close()
    }

    @Test
    fun coldStartRestoresSettingsUserHistoryAndSessionFromStores() {
        val plain = FakeKeyValueStore()
        val encrypted = FakeKeyValueStore()
        val url = "https://wanandroid.com/".toHttpUrl()

        val first = testStorage(plain)
        first.updateSettings { it.copy(darkMode = "dark", textZoom = 130) }
        first.saveUser(User(id = 42, nickname = "读者", collectIds = listOf(7, 8)))
        first.rememberArticle(Article(32031, "文章", "https://wanandroid.com/blog/show/3956"))
        val firstCookies = testCookies(encrypted)
        firstCookies.saveFromResponse(
            url,
            listOf(Cookie.Builder().name("token_personal").value("fixture").hostOnlyDomain(url.host).path("/").expiresAt(Long.MAX_VALUE).build()),
        )
        // 落盘固定在 IO 线程异步执行，模拟进程重建前必须先等待写入完成。
        runBlocking { firstCookies.flush() }

        // 模拟进程重建：新实例只从持久化存储水合。
        val restored = testStorage(plain).apply { runBlocking { hydrate() } }
        val restoredCookies = testCookies(encrypted)
        runBlocking { restoredCookies.hydrate() }

        assertEquals("dark", restored.settings.value.darkMode)
        assertEquals(130, restored.settings.value.textZoom)
        assertEquals(42, restored.user.value.id)
        assertEquals("读者", restored.user.value.displayName)
        assertEquals(listOf(7, 8), restored.user.value.collectIds)
        assertEquals(32031, restored.history().single().id)
        assertEquals("fixture", restoredCookies.loadForRequest(url).single().value)
        assertNotNull(harness.snapshot())
    }

    @Test
    fun globalSnackbarIsRecordedThroughUnifiedOverlay() {
        Dusk.snackbar("已加入收藏")
        assertEquals(listOf("已加入收藏"), harness.snackbars.snapshot().map { it.message })
        assertSame(harness.overlay(), harness.container().overlayController)
    }
}
