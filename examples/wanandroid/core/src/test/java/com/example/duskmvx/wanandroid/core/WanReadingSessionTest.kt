/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:14
 * @version 2.11.3
 * @description 阅读会话的保存、恢复与清除回归
 *
 * 用 2.0 的 `DuskTestHarness` 隔离运行时，模拟进程重建：新的存储实例只能从同一份持久化记录恢复，
 * 验证「打开时保存、重建后恢复、离开后清除」，以及损坏或无法打开的记录不会被执行。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.testing.harness.DuskTestHarness
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueDecodeException
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 阅读会话的进程恢复回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanReadingSessionTest {
    private lateinit var harness: DuskTestHarness
    private val article = Article(7, "文章", "https://example.com/7")
    private val source = PageKey(Feed.ARTICLES, id = 22, order = 1)
    private val reference = ReadingReference(article, source)
    private val progress = ReadingProgress(x = 0, y = 1600, height = 9000)

    @Before
    fun setUp() {
        harness = DuskTestHarness()
    }

    @After
    fun tearDown() {
        harness.close()
    }

    @Test
    fun openedReaderRestoresArticleAndProgressAfterRebuild() {
        val plain = FakeKeyValueStore()
        testStorage(plain).apply { saveReadingSession(ReadingSession(reference, reference, progress)) }

        // 模拟进程重建：新实例只从持久化存储水合，文章、来源页与进度都要原样回来。
        val restored = testStorage(plain).apply { runBlocking { hydrate() } }

        assertEquals(ReadingSession(reference, reference, progress), restored.readingSession.value)
    }

    @Test
    fun latestProgressReplacesEarlierSession() {
        val plain = FakeKeyValueStore()
        val first = testStorage(plain)
        val next = reference.copy(article = article.copy(id = 8, link = "https://example.com/8"))
        first.saveReadingSession(ReadingSession(reference, reference, progress))
        first.saveReadingSession(ReadingSession(reference, next, ReadingProgress(y = 240, height = 4800)))

        val restored = testStorage(plain).apply { runBlocking { hydrate() } }

        assertEquals(ReadingSession(reference, next, ReadingProgress(y = 240, height = 4800)), restored.readingSession.value)
    }

    @Test
    fun leavingReaderClearsSessionForNextColdStart() {
        val plain = FakeKeyValueStore()
        testStorage(plain).apply {
            saveReadingSession(ReadingSession(reference, reference, progress))
            assertTrue(plain.values.value.containsKey("reading-session"))
            clearReadingSession()
        }

        // 下一次冷启动没有可恢复的会话，回到首页。
        val restored = testStorage(plain).apply { runBlocking { hydrate() } }

        assertNull(restored.readingSession.value)
        assertFalse(plain.values.value.containsKey("reading-session"))
    }

    @Test
    fun clearingWithoutSavedSessionWritesNothing() {
        val plain = FakeKeyValueStore()

        testStorage(plain).clearReadingSession()

        assertTrue(plain.values.value.isEmpty())
    }

    @Test
    fun targetKeepsSavedPositionUnlessContentIsShorterNow() {
        val saved = ReadingProgress(y = 2000, height = 10_000)

        assertEquals("可滚动距离不变或更长时回到原位置", 2000, saved.targetY(10_000))
        assertEquals(2000, saved.targetY(14_000))
        assertEquals("可滚动距离变短但原位置仍在页面以内：回到原位置", 2000, saved.targetY(6000))
        assertEquals("可滚动距离比原位置还短：收到底部", 6000, saved.copy(y = 7000).targetY(6000))
        assertEquals("可滚动距离未知时不改动位置", 2000, saved.copy(height = 0).targetY(14_000))
    }

    @Test
    fun targetStaysInsideTheDocumentForEmptyAndOutOfRangeValues() {
        assertEquals("内容高度尚未可知时停在顶部", 0, ReadingProgress(y = 2000).targetY(0))
        assertEquals("内容高度为负的异常值按零处理", 0, ReadingProgress(y = 2000).targetY(-40))
        assertEquals("异常记录里的负位置按顶部处理", 0, ReadingProgress(y = -30).targetY(5000))
        assertEquals("超出当前内容的位置收到底部", 300, ReadingProgress(y = 900).targetY(300))
        assertEquals(0, ReadingProgress().targetY(5000))
    }

    @Test
    fun corruptOrUnopenableSessionIsIgnoredOnRebuild() {
        for (raw in listOf("{", WanJson.encodeToString(ReadingSession.serializer(), ReadingSession(reference, reference.copy(article = article.copy(link = "javascript:void(0)")), progress)))) {
            val plain = FakeKeyValueStore(mapOf("reading-session" to raw))

            val restored = testStorage(plain).apply { runBlocking { hydrate() } }

            assertNull("损坏或文章地址无法打开的记录不能被执行", restored.readingSession.value)
        }
    }

    @Test
    fun strictHydrateReportsCorruptionInsteadOfTreatingItAsEmpty() = runBlocking {
        val plain = FakeKeyValueStore(mapOf("reading-session" to "{"))
        val storage = testStorage(plain)

        val failure = runCatching { storage.hydrateOrThrow() }.exceptionOrNull()

        assertTrue(failure is KeyValueDecodeException)
        assertNull(storage.readingSession.value)
    }

    @Test
    fun strictHydrateDoesNotPublishPartialSnapshotWhenLaterReadFails() = runBlocking {
        val plain = FakeKeyValueStore()
        val seed = testStorage(plain)
        seed.updateSettings { it.copy(darkMode = "dark") }
        seed.saveUser(User(id = 42))
        seed.flush()
        val failing = object : KeyValueStore by plain {
            override suspend fun read(key: String): String? {
                if (key == "reading-session") throw IOException("读取失败")
                return plain.read(key)
            }
        }
        val storage = testStorage(failing)

        val failure = runCatching { storage.hydrateOrThrow() }.exceptionOrNull()

        assertTrue(failure is IOException)
        assertEquals(WanSettings(), storage.settings.value)
        assertEquals(0, storage.user.value.id)
    }
}
