/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 本地存储
 *
 * 2.0 用 DataStore 承载设置、历史与搜索；加密会话容器已迁到框架的 `DuskCookieJar`，
 * 未结束的阅读会话也保存在这里，进程重建后据此回到原文章，
 * 读写都走 `KeyValueStore` 契约，单元测试可直接注入内存实现，不再依赖 SharedPreferences。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueKey
import com.lzq.dusk.storage.keyvalue.read
import com.lzq.dusk.storage.keyvalue.remove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.time.LocalTime

/** 界面设置始终保存完整快照，重建后恢复相同效果。 */
@Serializable
data class WanSettings(
    val darkMode: String = "system",
    val style: String = "twilight",
    val dynamic: Boolean = false,
    val noImages: Boolean = false,
    val showTop: Boolean = true,
    val textZoom: Int = 100,
    val nightStart: Int = 22 * 60,
    val nightEnd: Int = 7 * 60,
    val offlineReading: Boolean = true,
) {
    /** 支持跨午夜和不跨午夜的自动夜间时段。 */
    fun isDark(system: Boolean, minute: Int = LocalTime.now().let { it.hour * 60 + it.minute }): Boolean = when (darkMode) {
        "light" -> false
        "dark" -> true
        "auto" -> if (nightStart <= nightEnd) minute in nightStart until nightEnd else minute >= nightStart || minute < nightEnd
        else -> system
    }
}

/**
 * 搜索历史、浏览记录与界面设置。
 *
 * 启动时水合一次，之后所有读取命中内存快照；写入按顺序异步落盘，
 * [flush] 用于关闭前与测试等待落盘完成。
 */
