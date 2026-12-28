/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:10
 * @version 2.11.3
 * @description 阅读会话记录器的登记与覆盖回归
 *
 * 用内存存储验证：打开文章即登记当前文章并带回已保存的进度，切换到相邻文章从顶部开始但保留原条目，
 * 进度变化覆盖同一条记录，上一篇迟到的进度不会记到下一篇上，打不开的条目不写入。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.ReadingProgress
import com.example.duskmvx.wanandroid.core.ReadingReference
import com.example.duskmvx.wanandroid.core.ReadingSession
import com.example.duskmvx.wanandroid.core.WanJson
import com.example.duskmvx.wanandroid.core.WanStorage
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/** 阅读会话记录器回归。 */
class ReaderSessionRecorderTest {
    private val article = Article(7, "教程", "https://example.com/7")
    private val source = PageKey(Feed.ARTICLES, id = 22, order = 1)
    private val entry = ReaderReference(article, source)
    private val following = article.copy(id = 8, link = "https://example.com/8")
    private val progress = ReadingProgress(y = 1600, height = 9000)

    private fun storage() = WanStorage(FakeKeyValueStore(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

    private fun session(current: Article = article, progress: ReadingProgress = this.progress) =
        ReadingSession(requireNotNull(entry.toReading()), ReadingReference(current, source), progress)

    @Test
    fun entriesKeepTheirSessionAcrossSummaryChangesAndLegacyDecoding() {
        val record = session()
        val changed = ReaderReference(article.copy(title = "新摘要"), source)
        val legacy = ReaderRoute(WanRoutes.encodeReference(changed))

        assertFalse(record.isOrphaned(listOf(MainRoute, changed)))
        assertFalse(record.isOrphaned(listOf(MainRoute, legacy)))
        assertTrue(record.isOrphaned(listOf(MainRoute, ReaderReference(article, null))))
        assertTrue(record.isOrphaned(listOf(MainRoute)))
    }

    @Test
    fun base64LegacyEntryKeepsItsSession() {
        val destination = ReaderDestination(article, listOf(article, following))
        val json = WanJson.encodeToString(ReaderDestination.serializer(), destination)
        val legacy = ReaderRoute(Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray()))
        val target = ReadingReference(article, null)
        val record = ReadingSession(target, ReadingReference(following, null), progress)

        assertEquals(destination, WanRoutes.decodeReader(legacy.value))
        assertFalse(record.isOrphaned(listOf(MainRoute, legacy)))
        assertTrue(session().isOrphaned(listOf(MainRoute, legacy)))
    }

    @Test
    fun lateProgressFromAnotherEntryCannotTakeOverTheCurrentArticle() {
        val storage = storage()
        val older = ReaderSessionRecorder(storage, entry)
        val current = ReaderSessionRecorder(storage, ReaderReference(following, source))
        older.show(following)
        current.show(following)
        current.progress(following, progress)
        val active = storage.readingSession.value

        older.progress(following, ReadingProgress(y = 9))

        assertEquals(ReadingSession(ReadingReference(following, source), ReadingReference(following, source), progress), active)
        assertEquals(active, storage.readingSession.value)
    }

    @Test
    fun articleNumberOwnsTheResolvedOriginalArticle() {
        val collected = article.copy(id = 50, originId = 7, collectionEntry = true)
        val target = ReadingReference(collected, null)
        val record = ReadingSession(target, target, progress)

        assertFalse(record.isOrphaned(listOf(MainRoute, ArticleRoute(7))))
        assertTrue(record.isOrphaned(listOf(MainRoute, ArticleRoute(50))))
        assertEquals(WanArticleRouteState.Found(collected), resolveWanArticleRoute(7, listOf(collected), null))
        assertEquals(WanArticleRouteState.Loading, resolveWanArticleRoute(50, listOf(collected), null))
    }

    @Test
    fun openingRegistersTheArticleAndReturnsItsSavedProgress() {
        val storage = storage().apply { saveReadingSession(session()) }

        val returned = ReaderSessionRecorder(storage, entry).show(article)

        assertEquals(progress, returned)
        assertEquals(session(), storage.readingSession.value)
    }

    @Test
    fun firstOpenStartsFromTheTop() {
        val storage = storage()

        val returned = ReaderSessionRecorder(storage, entry).show(article)

        assertEquals(ReadingProgress(), returned)
        assertEquals(session(progress = ReadingProgress()), storage.readingSession.value)
    }

    @Test
    fun switchingToAnotherArticleStartsFromTheTopAndKeepsTheEntry() {
        val storage = storage().apply { saveReadingSession(session()) }
        val recorder = ReaderSessionRecorder(storage, entry)

        assertEquals("相邻文章没有保存过进度，从顶部开始", ReadingProgress(), recorder.show(following))
        assertEquals(session(current = following, progress = ReadingProgress()), storage.readingSession.value)

        recorder.progress(following, ReadingProgress(y = 240, height = 4800))

        assertEquals("进度覆盖同一条记录，条目不变", session(current = following, progress = ReadingProgress(y = 240, height = 4800)), storage.readingSession.value)
    }

    @Test
    fun lateProgressOfThePreviousArticleIsNotRecordedForTheNextOne() {
        val storage = storage()
        val recorder = ReaderSessionRecorder(storage, entry)
        recorder.show(article)
        recorder.progress(article, ReadingProgress(y = 700, height = 9000))
        recorder.show(following)

        // 上一篇的网页迟到的滚动事件与节流补写：当前文章已经换了，不能记到下一篇上。
        recorder.progress(article, ReadingProgress(y = 1_200, height = 9000))
        assertEquals(session(current = following, progress = ReadingProgress()), storage.readingSession.value)

        val latest = ReadingProgress(y = 240, height = 4800)
        recorder.progress(following, latest)

        assertEquals(session(current = following, progress = latest), storage.readingSession.value)
    }

    @Test
    fun summaryChangeOfTheSamePageKeepsItsProgress() {
        val storage = storage().apply { saveReadingSession(session()) }
        val retitled = article.copy(title = "教程（改）")

        assertEquals("同一页只是摘要字段变了，进度照常带回", progress, ReaderSessionRecorder(storage, entry).show(retitled))
        assertEquals(session(current = retitled), storage.readingSession.value)
    }

    @Test
    fun entryThatCannotBeOpenedNeverWritesASession() {
        val storage = storage()
        val broken = ReaderReference(article.copy(link = "javascript:void(0)"), source)

        ReaderSessionRecorder(storage, broken).show(article)
        ReaderSessionRecorder(storage, broken).progress(article, ReadingProgress(y = 900))

        assertNull(storage.readingSession.value)
    }
}
