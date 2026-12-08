package com.example.duskmvx.wanandroid.core

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.lzq.dawn.DawnBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.http.*
import java.lang.reflect.InvocationTargetException
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn

/** 官方契约驱动测试，覆盖每个接口的路由、方法和表单边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], manifest=Config.NONE)
class WanContractTest {
    private val app get() = RuntimeEnvironment.getApplication() as android.app.Application
    @Before fun initialize() { DawnBridge.init(app) }
    private fun prefs() = app.getSharedPreferences(java.util.UUID.randomUUID().toString(), Context.MODE_PRIVATE)
    private fun postFields(expected: Map<String,String>, call: suspend (WanApi)->Unit) = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"errorCode":0,"errorMsg":"","data":{}}"""))
            call(WanService(server.url("/").toString()).getApiService())
            val request=server.takeRequest()
            assertEquals("POST",request.method)
            val fields=request.body.readUtf8().split('&').associate { part -> val cells=part.split('=',limit=2);java.net.URLDecoder.decode(cells[0],"UTF-8") to java.net.URLDecoder.decode(cells[1],"UTF-8") }
            assertEquals(expected,fields)
        }
    }
    @Test fun searchPostsKeywordUnderK() = postFields(mapOf("k" to "中文 空格&+=")){it.search(0,"中文 空格&+=")}
    @Test fun uncollectPostsOriginId() = postFields(mapOf("originId" to "123")){it.uncollect(567,123)}
    @Test fun registerPostsRepeatedPasswordUnderRepassword() = postFields(mapOf("username" to "fixture","password" to "first&+=","repassword" to "second 中文")){it.register("fixture","first&+=","second 中文")}

    @Test fun everyOfficialEndpointUsesItsDeclaredMethodAndFormEncoding() = runBlocking {
        MockWebServer().use { server ->
            val api = WanService(server.url("/").toString()).getApiService()
            val methods = WanApi::class.java.declaredMethods.filter { it.name != "get" && !it.isSynthetic && !it.name.contains('$') }
            val contracts = javaClass.getResourceAsStream("/endpoint-contracts.txt")!!.bufferedReader().useLines { lines -> lines.filter(String::isNotBlank).associate { line -> val cells=line.split(' '); cells.first() to cells.drop(1) } }
            assertEquals(53, methods.size)
            assertEquals(contracts.keys, methods.map { it.name }.toSet())
            for (method in methods.sortedBy { it.name }) {
                val contract=contracts.getValue(method.name)
                server.enqueue(MockResponse().setBody("""{"errorCode":0,"errorMsg":"","data":{}}"""))
                val annotations = method.parameterAnnotations
                val arguments = method.parameterTypes.dropLast(1).mapIndexed<Class<*>, Any> { index, type ->
                    if (annotations[index].any { it is Url }) server.url("/fixture").toString()
                    else if (type == Int::class.javaPrimitiveType || type == Int::class.javaObjectType) 1
                    else "中文 空格&+="
                }.toTypedArray()
                suspendCoroutineUninterceptedOrReturn<Any?> { continuation ->
                    try { method.invoke(api, *arguments, continuation) } catch (error: InvocationTargetException) { throw error.targetException }
                }
                val request = server.takeRequest()
                val get = method.getAnnotation(GET::class.java)
                val post = method.getAnnotation(POST::class.java)
                val expected = (get?.value ?: post!!.value).replace(Regex("[{][^}]+}"), "1")
                assertEquals(method.name, "/$expected", request.path!!.substringBefore('?'))
                assertEquals(method.name, if (get != null) "GET" else "POST", request.method)
                assertEquals(method.name, contract[0], request.method)
                assertEquals(method.name, "/"+contract[1].replace(Regex("[{][^}]+}"),"1"), request.requestUrl!!.encodedPath)
                val parameters=contract.drop(2)
                assertEquals(method.name, arguments.size, parameters.size)
                val query=mutableMapOf<String,String>()
                val fields=mutableMapOf<String,String>()
                parameters.forEachIndexed { index, parameter ->
                    val (kind,name)=parameter.split(':',limit=2)
                    val actual=annotations[index].single { it is Path || it is Query || it is Field }
                    assertEquals(method.name, name, when(actual){is Path->actual.value;is Query->actual.value;is Field->actual.value;else->""})
                    assertTrue(method.name, when(kind){"p"->actual is Path;"q"->actual is Query;else->actual is Field})
                    if(kind=="q")query[name]=arguments[index].toString()
                    if(kind=="f")fields[name]=arguments[index].toString()
                }
                val actualQuery=request.requestUrl!!.queryParameterNames.associateWith { request.requestUrl!!.queryParameter(it)!! }
                assertEquals(method.name,query,actualQuery)
                val rawBody=request.body.clone().readUtf8()
                val actualFields=rawBody.split('&').filter{it.isNotEmpty()}.associate { item -> val pair=item.split('=',limit=2); java.net.URLDecoder.decode(pair[0],"UTF-8") to java.net.URLDecoder.decode(pair[1],"UTF-8") }
                assertEquals(method.name,fields,actualFields)
                if (method.isAnnotationPresent(FormUrlEncoded::class.java)) {
                    assertTrue(method.name, request.getHeader("Content-Type")!!.startsWith("application/x-www-form-urlencoded"))
                    val body = request.body.readUtf8()
                    if (arguments.any { it is String }) {
                        assertFalse(method.name, body.contains("中文"))
                        assertTrue(method.name, body.contains("%26%2B%3D"))
                    }
                }
            }
        }
    }
    @Test fun loginExpiryHasDedicatedFailureAndOtherCodesRemainBusinessFailures() = runBlocking {
        MockWebServer().use { server ->
            val api = WanService(server.url("/").toString()).getApiService()
            for (code in listOf(-1001, -7)) {
                server.enqueue(MockResponse().setBody("""{"data":null,"errorCode":$code,"errorMsg":"业务错误"}"""))
                val error = runCatching { api.banners() }.exceptionOrNull()!!
                val classified = wanFailure(error)
                if (code == -1001) assertSame(WanFailure.LoginRequired, classified) else assertEquals(-7, (classified as WanFailure.Business).code)
            }
        }
    }
    @Test fun persistedCookiesSurviveRestartRespectHostAndExpire() {
        val preferences = prefs()
        val url = "https://wanandroid.com/".toHttpUrl()
        val cookie = Cookie.Builder().name("LOGINUserName").value("fixture").hostOnlyDomain(url.host).path("/").expiresAt(9000).secure().build()
        PersistentCookieJar(preferences) { 1000 }.saveFromResponse(url, listOf(cookie))
        val restored = PersistentCookieJar(preferences) { 2000 }
        assertEquals("fixture", restored.loadForRequest(url).single().value)
        assertTrue(restored.loadForRequest("https://example.com/".toHttpUrl()).isEmpty())
        assertTrue(restored.loadForRequest("http://wanandroid.com/".toHttpUrl()).isEmpty())
        assertTrue(PersistentCookieJar(preferences) { 10000 }.loadForRequest(url).isEmpty())
        restored.clear(); assertTrue(PersistentCookieJar(preferences) { 2000 }.loadForRequest(url).isEmpty())
    }
    @Test fun settingsAndHistoryPersistDeduplicateAndRespectLimits() {
        val preferences = prefs(); val store = WanStorage(preferences)
        store.updateSettings { it.copy(darkMode="dark", noImages=true, textZoom=145) }
        repeat(25) { store.rememberSearch("搜索$it") }; store.rememberSearch("搜索7")
        repeat(105) { store.rememberArticle(Article(it, "文章", "https://example.com/$it")) }
        val restored = WanStorage(preferences)
        assertEquals(20, restored.searches().size); assertEquals("搜索7", restored.searches().first())
        assertEquals(100, restored.history().size); assertEquals(104, restored.history().first().id)
        assertTrue(restored.settings.value.noImages); assertEquals(145, restored.settings.value.textZoom)
        restored.removeSearch("搜索7"); assertFalse(restored.searches().contains("搜索7"))
        restored.clearHistory(); restored.clearSearches(); assertTrue(restored.history().isEmpty()); assertTrue(restored.searches().isEmpty())
    }
    @Test fun automaticThemeHandlesMidnightAndDaytimeIntervals() {
        val night = WanSettings(darkMode="auto")
        assertTrue(night.isDark(false, 23*60)); assertTrue(night.isDark(false, 6*60)); assertFalse(night.isDark(true, 12*60))
        val day = night.copy(nightStart=9*60, nightEnd=18*60)
        assertTrue(day.isDark(false, 10*60)); assertFalse(day.isDark(true, 20*60))
    }
    @Test fun internalCollectionUsesExplicitResponseArticleIdentityAndSafeLink() {
        assertEquals(32031, internalArticleId(Article(32031,"文章","https://wanandroid.com/blog/show/3956")))
        assertEquals(32031, internalArticleId(Article(32031,"问答","https://www.wanandroid.com/wenda/show/3956")))
        listOf("https://juejin.cn/post/123/","https://wanandroid.com.evil.com/123/").forEach {assertEquals(it,32031,internalArticleId(Article(32031,"文章",it)))}
        listOf("https://u@wanandroid.com/123/","javascript:123").forEach {assertNull(it,internalArticleId(Article(32031,"文章",it)))}
        assertNull(internalArticleId(Article.linkEntry("站内链接","https://wanandroid.com/blog/show/3956")))
    }
    @Test fun cancellationIsNeverClassifiedAsFailure() {
        val cancellation = CancellationException("取消")
        try { wanFailure(cancellation); fail("取消必须继续抛出") } catch (error: CancellationException) { assertSame(cancellation, error) }
    }
    @Test fun realSamplesDeserializeAllModelShapes() {
        val gson = com.google.gson.GsonBuilder().serializeNulls().create()
        val models = mapOf("banner_json.json" to Banner::class.java, "tree_json.json" to Chapter::class.java,
            "friend_json.json" to Friend::class.java, "hotkey_json.json" to HotKey::class.java,
            "navi_json.json" to NaviGroup::class.java, "tools_list_json.json" to Tool::class.java,
            "wxarticle_chapters_json.json" to WxChapter::class.java, "maven_pom_search_json_k_viewpager2.json" to MavenArtifact::class.java)
        for ((file, model) in models) {
            val resource = javaClass.getResourceAsStream("/fixtures/$file")!!
            val rows = resource.bufferedReader().use { JsonParser.parseReader(it).asJsonObject["data"].asJsonArray }
            assertTrue(file, rows.size() > 0)
            rows.forEach { row ->
                val restored=gson.toJsonTree(gson.fromJson(row, model)).asJsonObject
                for(field in when(model) {
                    Banner::class.java -> listOf("id","title","imagePath","url")
                    MavenArtifact::class.java -> listOf("groupName","artifactMap")
                    NaviGroup::class.java -> listOf("cid","name")
                    else -> listOf("id","name")
                }) {
                    assertTrue("$file.$field 夹具必须包含实值", row.asJsonObject.has(field))
                    assertEquals("$file.$field",row.asJsonObject[field],restored[field])
                }
            }
        }
        val harmony = javaClass.getResourceAsStream("/fixtures/harmony_index_json.json")!!.bufferedReader().use { JsonParser.parseReader(it).asJsonObject["data"] }
        assertTrue(gson.fromJson(harmony, Harmony::class.java).links.articleList.orEmpty().isNotEmpty())
    }
    @Test fun feedPaginationStartsAtItsOfficialOriginAndHonorsOver() = runBlocking {
        MockWebServer().use { server ->
            val client = WanClient(WanService(server.url("/").toString()).getApiService(), WanStorage(prefs()))
            for (feed in listOf(Feed.HOME, Feed.QA, Feed.PROJECTS, Feed.TODOS, Feed.WX, Feed.SEARCH)) {
                server.enqueue(MockResponse().setBody("""{"data":{"datas":[],"over":true},"errorCode":0,"errorMsg":""}"""))
                val result = client.page(PageKey(feed, id=294, query="关键词"), feed.start)
                assertTrue(feed.name, result.over); assertEquals(feed.start + 1, result.next)
                assertTrue(server.takeRequest().path!!.contains("/${feed.start}/json"))
            }
        }
    }
}