class WanStorage(
    internal val keyValueStore: KeyValueStore,
    scope: CoroutineScope,
) {
    private val settingsFlow = kotlinx.coroutines.flow.MutableStateFlow(WanSettings())
    private val historyFlow = kotlinx.coroutines.flow.MutableStateFlow<List<Article>>(emptyList())
    private val searchesFlow = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    private val userFlow = kotlinx.coroutines.flow.MutableStateFlow(User())
    private val sessionFlow = kotlinx.coroutines.flow.MutableStateFlow<ReadingSession?>(null)
    private val writer = WanSerialWriter(scope)
    // 持久化存储里是否留有阅读会话；没有时清除不必再写一次磁盘。
    private var sessionOnDisk = false

    /** 界面设置。 */
    val settings = settingsFlow.asStateFlow()

    /** 公开用户摘要。 */
    val user = userFlow.asStateFlow()

    /** 浏览记录。 */
    val historyEntries = historyFlow.asStateFlow()

    /** 未结束的阅读会话：启动时随其他快照恢复，没有时为空。 */
    val readingSession: StateFlow<ReadingSession?> = sessionFlow.asStateFlow()

    /** 从持久化存储恢复全部快照，应用启动时调用一次。 */
    suspend fun hydrate() {
        applySnapshot(restoreSnapshot(strict = false))
    }

    /** 启动关键路径：任一记录读取或解码失败都抛给启动协调器，不把失败显示成空数据。 */
    suspend fun hydrateOrThrow() {
        applySnapshot(restoreSnapshot(strict = true))
    }

    private suspend fun restoreSnapshot(strict: Boolean): RestoredSnapshot = RestoredSnapshot(
        settings = readKey(KEY_SETTINGS, strict),
        user = readKey(KEY_USER, strict),
        history = readKey(KEY_HISTORY, strict),
        searches = readKey(KEY_SEARCHES, strict),
        readingSession = readKey(KEY_READING_SESSION, strict),
    )

    private suspend fun <T> readKey(key: KeyValueKey<T>, strict: Boolean): T? =
        if (strict) keyValueStore.read(key) else keyValueStore.restore(key)

    private fun applySnapshot(snapshot: RestoredSnapshot) {
        snapshot.settings?.let { settingsFlow.value = it }
        snapshot.user?.let { userFlow.value = it }
        snapshot.history?.let { historyFlow.value = it.filter { article -> safeWebUrl(article.link) }.map(::normalizeIdentity) }
        snapshot.searches?.let { searchesFlow.value = it }
        snapshot.readingSession?.takeIf { it.isRestorable }?.let { session ->
            sessionFlow.value = session
            sessionOnDisk = true
        }
    }

    private data class RestoredSnapshot(
        val settings: WanSettings?,
        val user: User?,
        val history: List<Article>?,
        val searches: List<String>?,
        val readingSession: ReadingSession?,
    )

    /** 保存未结束的阅读会话：内存立即生效，随后按写入顺序落盘。 */
    fun saveReadingSession(session: ReadingSession) {
        sessionFlow.value = session
        sessionOnDisk = true
        writer.submit(keyValueStore, KEY_READING_SESSION, session)
    }

    /** 清除阅读会话：内存立即生效，持久化存储里留有记录时才移除。 */
    fun clearReadingSession() {
        sessionFlow.value = null
        if (!sessionOnDisk) return
        sessionOnDisk = false
        writer.submit { keyValueStore.remove(KEY_READING_SESSION) }
    }

    /** 等待挂起的写入完成。 */
    suspend fun flush() {
        writer.flush()
    }

    /** 保存设置并立即通知界面。 */
    fun updateSettings(transform: (WanSettings) -> WanSettings) {
        val value = transform(settingsFlow.value)
        settingsFlow.value = value
        writer.submit(keyValueStore, KEY_SETTINGS, value)
    }

    /** 拖动时仅更新预览，结束后再持久化字号。 */
    fun previewTextZoom(zoom: Int) {
        settingsFlow.value = settingsFlow.value.copy(textZoom = zoom.coerceIn(100, 145))
    }

    /** 将当前预览设置异步保存到磁盘。 */
    fun persistSettings() {
        writer.submit(keyValueStore, KEY_SETTINGS, settingsFlow.value)
    }

    /** 读取去重后的搜索记录。 */
    fun searches(): List<String> = searchesFlow.value

    /** 保存一次非空搜索。 */
    fun rememberSearch(query: String) {
        val value = query.trim()
        if (value.isNotEmpty()) saveSearches((listOf(value) + searches()).distinct().take(20))
    }

    /** 移除单条搜索记录。 */
    fun removeSearch(query: String) = saveSearches(searches().filterNot { it == query })

    /** 清空搜索记录。 */
    fun clearSearches() = saveSearches(emptyList())

    /** 读取浏览摘要，离线仍可访问。 */
    fun history(): List<Article> = historyFlow.value

    /** 打开原文时记录完整摘要。 */
    fun rememberArticle(article: Article) {
        if (safeWebUrl(article.link)) {
            val value = (listOf(article.copy(collect = false)) + history()).distinctBy { it.link }.take(100)
            saveHistory(value)
        }
    }

    /** 清空浏览记录。 */
    fun clearHistory() = saveHistory(emptyList())

    /** 只持久化公开用户信息，不保存输入口令。 */
    fun saveUser(value: User) {
        userFlow.value = value
        writer.submit(keyValueStore, KEY_USER, value)
    }

    private fun saveHistory(value: List<Article>) {
        historyFlow.value = value
        writer.submit(keyValueStore, KEY_HISTORY, value)
    }

    private fun saveSearches(value: List<String>) {
        searchesFlow.value = value
        writer.submit(keyValueStore, KEY_SEARCHES, value)
    }

    /** 旧版本摘要缺少身份字段时按现有字段补齐，避免升级后把链接误判为文章。 */
    private fun normalizeIdentity(article: Article): Article = when {
        article.linkOnly || article.collectionEntry -> article
        article.id <= 0 -> article.copy(linkOnly = true)
        article.originId > 0 -> article.copy(collectionEntry = true)
        else -> article
    }

    private companion object {
        val KEY_SETTINGS = wanKey("settings", WanSettings.serializer())
        val KEY_USER = wanKey("user", User.serializer())
        val KEY_HISTORY = wanKey("history", ListSerializer(Article.serializer()))
        val KEY_SEARCHES = wanKey("searches", ListSerializer(String.serializer()))
        val KEY_READING_SESSION = wanKey("reading-session", ReadingSession.serializer())
    }
}

/** 摘要显式区分文章、收藏记录与链接，网页主机不参与文章身份判定。 */
fun internalArticleId(article: Article): Int? {
    if (article.linkOnly || !safeWebUrl(article.link)) return null
    return if (article.collectionEntry || article.originId > 0) article.originId.takeIf { it > 0 } else article.id.takeIf { it > 0 }
}

/** 有文章编号时复用文章身份，纯链接按完整链接区分。 */
fun articleIdentity(article: Article): String = internalArticleId(article)?.let { "article:$it" } ?: "link:${article.link}"
