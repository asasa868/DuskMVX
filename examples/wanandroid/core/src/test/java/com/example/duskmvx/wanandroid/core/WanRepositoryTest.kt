/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 数据边界回归
 *
 * 真实网络封装连接受控服务，断言信封、响应损坏和页码边界；
 * 请求由 2.0 网络能力发出，失败统一收敛为业务可恢复错误。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 通过 MockWebServer 验证仓库的解析、分页与安全链接边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanRepositoryTest {
    private val row = """{"id":7,"title":"标题","link":"https://example.com/a","author":"作者"}"""
    private fun envelope(data: String) = """{"data":$data,"errorCode":0,"errorMsg":""}"""
    private fun page(rows: String = row, over: Boolean = false) = """{"datas":[$rows],"over":$over}"""
    private fun withResponse(body: String, status: Int = 200, assertion: (WanRepository, MockWebServer) -> Unit) {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(status).setBody(body))
            assertion(WanRepository(WanGateway.create(server.url("/").toString())), server)
        }
    }
    private fun fails(expected: Class<out WanFailure> = WanFailure.Parse::class.java, block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull() ?: throw AssertionError("应报告错误")
        val failure = wanFailure(error)
        assertTrue("期待 ${expected.simpleName}，实际 ${failure.javaClass.simpleName}", expected.isInstance(failure))
    }

    @Test
    fun shortProjectPageRetriesExpiredSecondPageWithoutSkippingItsWireCursor() {
        MockWebServer().use { server ->
            val base = server.url("/").toString()
            val client = WanClient(WanEndpointApi(WanGateway.create(base)), testStorage(), base)
            val key = PageKey(Feed.PROJECTS, id = 294)
            server.enqueue(MockResponse().setBody(envelope(page())))
            server.enqueue(MockResponse().setBody("""{"data":null,"errorCode":-1001,"errorMsg":"会话过期"}"""))
            server.enqueue(MockResponse().setBody(envelope(page("", true))))
            val first = runBlocking { client.page(key, key.feed.start) }
            assertEquals(1, first.items.size)
            assertFalse(first.over)
            assertEquals(2, first.next)
            fails(WanFailure.LoginRequired::class.java) { runBlocking { client.page(key, first.next) } }
            assertEquals(FeedPage(emptyList(), 3, true), runBlocking { client.page(key, first.next) })
            for (number in listOf(1, 2, 2)) {
                assertEquals("/project/list/$number/json?cid=294", server.takeRequest().path)
            }
        }
    }

    @Test
    fun successEnvelopeUnwrapsArticleAndAdvancesPage() = withResponse(envelope(page())) { repository, server ->
        val result = runBlocking { repository.page(Channel.HOME, 0, null) }
        assertEquals(7, result.items.single().id)
        assertEquals("标题", result.items.single().title)
        assertEquals(1, result.nextPage)
        assertFalse(result.over)
        assertEquals("/article/list/0/json", server.takeRequest().path)
    }

    @Test
    fun businessErrorIsRecoverableFailure() = withResponse("""{"data":null,"errorCode":-1001,"errorMsg":"业务失败"}""") { repository, _ ->
        fails(WanFailure.LoginRequired::class.java) { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun htmlInsteadOfJsonIsFailure() = withResponse("<html>登录</html>") { repository, _ ->
        fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun serverErrorIsFailure() = withResponse("维护中", 503) { repository, _ ->
        fails(WanFailure.Http::class.java) { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun missingDataIsFailure() = withResponse("""{"errorCode":0,"errorMsg":""}""") { repository, _ ->
        fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun missingArticleListIsFailure() = withResponse(envelope("""{"over":false}""")) { repository, _ ->
        fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun missingPaginationFlagIsFailure() = withResponse(envelope("""{"datas":[]}""")) { repository, _ ->
        fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun changedTitleTypeIsFailure() = withResponse(envelope(page(row.replace("\"标题\"", "null")))) { repository, _ ->
        fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
    }

    @Test
    fun malformedRequiredFieldsCannotBecomeEmptyRows() {
        for (data in listOf(
            page("""{"id":7,"title":"缺少链接"}"""),
            page("""{"title":"缺少编号","link":"https://example.com"}"""),
            page("""{"id":7,"title":123,"link":"https://example.com"}"""),
            """{"datas":{},"over":true}""",
            """{"datas":[],"over":1}""",
        )) withResponse(envelope(data)) { repository, _ ->
            fails { runBlocking { repository.page(Channel.HOME, 0, null) } }
        }
        withResponse(envelope("""[{"id":1,"children":[]}]""")) { repository, _ ->
            fails { runBlocking { repository.categories(Channel.TREE) } }
        }
        withResponse(envelope("""[{"name":"无链接"}]""")) { repository, _ ->
            fails { runBlocking { repository.page(Channel.NAV, 0, null) } }
        }
    }

    @Test
    fun emptyLastPageRemainsSuccessful() = withResponse(envelope(page("", true))) { repository, _ ->
        val result = runBlocking { repository.page(Channel.HOME, 5, null) }
        assertTrue(result.items.isEmpty())
        assertTrue(result.over)
        assertEquals(6, result.nextPage)
    }

    @Test
    fun unsafeArticleLinksAreExcluded() = withResponse(envelope(page(row.replace("https://example.com/a", "javascript:alert(1)")))) { repository, _ ->
        val result = runBlocking { repository.page(Channel.HOME, 0, null) }
        assertTrue(result.items.isEmpty())
    }

    @Test
    fun projectFirstPageUsesOneBasedNumbering() = withResponse(envelope(page())) { repository, server ->
        runBlocking { repository.page(Channel.PROJECT, 0, 294) }
        assertEquals("/project/list/1/json?cid=294", server.takeRequest().path)
    }

    @Test
    fun navigationUsesAnonymousSiteList() = withResponse(envelope("""[{"id":9,"name":"网站","link":"https://example.com"}]""")) { repository, _ ->
        val result = runBlocking { repository.page(Channel.NAV, 0, null) }
        assertEquals("网站", result.items.single().title)
        assertTrue(result.over)
    }

    @Test
    fun navigationRetainsTwoLinksWithIndependentIdentity() = withResponse(envelope("""[{"id":9,"name":"网站一","link":"https://example.com/a"},{"id":10,"name":"网站二","link":"https://example.com/b"}]""")) { repository, _ ->
        val rows = runBlocking { repository.page(Channel.NAV, 0, null) }.items
        assertEquals(2, rows.size)
        assertEquals(2, rows.map(::articleIdentity).toSet().size)
        assertTrue(rows.all { internalArticleId(it) == null })
    }

    @Test
    fun repeatedNavigationLinkHasStableIdentity() = withResponse(envelope("""[{"id":9,"name":"网站一","link":"https://example.com/a"},{"id":10,"name":"网站别名","link":"https://example.com/a"}]""")) { repository, _ ->
        val rows = runBlocking { repository.page(Channel.NAV, 0, null) }.items
        assertEquals(2, rows.size)
        assertEquals(1, rows.map(::articleIdentity).toSet().size)
    }

    @Test
    fun categoriesRetainChildren() = withResponse(envelope("""[{"id":1,"name":"体系","children":[{"id":2,"name":"子类"}]}]""")) { repository, _ ->
        assertEquals(2, runBlocking { repository.categories(Channel.TREE) }.single().children.single().id)
    }

    @Test
    fun validUrlsRequireWebHostWithoutUserInfo() {
        assertTrue(safeWebUrl("https://example.com/a"))
        assertTrue(safeWebUrl("http://example.com"))
        listOf("file:///etc/passwd", "intent://foo", "https://user@example.com", "https:", "").forEach { assertFalse(it, safeWebUrl(it)) }
    }
}
