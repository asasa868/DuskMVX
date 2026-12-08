package com.example.duskmvx.wanandroid.core

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.time.LocalTime

/** 会话按域、路径、名称合并，过期项不会恢复，退出时清空。 */
class PersistentCookieJar(private val preferences: SharedPreferences, private val now: () -> Long = System::currentTimeMillis) : CookieJar {
    private data class StoredCookie(val source: String, val value: String)
    private val gson = Gson()
    private val values = mutableListOf<Pair<String, Cookie>>()
    init {
        val type = object : TypeToken<List<StoredCookie>>() {}.type
        val stored: List<StoredCookie> = runCatching { gson.fromJson<List<StoredCookie>>(preferences.getString("cookies", "[]"), type) }.getOrDefault(emptyList())
        stored.forEach { item ->
            val url = runCatching { okhttp3.HttpUrl.Builder().scheme("https").host(item.source).build() }.getOrNull()
            if (url != null) Cookie.parse(url, item.value)?.takeIf { it.expiresAt > now() }?.let { values += item.source to it }
        }
    }
    /** 保存服务器返回的会话，同时移除同键旧值及已过期值。 */
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cookie ->
            values.removeAll { (_, old) -> old.name == cookie.name && old.domain == cookie.domain && old.path == cookie.path }
            if (cookie.expiresAt > now()) values += url.host to cookie
        }
        persist()
    }
    /** 仅向匹配地址发送有效凭据，防止跨域泄露。 */
    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> {
        values.removeAll { it.second.expiresAt <= now() }
        return values.map { it.second }.filter { it.matches(url) }
    }
    /** 退出登录后立即清空内存会话，异步写入磁盘。 */
    @Synchronized fun clear() { values.clear(); persist() }
    private fun persist() {
        preferences.edit().putString("cookies", gson.toJson(values.map { StoredCookie(it.first, it.second.toString()) })).apply()
    }
}

/** 界面设置始终保存完整快照，重建后恢复相同效果。 */
data class WanSettings(val darkMode: String = "system", val style: String = "twilight", val dynamic: Boolean = false,
    val noImages: Boolean = false, val showTop: Boolean = true, val textZoom: Int = 100, val nightStart: Int = 22 * 60, val nightEnd: Int = 7 * 60) {
    /** 支持跨午夜和不跨午夜的自动夜间时段。 */
    fun isDark(system: Boolean, minute: Int = LocalTime.now().let { it.hour * 60 + it.minute }): Boolean = when (darkMode) {
        "light" -> false
        "dark" -> true
        "auto" -> if (nightStart <= nightEnd) minute in nightStart until nightEnd else minute >= nightStart || minute < nightEnd
        else -> system
    }
}

/** 搜索历史最多二十条，浏览记录最多一百条；均按最近访问排序和去重。 */
class WanStorage(private val preferences: SharedPreferences) {
    private val gson = Gson()
    private val settingsFlow = MutableStateFlow(read("settings", WanSettings(), WanSettings::class.java))
    val settings = settingsFlow.asStateFlow()
    val user = MutableStateFlow(read("user", User(), User::class.java))
    private val historyFlow = MutableStateFlow(readHistory())
    val historyEntries = historyFlow.asStateFlow()
    /** 保存设置并立即通知界面。 */
    fun updateSettings(transform: (WanSettings) -> WanSettings) { val value = transform(settings.value); save("settings", value); settingsFlow.value = value }
    /** 拖动时仅更新预览，结束后再持久化字号。 */
    fun previewTextZoom(zoom: Int) { settingsFlow.value=settings.value.copy(textZoom=zoom.coerceIn(100,145)) }
    /** 将当前预览设置异步保存到磁盘。 */
    fun persistSettings() { save("settings",settings.value) }
    /** 读取去重后的搜索记录。 */
    fun searches(): List<String> = list("searches", object : TypeToken<List<String>>() {}.type)
    /** 保存一次非空搜索。 */
    fun rememberSearch(query: String) { val value = query.trim(); if (value.isNotEmpty()) save("searches", (listOf(value) + searches()).distinct().take(20)) }
    /** 移除单条搜索记录。 */
    fun removeSearch(query: String) = save("searches", searches().filterNot { it == query })
    /** 清空搜索记录。 */
    fun clearSearches() = save("searches", emptyList<String>())
    /** 读取浏览摘要，离线仍可访问。 */
    fun history(): List<Article> = historyFlow.value
    /** 打开原文时记录完整摘要。 */
    fun rememberArticle(article: Article) { if (safeWebUrl(article.link)) {val value=(listOf(article.copy(collect=false)) + history()).distinctBy { it.link }.take(100);save("history",value);historyFlow.value=value} }
    /** 清空浏览记录。 */
    fun clearHistory() { save("history", emptyList<Article>());historyFlow.value=emptyList() }
    /** 只持久化公开用户信息，不保存输入口令。 */
    fun saveUser(value: User) { save("user", value); user.value = value }
    private fun save(key: String, value: Any) { preferences.edit().putString(key, gson.toJson(value)).apply() }
    private fun <T> list(key: String, type: java.lang.reflect.Type): List<T> = runCatching { gson.fromJson<List<T>>(preferences.getString(key, "[]"), type) }.getOrDefault(emptyList())
    private fun <T> read(key: String, fallback: T, type: Class<T>): T = runCatching { gson.fromJson(preferences.getString(key, null), type) ?: fallback }.getOrDefault(fallback)
    private fun readHistory():List<Article> = runCatching {
        com.google.gson.JsonParser.parseString(preferences.getString("history","[]")).asJsonArray.map { element->
            val row=element.asJsonObject
            val article=gson.fromJson(row,Article::class.java)
            // 旧格式没有身份字段，必须读取保存的原字段，不能依赖反序列化时跳过的构造器。
            article.copy(collect=false,collectionEntry=if(row.has("collectionEntry"))row.bool("collectionEntry")else article.originId>0,
                linkOnly=if(row.has("linkOnly"))row.bool("linkOnly")else article.id==0)
        }.filter {safeWebUrl(it.link)}
    }.getOrDefault(emptyList())
}

/** 摘要显式区分文章、收藏记录与链接，网页主机不参与文章身份判定。 */
fun internalArticleId(article: Article): Int? {
    if(article.linkOnly || !safeWebUrl(article.link))return null
    return if(article.collectionEntry || article.originId>0)article.originId.takeIf{it>0} else article.id.takeIf{it>0}
}
/** 有文章编号时复用文章身份，纯链接按完整链接区分。 */
fun articleIdentity(article: Article): String = internalArticleId(article)?.let{"article:$it"} ?: "link:${article.link}"
