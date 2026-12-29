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
import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.network.http.DuskNetwork
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlinx.serialization.Serializable
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
        val requests = java.util.concurrent.LinkedBlockingQueue<Request>()
        val endpoints = DuskNetwork.builder().baseUrl("https://fixture.example.com/")
            .addInterceptor { chain ->
                requests.add(chain.request())
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body("""{"code":-7}""".toResponseBody()).build()
            }.build().create(WanEndpoints::class)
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
            val arguments = method.parameterTypes.dropLast(1).mapIndexed<Class<*>, Any> { index, type ->
                when {
                    annotations[index].any { it is Url } -> "https://fixture.example.com/extra"
                    type == Int::class.javaPrimitiveType || type == Int::class.javaObjectType -> 1
                    else -> "中文 空格&+="
                }
            }.toTypedArray()
            val result = runBlocking {
                suspendCoroutineUninterceptedOrReturn<Any?> { continuation ->
                    method.invoke(endpoints, *arguments, continuation)
                }
            }
            assertEquals(method.name, DuskHttpResult.ApiFailure(-7, null, 200), result)
            val request = requests.remove()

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
                val error = runCatching { api.banners().wanValue() }.exceptionOrNull()!!
                val classified = wanFailure(error)
                if (code == -1001) assertSame(WanFailure.LoginRequired, classified) else assertEquals(-7, (classified as WanFailure.Business).code)
            }
        }
    }

    @Test
    fun serverStatusIsReportedAsHttpFailureInsteadOfBusinessCode() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setBody("维护中"))
            val error = runCatching { api(server).banners().wanValue() }.exceptionOrNull()!!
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
        runBlocking { restored.hydrate() }
        assertEquals("fixture", restored.loadForRequest(url).single().value)
        assertTrue(restored.loadForRequest("https://example.com/".toHttpUrl()).isEmpty())
        assertTrue(restored.loadForRequest("http://wanandroid.com/".toHttpUrl()).isEmpty())
        val expired = testCookies(store) { 10000 }
        runBlocking { expired.hydrate() }
        assertTrue(expired.loadForRequest(url).isEmpty())
        restored.clear()
        // clear 同样在 IO 线程异步落盘，模拟进程重建前必须先等待清除写入完成。
        runBlocking { restored.flush() }
        val cleared = testCookies(store) { 2000 }
        runBlocking { cleared.hydrate() }
        assertTrue(cleared.loadForRequest(url).isEmpty())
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

    /** 独立读取原始夹具中的必填字段，检查每一项与服务返回值一致。 */
    @Serializable
    private data class FixtureRow(
        val id: Int? = null,
        val name: String? = null,
        val cid: Int? = null,
        val imagePath: String? = null,
        val url: String? = null,
        val groupName: String? = null,
    )

    private fun fixture(file: String): String = javaClass.getResourceAsStream("/fixtures/$file.json")!!
        .bufferedReader().use { it.readText() }

    @Test
    fun realSamplesDeserializeAllModelShapes() = runBlocking {
        MockWebServer().use { server ->
            val api = api(server)
            suspend fun <T> rows(file: String, fetch: suspend () -> DuskHttpResult<List<T>>): List<Pair<FixtureRow, T>> {
                val body = fixture(file)
                val expected = requireNotNull(WanJson.decodeFromString<WanEnvelope<List<FixtureRow>>>(body).data)
                server.enqueue(MockResponse().setBody(body))
                val actual = fetch().wanValue()
                assertEquals(file, expected.size, actual.size)
                return expected.zip(actual)
            }
            rows("banner_json") { api.banners() }.forEach { (row, model) ->
                assertEquals(row.id, model.id)
                assertTrue(model.title.isNotEmpty())
                assertNotNull(row.imagePath)
                assertNotNull(row.url)
                assertEquals(row.imagePath, model.imagePath)
                assertEquals(row.url, model.url)
            }
            rows("tree_json") { api.tree() }.forEach { (row, model) ->
                assertEquals(row.id, model.id)
                assertTrue(model.name.isNotEmpty())
                assertEquals(row.name, model.name)
            }
            rows("friend_json") { api.friends() }.forEach { (row, model) -> assertEquals(row.name, model.name) }
            rows("hotkey_json") { api.hotkeys() }.forEach { (row, model) -> assertEquals(row.name, model.name) }
            rows("navi_json") { api.navigation() }.forEach { (row, model) ->
                assertEquals(row.cid, model.cid)
                assertEquals(row.name, model.name)
            }
            rows("tools_list_json") { api.tools() }.forEach { (row, model) -> assertEquals(row.name, model.name) }
            rows("wxarticle_chapters_json") { api.wxChapters() }.forEach { (row, model) -> assertEquals(row.id, model.id) }
            rows("maven_pom_search_json_k_viewpager2") { api.mavenSearch("viewpager2") }.forEach { (row, model) ->
                assertEquals(row.groupName, model.groupName)
                assertTrue("构件版本必须保留结构", model.artifactMap.isNotEmpty())
                assertTrue(model.versions().all { it.version.isNotBlank() })
            }
            server.enqueue(MockResponse().setBody(fixture("harmony_index_json")))
            assertTrue(api.harmony().wanValue().links?.articleList.orEmpty().isNotEmpty())
            server.enqueue(MockResponse().setBody(fixture("article_list_0_json")))
            assertEquals(32075, api.articles(0).wanValue().datas.first().id)
            server.enqueue(MockResponse().setBody(fixture("user_2_share_articles_1_json")))
            assertTrue(api.shares(2, 1).wanValue().shareArticles.datas.isNotEmpty())
            server.enqueue(MockResponse().setBody(fixture("wenda_comments_26578_json")))
            assertEquals(2783, api.comments(26578).wanValue().datas.first().id)
        }
    }

    @Test
    fun publicFeedsDecodeThroughTheirActualServiceSignatures() = runBlocking {
        MockWebServer().use { server ->
            val client = WanClient(api(server), testStorage())
            val fixtures = mapOf(
                Feed.LATEST to "article_listproject_0_json",
                Feed.TUTORIALS to "chapter_547_sublist_json",
                Feed.RANKING to "coin_rank_1_json",
                Feed.MAVEN to "maven_pom_package_json",
                Feed.COLUMNS to "popular_column_json",
                Feed.ROUTES to "popular_route_json",
                Feed.PROJECTS to "project_list_1_json_cid_294",
                Feed.PROJECT_TREE to "project_tree_json",
                Feed.SQUARE to "user_article_list_0_json",
                Feed.QA to "wenda_list_1_json",
                Feed.WX to "wxarticle_list_408_1_json",
                Feed.HARMONY to "harmony_index_json",
                Feed.MAVEN_SEARCH to "maven_pom_search_json_k_viewpager2",
            )
            for ((feed, file) in fixtures) {
                server.enqueue(MockResponse().setBody(fixture(file)))
                val page = client.page(PageKey(feed, id = if (feed == Feed.WX) 408 else 294), feed.start)
                assertTrue(file, page.items.isNotEmpty())
                assertEquals(file, page.items.size, page.items.distinctBy(::rowIdentity).size)
            }
            server.enqueue(MockResponse().setBody(fixture("article_top_json")))
            assertEquals(31994, client.api.top().wanValue().single().id)
            server.enqueue(MockResponse().setBody(fixture("popular_wenda_json")))
            assertEquals(3, client.api.popularQuestions().wanValue().size)
        }
    }

    @Test
    fun optionalWritesAndDynamicDataHaveExplicitContracts() = runBlocking {
        MockWebServer().use { server ->
            val api = api(server)
            server.enqueue(MockResponse().setBody("""{"errorCode":0,"data":null}"""))
            assertNull(api.collect(1).wanValue())
            server.enqueue(MockResponse().setBody("""{"errorCode":0,"data":42}"""))
            assertEquals("42", api.get("dynamic").wanValue().toString())
            server.enqueue(MockResponse().setBody("""{"errorCode":0,"data":[{"groupName":"g","artifactMap":{"a":["1"]}}]}"""))
            assertEquals(MavenVersion("g", "a", "1"), api.mavenSearch("g").wanValue().single().versions().single())
        }
    }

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
