/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 14:44
 * @version 2.11.3
 * @description 原文抓取结果的内容有效性回归
 *
 * 受控服务分别返回验证页、登录页、错误页、空壳页与合法文章，覆盖不写入缓存、
 * 有效缓存不被覆盖、旧缓存里的无效正文被丢弃，以及讨论验证或登录的正常文章不被误伤。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 原文内容校验：只有可阅读的文章才进入离线缓存。 */
class WanArticleContentTest {
    private val title = "Android 离线阅读缓存实践"

    @Test
    fun matchingArticleMetadataDoesNotOverrideAnActiveChallenge() {
        val html = challengePage.replace("<title>", "<meta property=\"og:title\" content=\"$title\"><title>")

        assertEquals(WanArticleProblem.VERIFICATION, articleContentProblem(html, title))
    }

    /** 十二月二十八日采集的四份公开响应，只保留判定所需片段。来源和状态码在交付报告中。 */
    @Test
    fun capturedPagesRejectInterceptionsAndKeepTheTechnicalArticle() = runTest {
        val captured = listOf(
            """<title>Just a moment...</title><noscript><div class="h2"><span id="challenge-error-text">Enable JavaScript and cookies to continue</span></div></noscript>""" to WanArticleProblem.VERIFICATION,
            """<title>Sign in to GitHub · GitHub</title><h1 class="authFormHeaderTitle__oGeDKl">Sign in to GitHub</h1><input type="password" name="password" id="password" class="form-control form-control js-password-field" autocomplete="current-password" required="required" />""" to WanArticleProblem.LOGIN,
            """<title>404: not found</title><div id="content"><h2>404: not found</h2></div>""" to WanArticleProblem.ERROR_PAGE,
        )
        val html = """<title>RFC 9110: HTTP Semantics</title><h1 id="title">HTTP Semantics</h1><p id="section-1.1-1">The Hypertext Transfer Protocol (HTTP) is a family of stateless, application-level, request/response protocols that share a generic interface</p>"""
        val article = Article(1, "HTTP Semantics", "https://www.rfc-editor.org/rfc/rfc9110.html")
        val store = FakeKeyValueStore()
        val cache = WanArticleCache(store, article)
        val valid = CachedArticle(article.link, article.title, html)
        cache.write(valid, 1L)
        val initial = store.values.value.toMap()
        for ((body, expected) in captured) {
            val failure = runCatching { cache.write(valid.copy(html = body), 2L) }.exceptionOrNull()
            assertEquals(expected, failure?.articleProblem())
            assertEquals(initial, store.values.value)
            assertEquals(html, cache.read()?.data?.html)
        }
        assertEquals(WanArticleProblem.EMPTY, articleContentProblem("<div hidden>隐藏正文</div>", title))
        assertTrue(runCatching { cache.write(valid.copy(link = article.link + "?other"), 3L) }.isFailure)
        assertEquals(initial, store.values.value)
    }

    @Test
    fun exactSiteRuleOnlyRelaxesWeakCopyInsideAVisibleBody() {
        val sites = WanArticleSites(mapOf("news.example" to WanArticleSiteRule("body")))
        val rule = requireNotNull(sites.rule("https://news.example/42"))
        for (link in listOf("http://news.example/42", "https://news.example.evil/42", "https://news.example:444/42", "https://user@news.example/42")) {
            assertNull(sites.rule(link))
        }
        val body = "分析人机验证的工作流程，完成验证后页面返回文章。".repeat(5)
        val html = """<article id="body">$body</article>"""
        assertEquals(WanArticleProblem.VERIFICATION, articleContentProblem(html, title))
        assertEquals(html, html.validateArticleContent(title, rule))
        assertTrue(runCatching { html.replace("<article", "<article hidden").validateArticleContent(title, rule) }.isFailure)
        assertTrue(runCatching { (loginPage + html).validateArticleContent(title, rule) }.isFailure)
        assertTrue(runCatching { (challengePage + html).validateArticleContent(title, rule) }.isFailure)
    }

