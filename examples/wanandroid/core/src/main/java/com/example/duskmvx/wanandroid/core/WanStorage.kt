/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 会话容器与本地存储
 *
 * 2.0 用 DataStore 承载设置、历史与搜索，用 Tink 加密的键值存储承载会话 Cookie；
 * 读写都走 `KeyValueStore` 契约，单元测试可直接注入内存实现，不再依赖 SharedPreferences。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 会话按域、路径、名称合并，过期项不会恢复，退出时清空。
 *
 * OkHttp 的读取是同步的，因此首次读取时一次性水合到内存，写入异步落盘；
 * 存储实现由宿主注入，生产使用 Tink 加密实现，测试使用内存实现。
 */
class WanCookieJar(
    private val store: KeyValueStore,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : CookieJar {
    @Serializable
    private data class StoredCookie(val source: String, val value: String)

    private val values = mutableListOf<Pair<String, Cookie>>()
    private val hydrated = AtomicBoolean(false)
    private val writeLock = Any()
    private var lastWrite: Job? = null

    /** 从持久化存储恢复会话，可重复调用。 */
    suspend fun hydrate() {
        val raw = runCatching { store.read(KEY_COOKIES) }.getOrNull() ?: return
        val stored = runCatching {
            WanJson.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
        }.getOrDefault(emptyList())
        synchronized(this) {
            stored.forEach { item ->
                val url = runCatching { HttpUrl.Builder().scheme("https").host(item.source).build() }.getOrNull()
                if (url != null) {
                    Cookie.parse(url, item.value)?.takeIf { it.expiresAt > now() }?.let { values += item.source to it }
                }
            }
        }
    }

    /** 保存服务器返回的会话，同时移除同键旧值及已过期值。 */
    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureHydrated()
        cookies.forEach { cookie ->
            values.removeAll { (_, old) -> old.name == cookie.name && old.domain == cookie.domain && old.path == cookie.path }
            if (cookie.expiresAt > now()) values += url.host to cookie
        }
        persist()
    }

    /** 仅向匹配地址发送有效凭据，防止跨域泄露。 */
    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureHydrated()
        values.removeAll { it.second.expiresAt <= now() }
        return values.map { it.second }.filter { it.matches(url) }
    }

    /** 退出登录后立即清空内存会话，异步写入磁盘。 */
    @Synchronized
    fun clear() {
        values.clear()
        persist()
    }

    /** 等待挂起的写入完成，供关闭前与单元测试使用。 */
    suspend fun flush() {
        val job = synchronized(writeLock) { lastWrite }
        job?.join()
    }

    private fun ensureHydrated() {
        if (hydrated.compareAndSet(false, true)) runBlocking { hydrate() }
    }

    private fun persist() {
        val payload = values.map { (source, cookie) -> StoredCookie(source, cookie.toString()) }
        val text = WanJson.encodeToString(ListSerializer(StoredCookie.serializer()), payload)
        synchronized(writeLock) {
            val previous = lastWrite
            lastWrite = scope.launch {
                previous?.join()
                store.write(KEY_COOKIES, text)
            }
        }
    }

    private companion object {
        /** 加密存储中的会话键。 */
        const val KEY_COOKIES = "session-cookies"
    }
}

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
    private val scope: CoroutineScope,
) {
    private val settingsFlow = kotlinx.coroutines.flow.MutableStateFlow(WanSettings())
    private val historyFlow = kotlinx.coroutines.flow.MutableStateFlow<List<Article>>(emptyList())
    private val searchesFlow = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    private val userFlow = kotlinx.coroutines.flow.MutableStateFlow(User())
    private val writeLock = Any()
    private var lastWrite: Job? = null

    /** 界面设置。 */
    val settings = settingsFlow.asStateFlow()

    /** 公开用户摘要。 */
    val user = userFlow.asStateFlow()

    /** 浏览记录。 */
    val historyEntries = historyFlow.asStateFlow()

    /** 从持久化存储恢复全部快照，应用启动时调用一次。 */
    suspend fun hydrate() {
        decode(KEY_SETTINGS, WanSettings.serializer())?.let { settingsFlow.value = it }
        decode(KEY_USER, User.serializer())?.let { userFlow.value = it }
        decode<List<Article>>(KEY_HISTORY, ListSerializer(Article.serializer()))?.let { historyFlow.value = it.filter { article -> safeWebUrl(article.link) }.map(::normalizeIdentity) }
        decode<List<String>>(KEY_SEARCHES, ListSerializer(String.serializer()))?.let { searchesFlow.value = it }
    }

    /** 等待挂起的写入完成。 */
    suspend fun flush() {
        val job = synchronized(writeLock) { lastWrite }
        job?.join()
    }

    /** 保存设置并立即通知界面。 */
    fun updateSettings(transform: (WanSettings) -> WanSettings) {
        val value = transform(settingsFlow.value)
        settingsFlow.value = value
        persist(KEY_SETTINGS, WanJson.encodeToString(WanSettings.serializer(), value))
    }

    /** 拖动时仅更新预览，结束后再持久化字号。 */
    fun previewTextZoom(zoom: Int) {
        settingsFlow.value = settingsFlow.value.copy(textZoom = zoom.coerceIn(100, 145))
    }

    /** 将当前预览设置异步保存到磁盘。 */
    fun persistSettings() {
        persist(KEY_SETTINGS, WanJson.encodeToString(WanSettings.serializer(), settingsFlow.value))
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
        persist(KEY_USER, WanJson.encodeToString(User.serializer(), value))
    }

    private fun saveHistory(value: List<Article>) {
        historyFlow.value = value
        persist(KEY_HISTORY, WanJson.encodeToString(ListSerializer(Article.serializer()), value))
    }

    private fun saveSearches(value: List<String>) {
        searchesFlow.value = value
        persist(KEY_SEARCHES, WanJson.encodeToString(ListSerializer(String.serializer()), value))
    }

    private fun persist(key: String, value: String) {
        synchronized(writeLock) {
            val previous = lastWrite
            lastWrite = scope.launch {
                previous?.join()
                keyValueStore.write(key, value)
            }
        }
    }

    /** 旧版本摘要缺少身份字段时按现有字段补齐，避免升级后把链接误判为文章。 */
    private fun normalizeIdentity(article: Article): Article = when {
        article.linkOnly || article.collectionEntry -> article
        article.id <= 0 -> article.copy(linkOnly = true)
        article.originId > 0 -> article.copy(collectionEntry = true)
        else -> article
    }

    private suspend fun <T> decode(key: String, deserializer: kotlinx.serialization.DeserializationStrategy<T>): T? =
        runCatching { keyValueStore.read(key) }.getOrNull()?.let { raw ->
            runCatching { WanJson.decodeFromString(deserializer, raw) }.getOrNull()
        }

    private companion object {
        /** 设置键。 */
        const val KEY_SETTINGS = "settings"

        /** 用户键。 */
        const val KEY_USER = "user"

        /** 浏览记录键。 */
        const val KEY_HISTORY = "history"

        /** 搜索记录键。 */
        const val KEY_SEARCHES = "searches"
    }
}

/** 摘要显式区分文章、收藏记录与链接，网页主机不参与文章身份判定。 */
fun internalArticleId(article: Article): Int? {
    if (article.linkOnly || !safeWebUrl(article.link)) return null
    return if (article.collectionEntry || article.originId > 0) article.originId.takeIf { it > 0 } else article.id.takeIf { it > 0 }
}

/** 有文章编号时复用文章身份，纯链接按完整链接区分。 */
fun articleIdentity(article: Article): String = internalArticleId(article)?.let { "article:$it" } ?: "link:${article.link}"
