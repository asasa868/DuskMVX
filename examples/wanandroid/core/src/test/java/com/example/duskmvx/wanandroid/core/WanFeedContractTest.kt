/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:07
 * @version 2.11.3
 * @description: 生产列表与旧仓库的网络契约回归
 *
 * 通过本地服务核对请求与解析结果，分别锁定两种页码和摘要策略。
 */
package com.example.duskmvx.wanandroid.core

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 列表走与应用相同的接口装配，旧仓库复用同一网关。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanFeedContractTest {
    private val row = """{"id":7,"title":"标题","link":"https://example.com/a","author":"作者","shareUser":"分享者"}"""
    private val shortPage = """{"datas":[$row],"size":20,"curPage":1,"over":false}"""
    private val lastPage = """{"datas":[],"over":true}"""

    private fun withServer(block: suspend MockWebServer.(WanClient, ArticleRepository) -> Unit) {
        MockWebServer().use { server ->
            val baseUrl = server.url("/").toString()
            val gateway = WanGateway.create(baseUrl)
            val client = WanClient(WanEndpointApi(gateway), testStorage(), baseUrl)
            runBlocking { server.block(client, WanRepository(gateway)) }
        }
    }

    private fun MockWebServer.reply(data: String, code: Int = 0, message: String = "") {
        enqueue(MockResponse().setBody("""{"data":$data,"errorCode":$code,"errorMsg":"$message"}"""))
    }

    private fun MockWebServer.expectGet(path: String) {
        val request = checkNotNull(takeRequest(2, TimeUnit.SECONDS)) { "缺少请求 $path" }
        assertEquals("GET", request.method)
        assertEquals(path, request.path)
    }

    @Test
    fun shortHomePageContinuesFromZeroUntilEmptyLastPage() = withServer { client, _ ->
        reply(shortPage)
        reply(lastPage)
        val key = PageKey(Feed.HOME)

        val first = client.page(key, key.feed.start)
        expectGet("/article/list/0/json")
        assertEquals(7, (first.items.single() as Article).id)
        assertNull(first.header)
        assertFalse(first.over)
        assertEquals(1, first.next)
        val last = client.page(key, first.next)
        expectGet("/article/list/1/json")
        assertEquals(FeedPage(emptyList(), 2, true), last)
    }

    @Test
    fun questionsUseOneBasedWirePagesAndKeepEachCallersCursor() = withServer { client, repository ->
        repeat(2) { reply(shortPage) }
        repeat(2) { reply(lastPage) }
        val key = PageKey(Feed.QA)

        val first = client.page(key, key.feed.start)
        val legacy = repository.page(Channel.QA, 0, null)
        repeat(2) { expectGet("/wenda/list/1/json") }
        assertEquals(first.items, legacy.items)
        assertEquals("作者", legacy.items.single().author)
        assertFalse(first.over)
        assertFalse(legacy.over)
        assertEquals(2, first.next)
        assertEquals(1, legacy.nextPage)
        assertTrue(client.page(key, first.next).over)
        assertTrue(repository.page(Channel.QA, legacy.nextPage, null).over)
        repeat(2) { expectGet("/wenda/list/2/json") }
    }

    @Test
    fun chapterRowsStayRawInFeedAndOnlySafeSummariesReachRepository() = withServer { client, repository ->
        val blank = """{"id":8,"title":"回退","link":"http://example.com","author":" ","shareUser":"分享者","chapterName":"章节"}"""
        val unsafe = """{"id":9,"title":"非法","link":"https://user@example.com"}"""
        repeat(2) { reply("""{"datas":[$row,$blank,$unsafe],"over":false}""") }

        val feed = client.page(PageKey(Feed.ARTICLES, id = 42), 3)
        val legacy = repository.page(Channel.TREE, 3, 42)
        repeat(2) { expectGet("/article/list/3/json?cid=42") }
        val rows = feed.items.map { it as Article }
        assertEquals(listOf(7, 8, 9), rows.map { it.id })
        assertEquals(" ", rows[1].author)
        assertEquals("", rows[1].category)
        assertEquals("章节", rows[1].chapterName)
        assertEquals(listOf(rows[0], rows[1].copy(author = "分享者", category = "章节")), legacy.items)
        assertEquals(4, legacy.nextPage)
        assertFalse(legacy.over)
    }

    @Test
    fun categoryFiltersKeepExplicitLegacyZeroAndOptionalFeedQueries() = withServer { client, repository ->
        repeat(4) { reply(lastPage) }
        client.page(PageKey(Feed.ARTICLES, query = "a & b", order = 2), 0)
        expectGet("/article/list/0/json?author=a%20%26%20b&order_type=2")
        repository.page(Channel.HOME, 0, 0)
        expectGet("/article/list/0/json?cid=0")
        client.page(PageKey(Feed.PROJECTS, id = 12), Feed.PROJECTS.start)
        repository.page(Channel.PROJECT, 0, 12)
        repeat(2) { expectGet("/project/list/1/json?cid=12") }
    }

    @Test
    fun projectTreeKeepsNestedCategoriesInBothModels() = withServer { client, repository ->
        repeat(2) { reply("""[{"id":1,"name":"项目","children":[{"id":2,"name":"子类"}]}]""") }
        val tree = client.page(PageKey(Feed.PROJECT_TREE), 0)
        assertEquals(Chapter(1, "项目", children = listOf(Chapter(2, "子类"))), tree.items.single())
        assertTrue(tree.over)
        assertEquals(listOf(Category(1, "项目", listOf(Category(2, "子类")))), repository.categories(Channel.PROJECT))
        repeat(2) { expectGet("/project/tree/json") }
    }

    @Test
    fun friendFeedKeepsSitesWhileLegacyNavigationFiltersAndCreatesLinkEntries() = withServer { client, repository ->
        val valid = """{"id":8,"name":"站点","link":"https://example.com"}"""
        val invalid = """{"id":9,"name":"无效","link":"javascript:alert(1)"}"""
        repeat(2) { reply("[$valid,$invalid]") }

        val sites = client.page(PageKey(Feed.FRIENDS), 0)
        val navigation = repository.page(Channel.NAV, 4, null)
        repeat(2) { expectGet("/friend/json") }
        assertEquals(listOf(8, 9), sites.items.map { (it as Friend).id })
        assertTrue(sites.over)
        val link = Article.linkEntry("站点", "https://example.com").copy(category = "常用网站")
        assertEquals(ArticlePage(listOf(link), 1, true), navigation)
    }

    @Test
    fun searchPostsEncodedKeywordWithFormContentType() = withServer { client, _ ->
        reply(shortPage)
        val key = PageKey(Feed.SEARCH, query = "问答 &+")
        val page = client.page(key, key.feed.start)

        val request = checkNotNull(takeRequest(2, TimeUnit.SECONDS))
        assertEquals("POST", request.method)
        assertEquals("/article/query/0/json", request.path)
        assertEquals("application/x-www-form-urlencoded", request.getHeader("Content-Type"))
        assertEquals("k=问答 &+", java.net.URLDecoder.decode(request.body.readUtf8(), "UTF-8"))
        assertEquals(7, (page.items.single() as Article).id)
        assertFalse(page.over)
    }

    @Test
    fun sharedArticlesKeepCoinHeaderAndNestedPagination() = withServer { client, _ ->
        reply("""{"coinInfo":{"userId":17,"coinCount":21},"shareArticles":$shortPage}""")
        val page = client.page(PageKey(Feed.SHARES, id = 17), Feed.SHARES.start)
        expectGet("/user/17/share_articles/1/json")
        assertEquals(CoinInfo(userId = 17, coinCount = 21), page.header)
        assertEquals(7, (page.items.single() as Article).id)
        assertEquals(2, page.next)
        assertFalse(page.over)
    }

    @Test
    fun nullOrIncompleteSuccessIsParseFailureButEmptyNonTerminalPageCanContinue() = withServer { client, _ ->
        val key = PageKey(Feed.HOME)
        for (data in listOf("null", """{"datas":[]}""", """{"over":false}""")) {
            reply(data)
            assertEquals(WanFailure.Parse, runCatching { client.page(key, 0) }.exceptionOrNull())
        }
        reply("""{"datas":[],"over":false}""")
        assertEquals(FeedPage(emptyList(), 1, false), client.page(key, 0))
    }

    @Test
    fun businessFailureAndExpiredSessionKeepDistinctMappings() = withServer { client, _ ->
        reply("null", -42, "暂不可用")
        reply("null", -1001, "请登录")
        val business = runCatching { client.page(PageKey(Feed.QA), 1) }.exceptionOrNull()
        val expired = runCatching { client.page(PageKey(Feed.COLLECTIONS), 0) }.exceptionOrNull()
        expectGet("/wenda/list/1/json")
        expectGet("/lg/collect/list/0/json")
        assertEquals(WanFailure.Business(-42, "暂不可用"), business)
        assertEquals(WanFailure.LoginRequired, expired)
    }
}