    @Test
    fun verifiedBackfillRequiresTheSamePageAndProtectsThePreviousSnapshot() = runTest {
        val store = FakeKeyValueStore()
        val clock = FakeDuskClock(1500L)
        val article = Article(42, title, "https://mp.weixin.qq.com/s/42")
        val body = """<title>$title</title><div id="js_content">""" + "正文内容。".repeat(30) + "</div>"
        val snapshot = CachedArticle(article.link, title, body)
        suspend fun submit(candidate: CachedArticle?) = backfillVerifiedArticle(article, { candidate }, store, clock)
        assertTrue(submit(snapshot))
        assertEquals(body, WanArticleCache(store, article).read()?.data?.html)
        val previous = store.values.value.toMap()
        assertTrue(!submit(null))
        assertTrue(!submit(snapshot.copy(link = article.link + "?other")))
        assertTrue(!submit(snapshot.copy(html = body.replace(title, "另一篇文章"))))
        assertTrue(!submit(snapshot.copy(html = challengePage)))
        assertTrue(runCatching { submit(snapshot.copy(html = loginPage + body)) }.isFailure)
        assertTrue(runCatching { submit(snapshot.copy(html = "大".repeat(WAN_ARTICLE_MAX_BYTES / 3 + 1))) }.isFailure)
        assertTrue(!backfillVerifiedArticle(article.copy(link = "https://other.example/42"), { error("未允许的站点不得取快照") }, store, clock))
        assertEquals(previous, store.values.value)
    }

    /** 公众号对非浏览器请求返回的验证页：标题为空，正文只有一句提示和一个验证按钮。 */
    private val verificationPage = """
        <!DOCTYPE html>
        <html>
            <head>
                <meta charset="utf-8">
                <title></title>
                <script>setTimeout(() => { document.title === '' && (document.title = '公众平台'); }, 1000);</script>
                <link rel="stylesheet" href="//res.example.com/style/page/secitptpage/verify82c938.css" media="all">
            </head>
            <body>
                <div class="weui-msg">
                    <h2 class="weui-msg__title">环境异常</h2>
                    <p class="weui-msg__desc">当前环境异常，完成验证后即可继续访问。</p>
                    <a class="weui-btn" id="js_verify">去验证</a>
                </div>
                <span style="display:none">视频</span>
                <span style="display:none">小程序</span>
                <script src="//res.example.com/lib/wa-helper.min.js"></script>
            </body>
        </html>
    """.trimIndent()

    /** 人机验证托管服务的等待页：标题和正文都在要求完成浏览器校验。 */
    private val challengePage = """
        <!DOCTYPE html>
        <html>
            <head><title>Just a moment...</title><script src="/cdn-cgi/challenge-platform/h/b/orchestrate/jsch/v1"></script></head>
            <body>
                <div class="main-content"><h2>Checking your browser before accessing example.com.</h2><p>This process is automatic. Your browser will redirect to your requested content shortly.</p></div>
                <div id="footer">Why am I seeing this page? DDoS protection by Cloudflare</div>
            </body>
        </html>
    """.trimIndent()

    /** 站点的独立登录页。 */
    private val loginPage = """
        <!DOCTYPE html>
        <html lang="zh">
            <head><title>登录 - 示例社区</title></head>
            <body>
                <div class="login-panel">
                    <h1>账号登录</h1>
                    <form action="/login" method="post">
                        <input type="text" name="username" placeholder="请输入用户名" />
                        <input type="password" name="password" placeholder="请输入密码" />
                        <button type="submit">登录</button>
                    </form>
                    <a href="/register">去注册</a> <a href="/reset">忘记密码？</a>
                </div>
            </body>
        </html>
    """.trimIndent()

    /** 服务器以 200 返回的软 404 页。 */
    private val errorPage = """
        <html>
            <head><title>404 Not Found</title></head>
            <body><center><h1>404 Not Found</h1></center><hr><center>nginx/1.24.0</center></body>
        </html>
    """.trimIndent()

    /** 只靠脚本渲染的页面外壳：提示文字都在脚本或不渲染的降级内容里，没有可读正文。 */
    private val shellPage = """
        <!DOCTYPE html>
        <html>
            <head><meta charset="utf-8"><title></title><link rel="stylesheet" href="/static/css/app.css"></head>
            <body><noscript><strong>请启用 JavaScript 后查看正文，环境异常时请完成安全验证。</strong></noscript><div id="app"></div><script src="/static/js/app.js"></script><script>window.__INITIAL_STATE__ = {title: "环境异常"};</script></body>
        </html>
    """.trimIndent()

