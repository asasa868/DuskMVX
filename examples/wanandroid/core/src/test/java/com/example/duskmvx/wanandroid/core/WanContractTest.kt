/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 官方契约与本地持久化回归
 *
 * 接口声明、信封解析、会话容器与本地存储全部通过 2.0 公开能力验证：
 * 请求只用 Retrofit 声明生成，不真正发出；网络语义交给 `DuskNetwork` 与 MockWebServer。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/** 官方契约驱动测试，覆盖每个接口的路由、方法和表单边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanContractTest {
    private fun gateway(server: MockWebServer): WanGateway = WanGateway.create(server.url("/").toString())

    private fun api(server: MockWebServer): WanApi = WanEndpointApi(gateway(server))

    private fun postFields(expected: Map<String, String>, call: suspend (WanApi) -> Unit) = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"errorCode":0,"errorMsg":"","data":{}}"""))
            call(api(server))
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            val fields = decodeForm(request.body.readUtf8(), request.getHeader("Content-Type").orEmpty())
            assertEquals(expected, fields)
        }
    }

    /** 表单按声明顺序解码，同时校验内容类型确实是表单编码。 */
    private fun decodeForm(body: String, contentType: String): Map<String, String> {
        if (body.isEmpty()) return emptyMap()
        assertTrue("表单请求必须声明 urlencoded：$contentType", contentType.startsWith("application/x-www-form-urlencoded"))
        return body.split('&').filter(String::isNotEmpty).associate { part ->
            val cells = part.split('=', limit = 2)
            java.net.URLDecoder.decode(cells[0], "UTF-8") to java.net.URLDecoder.decode(cells.getOrElse(1) { "" }, "UTF-8")
        }
    }

    @Test
    fun searchPostsKeywordUnderK() = postFields(mapOf("k" to "中文 空格&+=")) { it.search(0, "中文 空格&+=") }

    @Test
    fun uncollectPostsOriginId() = postFields(mapOf("originId" to "123")) { it.uncollect(567, 123) }

    @Test
    fun registerPostsRepeatedPasswordUnderRepassword() = postFields(mapOf("username" to "fixture", "password" to "first&+=", "repassword" to "second 中文")) {
        it.register("fixture", "first&+=", "second 中文")
    }

    @Test
    fun everyOfficialEndpointUsesItsDeclaredMethodAndFormEncoding() {
        val gateway = WanGateway.create("https://fixture.example.com/")
        val endpoints = gateway.endpoints
        val methods = WanEndpoints::class.java.declaredMethods
            .filter { it.name != "get" && !it.isSynthetic && !it.name.contains('$') }
        val contracts = javaClass.getResourceAsStream("/endpoint-contracts.txt")!!.bufferedReader().useLines { lines ->
            lines.filter(String::isNotBlank).associate { line -> val cells = line.split(' '); cells.first() to cells.drop(1) }
        }
        assertEquals(53, methods.size)
        assertEquals(contracts.keys, methods.map { it.name }.toSet())
        for (method in methods.sortedBy { it.name }) {
            val contract = contracts.getValue(method.name)
            val annotations = method.parameterAnnotations
            val arguments = method.parameterTypes.mapIndexed<Class<*>, Any> { index, type ->
                when {
                    annotations[index].any { it is Url } -> "https://fixture.example.com/extra"
                    type == Int::class.javaPrimitiveType || type == Int::class.javaObjectType -> 1
                    else -> "中文 空格&+="
                }
            }.toTypedArray()
            val request = (method.invoke(endpoints, *arguments) as Call<JsonElement>).request()

            val get = method.getAnnotation(GET::class.java)
            val post = method.getAnnotation(POST::class.java)
            val expected = (get?.value ?: post!!.value).replace(Regex("[{][^}]+}"), "1")
            assertEquals(method.name, "/$expected", request.url.encodedPath)
            assertEquals(method.name, if (get != null) "GET" else "POST", request.method)
            assertEquals(method.name, contract[0], request.method)
            assertEquals(method.name, "/" + contract[1].replace(Regex("[{][^}]+}"), "1"), request.url.encodedPath)

            val parameters = contract.drop(2)
            assertEquals(method.name, arguments.size, parameters.size)
            val query = mutableMapOf<String, String>()
            val fields = mutableMapOf<String, String>()
            parameters.forEachIndexed { index, parameter ->
                val (kind, name) = parameter.split(':', limit = 2)
                val actual = annotations[index].single { it is Path || it is Query || it is Field }
                assertEquals(method.name, name, when (actual) {
                    is Path -> actual.value
                    is Query -> actual.value
                    is Field -> actual.value
                    else -> ""
                })
                assertTrue(method.name, when (kind) {
                    "p" -> actual is Path
                    "q" -> actual is Query
                    else -> actual is Field
                })
                if (kind == "q") query[name] = arguments[index].toString()
                if (kind == "f") fields[name] = arguments[index].toString()
            }
            val actualQuery = request.url.queryParameterNames.associateWith { request.url.queryParameter(it)!! }
            assertEquals(method.name, query, actualQuery)
            val rawBody = request.body?.let { body -> Buffer().also { body.writeTo(it) }.readUtf8() }.orEmpty()
            val actualFields = rawBody.split('&').filter(String::isNotEmpty).associate { item ->
                val pair = item.split('=', limit = 2)
                java.net.URLDecoder.decode(pair[0], "UTF-8") to java.net.URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
            }
            assertEquals(method.name, fields, actualFields)
            if (method.isAnnotationPresent(FormUrlEncoded::class.java)) {
                assertTrue(method.name, request.body!!.contentType().toString().startsWith("application/x-www-form-urlencoded"))
                if (arguments.any { it is String }) {
                    assertFalse(method.name, rawBody.contains("中文"))
                    assertTrue(method.name, rawBody.contains("%26%2B%3D"))
                }
            }
        }
    }

    @Test
    fun loginExpiryHasDedicatedFailureAndOtherCodesRemainBusinessFailures() = runBlocking {
        MockWebServer().use { server ->
            val api = api(server)
            for (code in listOf(-1001, -7)) {
                server.enqueue(MockResponse().setBody("""{"data":null,"errorCode":$code,"errorMsg":"业务错误"}"""))
                val error = runCatching { api.banners() }.exceptionOrNull()!!
                val classified = wanFailure(error)
                if (code == -1001) assertSame(WanFailure.LoginRequired, classified) else assertEquals(-7, (classified as WanFailure.Business).code)
            }
        }
    }

    @Test
    fun serverStatusIsReportedAsHttpFailureInsteadOfBusinessCode() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setBody("维护中"))
            val error = runCatching { api(server).banners() }.exceptionOrNull()!!
            assertEquals(503, (wanFailure(error) as WanFailure.Http).code)
        }
    }

    @Test
    fun persistedCookiesSurviveRestartRespectHostAndExpire() {
        val store = com.lzq.dusk.testing.fakes.FakeKeyValueStore()
        val url = "https://wanandroid.com/".toHttpUrl()
        val cookie = Cookie.Builder().name("LOGINUserName").value("fixture").hostOnlyDomain(url.host).path("/").expiresAt(9000).secure().build()
        val first = testCookies(store) { 1000 }
        first.saveFromResponse(url, listOf(cookie))
        // 落盘固定在 IO 线程异步执行，模拟进程重建前必须先等待写入完成。
        runBlocking { first.flush() }
        val restored = testCookies(store) { 2000 }
        assertEquals("fixture", restored.loadForRequest(url).single().value)
        assertTrue(restored.loadForRequest("https://example.com/".toHttpUrl()).isEmpty())
        assertTrue(restored.loadForRequest("http://wanandroid.com/".toHttpUrl()).isEmpty())
        assertTrue(testCookies(store) { 10000 }.loadForRequest(url).isEmpty())
        restored.clear()
        // clear 同样在 IO 线程异步落盘，模拟进程重建前必须先等待清除写入完成。
        runBlocking { restored.flush() }
        assertTrue(testCookies(store) { 2000 }.loadForRequest(url).isEmpty())
    }

    @Test
    fun settingsAndHistoryPersistDeduplicateAndRespectLimits() {
        val store = com.lzq.dusk.testing.fakes.FakeKeyValueStore()
        val storage = testStorage(store)
        storage.updateSettings { it.copy(darkMode = "dark", noImages = true, textZoom = 145) }
        repeat(25) { storage.rememberSearch("搜索$it") }
        storage.rememberSearch("搜索7")
        repeat(105) { storage.rememberArticle(Article(it, "文章", "https://example.com/$it")) }
        val restored = testStorage(store).apply { runBlocking { hydrate() } }
        assertEquals(20, restored.searches().size)
        assertEquals("搜索7", restored.searches().first())
        assertEquals(100, restored.history().size)
        assertEquals(104, restored.history().first().id)
        assertTrue(restored.settings.value.noImages)
        assertEquals(145, restored.settings.value.textZoom)
        restored.removeSearch("搜索7")
        assertFalse(restored.searches().contains("搜索7"))
        restored.clearHistory()
        restored.clearSearches()
        assertTrue(restored.history().isEmpty())
        assertTrue(restored.searches().isEmpty())
    }

    @Test
    fun automaticThemeHandlesMidnightAndDaytimeIntervals() {
        val night = WanSettings(darkMode = "auto")
        assertTrue(night.isDark(false, 23 * 60))
        assertTrue(night.isDark(false, 6 * 60))
        assertFalse(night.isDark(true, 12 * 60))
        val day = night.copy(nightStart = 9 * 60, nightEnd = 18 * 60)
        assertTrue(day.isDark(false, 10 * 60))
        assertFalse(day.isDark(true, 20 * 60))
    }

    @Test
    fun internalCollectionUsesExplicitResponseArticleIdentityAndSafeLink() {
        assertEquals(32031, internalArticleId(Article(32031, "文章", "https://wanandroid.com/blog/show/3956")))
        assertEquals(32031, internalArticleId(Article(32031, "问答", "https://www.wanandroid.com/wenda/show/3956")))
        listOf("https://juejin.cn/post/123/", "https://wanandroid.com.evil.com/123/").forEach {
            assertEquals(it, 32031, internalArticleId(Article(32031, "文章", it)))
        }
        listOf("https://u@wanandroid.com/123/", "javascript:123").forEach {
            assertNull(it, internalArticleId(Article(32031, "文章", it)))
        }
        assertNull(internalArticleId(Article.linkEntry("站内链接", "https://wanandroid.com/blog/show/3956")))
    }

    @Test
    fun cancellationIsNeverClassifiedAsFailure() {
        val cancellation = CancellationException("取消")
        try {
            wanFailure(cancellation)
            fail("取消必须继续抛出")
        } catch (error: CancellationException) {
            assertSame(cancellation, error)
        }
    }

    @Test
    fun realSamplesDeserializeAllModelShapes() {
        fixtureRows("banner_json.json").forEach { row ->
            assertEquals(row.text("id").toInt(), WanJson.decodeFromJsonElement<Banner>(row).id)
            assertTrue(row.text("title").isNotEmpty())
            assertTrue(row.containsKey("imagePath") && row.containsKey("url"))
        }
        fixtureRows("tree_json.json").forEach { row ->
            assertEquals(row.text("id").toInt(), WanJson.decodeFromJsonElement<Chapter>(row).id)
            assertTrue(row.text("name").isNotEmpty())
        }
        fixtureRows("friend_json.json").forEach { row ->
            assertEquals(row.text("name"), WanJson.decodeFromJsonElement<Friend>(row).name)
        }
        fixtureRows("hotkey_json.json").forEach { row ->
            assertEquals(row.text("name"), WanJson.decodeFromJsonElement<HotKey>(row).name)
        }
        fixtureRows("navi_json.json").forEach { row ->
            val model = WanJson.decodeFromJsonElement<NaviGroup>(row)
            assertEquals(row.text("cid").toInt(), model.cid)
            assertEquals(row.text("name"), model.name)
        }
        fixtureRows("tools_list_json.json").forEach { row ->
            assertEquals(row.text("name"), WanJson.decodeFromJsonElement<Tool>(row).name)
        }
        fixtureRows("wxarticle_chapters_json.json").forEach { row ->
            assertEquals(row.text("id").toInt(), WanJson.decodeFromJsonElement<WxChapter>(row).id)
        }
        fixtureRows("maven_pom_search_json_k_viewpager2.json").forEach { row ->
            val model = WanJson.decodeFromJsonElement<MavenArtifact>(row)
            assertEquals(row.text("groupName"), model.groupName)
            assertTrue("构件版本必须保留结构", model.artifactMap.isNotEmpty())
        }
        val harmony = fixtureData("harmony_index_json.json")
        assertTrue(WanJson.decodeFromJsonElement<Harmony>(harmony).links.articleList.orEmpty().isNotEmpty())
    }

    private fun fixtureRoot(file: String): JsonObject = javaClass.getResourceAsStream("/fixtures/$file")!!
        .bufferedReader().use { WanJson.parseToJsonElement(it.readText()).jsonObject }

    private fun fixtureData(file: String): JsonObject = fixtureRoot(file).getValue("data").jsonObject

    private fun fixtureRows(file: String): List<JsonObject> = fixtureRoot(file).getValue("data").jsonArray.map { it.jsonObject }

    @Test
    fun feedPaginationStartsAtItsOfficialOriginAndHonorsOver() = runBlocking {
        MockWebServer().use { server ->
            val client = WanClient(api(server), testStorage())
            for (feed in listOf(Feed.HOME, Feed.QA, Feed.PROJECTS, Feed.TODOS, Feed.WX, Feed.SEARCH)) {
                server.enqueue(MockResponse().setBody("""{"data":{"datas":[],"over":true},"errorCode":0,"errorMsg":""}"""))
                val result = client.page(PageKey(feed, id = 294, query = "关键词"), feed.start)
                assertTrue(feed.name, result.over)
                assertEquals(feed.start + 1, result.next)
                assertTrue(server.takeRequest().path!!.contains("/${feed.start}/json"))
            }
        }
    }

    @Test
    fun serializationDamageIsParseFailureWhileNetworkErrorsKeepTheirCategory() {
        assertSame(WanFailure.Parse, wanFailure(SerializationException("损坏数据")))
        assertSame(WanFailure.Parse, wanFailure(IllegalStateException("状态异常")))
        assertSame(WanFailure.Timeout, wanFailure(java.net.SocketTimeoutException("超时")))
        assertSame(WanFailure.Offline, wanFailure(java.io.IOException("离线")))
    }
}