    /** 一篇结构完整的文章页。 */
    private fun page(body: String, pageTitle: String = "$title - 示例博客") = """
        <!DOCTYPE html>
        <html lang="zh">
            <head><meta charset="utf-8"><title>$pageTitle</title></head>
            <body>
                <article><h1>$title</h1><p class="author">作者：暮光</p><p>$body</p></article>
                <div class="footer">© 示例博客</div>
            </body>
        </html>
    """.trimIndent()

    /** 登录与注册弹层排在正文前，平时只靠外链样式隐藏；离线没有样式时表单直接外露。 */
    private fun loginWall(body: String) = """
        <!DOCTYPE html>
        <html>
            <head><title>$title - 玩安卓示例 - wanandroid.example</title><link rel="stylesheet" href="/resources/css/pc/dialog.css"></head>
            <body>
                <ul class="nav"><li><a href="/">首页</a></li><li><a href="/qa">问答</a></li><li><a href="/tools">工具</a></li></ul>
                <div class="dialog" id="login"><h1>登录</h1><form><input type="text" name="username" placeholder="请输入用户名" /><input type="password" name="password" placeholder="请输入密码" /></form><a href="/register">去注册</a> <a href="/reset">忘记密码？</a></div>
                $body
            </body>
        </html>
    """.trimIndent()

    private fun article(server: MockWebServer) = Article(7, title, server.url("/article").toString())

    private fun html(body: String) = MockResponse().setHeader("Content-Type", "text/html; charset=utf-8").setBody(body)

    private fun code(error: Throwable?): Int? = (error as? WanFailure.Business)?.code

    private fun legacyKey(article: Article) = "reader:" + Integer.toHexString(article.link.hashCode())

    /** 按旧版本的落盘格式直接写入一条缓存记录。 */
    private suspend fun seed(store: KeyValueStore, article: Article, html: String) {
        store.write(legacyKey(article), WanJson.encodeToString(CachedArticle.serializer(), CachedArticle(article.link, article.title, html)))
    }

    @Test
    fun unusablePagesAreRejectedWithoutRetryAndNeverCached() = runTest {
        val pages = listOf(verificationPage to VERIFICATION, challengePage to VERIFICATION, loginPage to LOGIN, errorPage to ERROR_PAGE, shellPage to EMPTY)
        for ((page, expected) in pages) {
            MockWebServer().use { server ->
                val store = FakeKeyValueStore()
                server.enqueue(html(page))

                val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article(server))
                resource.start(this).join()

                val state = resource.state.value
                assertNull("验证页、登录页、错误页和空壳页不得当作正文发布：$expected", state.data)
                assertEquals(expected, code(state.error))
                assertEquals("确定性失败只请求一次", 1, server.requestCount)
                assertTrue("无效结果不得写入缓存", store.values.value.keys.none { it.startsWith("reader:") })
            }
        }
    }

    @Test
    fun captchaOrLoginRedirectIsRejectedByLandingUrl() = runTest {
        MockWebServer().use { server ->
            val target = server.url("/article")
            val back = java.net.URLEncoder.encode(target.toString(), "UTF-8")
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/mp/wappoc_appmsgcaptcha?poc_token=abc&target_url=$back")))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=UTF-8").setBody(verificationPage))
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/user/login?redirect=$back")))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=UTF-8").setBody(loginPage))
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/verify?target=$back")))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=UTF-8").setBody(page("正文内容。".repeat(20))))
            val source = HttpArticleContentSource { OkHttpClient() }

            assertEquals(VERIFICATION, code(runCatching { source.fetch(target.toString()) }.exceptionOrNull()))
            assertEquals(LOGIN, code(runCatching { source.fetch(target.toString()) }.exceptionOrNull()))
            assertEquals("落到验证路径时即使返回的是合法文章的结构也不取", VERIFICATION, code(runCatching { source.fetch(target.toString()) }.exceptionOrNull()))
        }
    }

    @Test
    fun ordinaryRedirectIsFetchedNormally() = runTest {
        MockWebServer().use { server ->
            // 补斜杠、http 转 https 这类普通跳转：落地地址里只是带着 challenges、verify 这些词，并不是验证页。
            val body = page("正文内容。".repeat(20))
            server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", server.url("/coding-challenges/42/?from=verify")))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=UTF-8").setBody(body))
            val source = HttpArticleContentSource { OkHttpClient() }

            assertEquals(body, source.fetch(server.url("/coding-challenges/42").toString()))
        }
    }

    @Test
    fun nonHtmlResponseIsRejectedAsNotHtml() = runTest {
        MockWebServer().use { server ->
            val store = FakeKeyValueStore()
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json; charset=utf-8").setBody("""{"error":"forbidden","message":"please verify"}"""))

            val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article(server))
            resource.start(this).join()

            assertNull(resource.state.value.data)
            assertEquals(NOT_HTML, code(resource.state.value.error))
            assertTrue(store.values.value.keys.none { it.startsWith("reader:") })
        }
    }

    @Test
    fun serverErrorKeepsHttpFailureAndStaysOutOfCache() = runTest {
        MockWebServer().use { server ->
            val store = FakeKeyValueStore()
            repeat(3) { server.enqueue(MockResponse().setResponseCode(500).setBody(errorPage)) }

            val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article(server))
            resource.start(this).join()

            assertNull(resource.state.value.data)
            assertEquals(WanFailure.Http(500), resource.state.value.error)
            assertTrue(store.values.value.keys.none { it.startsWith("reader:") })
        }
    }

    @Test
    fun loginFormAheadOfTheBodyIsRejectedEvenWhenTitleMatches() = runTest {
        MockWebServer().use { server ->
            val store = FakeKeyValueStore()
            server.enqueue(html(loginWall("周刊收录了本周值得阅读的技术文章，按主题分为架构、语言与工具三个部分。".repeat(20))))

            val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article(server))
            resource.start(this).join()

            assertNull("离线时登录表单会排在正文前，这样的页面不能当作可读正文", resource.state.value.data)
            assertEquals(LOGIN, code(resource.state.value.error))
            assertTrue(store.values.value.keys.none { it.startsWith("reader:") })
        }
    }

    @Test
    fun hiddenOrTrailingLoginFormKeepsTheArticle() = runTest {
        val body = "先展示本地缓存的正文，再在后台刷新；刷新失败时继续保留上一次的有效正文。".repeat(40)
        val form = """<form><input type="text" name="username" /><input type="password" name="password" placeholder="请输入密码" /></form>"""
        val pages = listOf(
            "内联样式隐藏的登录弹层" to page("""<div class="dialog" style="display: none">$form</div>$body"""),
            "hidden 属性隐藏的登录弹层" to page("""<div class="dialog" hidden>$form</div>$body"""),
            "排在正文之后的登录弹层" to page("""$body<div class="dialog">$form<div>去注册</div></div>"""),
        )
        for ((reason, html) in pages) {
            val store = FakeKeyValueStore()
            val article = Article(7, title, "https://example.com/$reason")
            seed(store, article, html)

            assertEquals(reason, html, WanArticleCache(store, article).read()?.data?.html)
        }
    }

    @Test
    fun articlesAboutVerificationLoginOrErrorsAreNotMistakenForInterstitials() = runTest {
        val sentence = "滑块验证和人机验证的接入方式各不相同，登录态依赖 Cookie，验证失败时回到上一步。"
        val cases = listOf(
            KeepCase("标题以登录开头且与文章标题一致", "登录态与滑块验证的设计笔记", "登录态与滑块验证的设计笔记_社区博客", 6),
            KeepCase("页面标题不含文章标题但正文很长", "本周技术精选", "技术周刊 第 12 期 - 掘金", 40),
            KeepCase("标题以状态码开头且含转义字符和多余空格", "404 Not Found 页面该怎么设计", "404&nbsp; Not Found&nbsp;页面该怎么设计 | 某某博客", 0),
        )
        for ((index, entry) in cases.withIndex()) {
            val (reason, articleTitle, pageTitle, repeats) = entry
            val store = FakeKeyValueStore()
            val article = Article(7, articleTitle, "https://example.com/keep-$index")
            val html = page(if (repeats == 0) "正文很短，只提到一次 not found。" else sentence.repeat(repeats), pageTitle)
            seed(store, article, html)

            assertEquals(reason, html, WanArticleCache(store, article).read()?.data?.html)
        }
    }

    @Test
    fun validArticleIsCachedAndReadOfflineAfterRestart() = runTest {
        MockWebServer().use { server ->
            val store = FakeKeyValueStore()
            val html = page("缓存命中后先展示本地正文，再在后台刷新。")
            server.enqueue(html(html))
            val article = article(server)
            val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article)
            resource.start(this).join()

            assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
            assertEquals(html, resource.state.value.data?.html)
            assertNull(resource.state.value.error)

            // 进程重建后断网：新的读取器只能依靠持久化缓存，合法正文仍然可以离线读取。
            val restarted = WanArticleReader(store, { throw WanFailure.Offline }, FakeDuskClock(1_000L)).resource(article)
            restarted.start(this).join()

            assertEquals(OfflineDataSource.CACHE, restarted.state.value.source)
            assertEquals(html, restarted.state.value.data?.html)
            assertEquals(WanFailure.Offline, restarted.state.value.error)
        }
    }

    @Test
    fun blockedRefreshKeepsValidCachedBody() = runTest {
        val bad = listOf(
            verificationPage to VERIFICATION, challengePage to VERIFICATION, loginPage to LOGIN,
            loginWall("正文".repeat(300)) to LOGIN, errorPage to ERROR_PAGE, shellPage to EMPTY,
        )
        for ((page, expected) in bad) {
            MockWebServer().use { server ->
                val store = FakeKeyValueStore()
                val valid = page("第一次保存的有效正文。")
                server.enqueue(html(valid))
                server.enqueue(html(page))
                val article = article(server)
                val resource = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L)).resource(article)
                resource.start(this).join()
                val first = resource.state.value.data

                resource.refresh(this).join()

                val state = resource.state.value
                assertEquals("刷新拿到 $expected，必须保留上一次的有效正文", first, state.data?.copy(storedAtMillis = 0L))
                assertEquals(OfflineDataSource.CACHE, state.source)
                assertEquals(expected, code(state.error))
                assertEquals("磁盘上的有效缓存不得被覆盖", valid, WanArticleCache(store, article).read()?.data?.html)
                assertEquals("确定性失败不重试", 2, server.requestCount)
            }
        }
    }

    @Test
    fun invalidBodyInLegacyCacheIsDiscardedInsteadOfShown() = runTest {
        for ((page, expected) in listOf(verificationPage to VERIFICATION, loginPage to LOGIN, errorPage to ERROR_PAGE)) {
            val store = FakeKeyValueStore()
            val article = Article(7, title, "https://example.com/legacy")
            seed(store, article, page)

            assertNull("旧版本缓存的 $expected 读取时直接丢弃", WanArticleCache(store, article).read())
            assertNull(store.read(legacyKey(article)))

            val resource = WanArticleReader(store, { throw WanFailure.Offline }, FakeDuskClock(1_000L)).resource(article)
            resource.start(this).join()

            assertNull("离线回退不得把无效页面当正文发布", resource.state.value.data)
        }
    }

    @Test
    fun cacheWriteRefusesInvalidBody() = runTest {
        val pages = listOf(verificationPage to VERIFICATION, loginPage to LOGIN, errorPage to ERROR_PAGE, shellPage to EMPTY)
        for ((page, expected) in pages) {
            val store = FakeKeyValueStore()
            val article = Article(7, title, "https://example.com/write")

            val error = runCatching { WanArticleCache(store, article).write(CachedArticle(article.link, article.title, page), 1_000L) }.exceptionOrNull()

            assertEquals(expected, code(error))
            assertTrue(store.values.value.keys.none { it.startsWith("reader:") })
        }
    }

    private companion object {
        /** 不可用原因的错误码：与实现约定一致，-18001 保留给大小上限。 */
        const val NOT_HTML: Int = -18_002
        const val VERIFICATION: Int = -18_003
        const val LOGIN: Int = -18_004
        const val ERROR_PAGE: Int = -18_005
        const val EMPTY: Int = -18_006
    }
}

/** 不应被误判的正常文章：文章标题、页面标题与正文重复次数。 */
private data class KeepCase(val reason: String, val articleTitle: String, val pageTitle: String, val repeats: Int)
