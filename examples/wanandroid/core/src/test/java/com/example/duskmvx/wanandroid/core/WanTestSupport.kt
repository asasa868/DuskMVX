/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 示例单元测试装配
 *
 * 分页夹具只接收页面身份与页码，挂起与取消沿用调用者的协程上下文。
 * 会话和收藏回归保留原有调用记录，未装配的请求禁止出网。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import retrofit2.Retrofit

/** 把业务夹具装入与生产服务相同的结果。 */
internal fun <T> success(value: T) = DuskHttpResult.Success(value)

/** 分页夹具显式声明是否到达末页。 */
internal fun articlePage(over: Boolean, vararg articles: Article) =
    success(PageBean(datas = articles.toList(), over = over))

/** 分页并发测试只需提供文章页，无须识别方法名或参数位置。 */
internal fun interface TestArticleFeed {
    suspend fun load(key: PageKey, page: Int): DuskHttpResult<PageBean<Article>>
}

/** 只为未覆盖的方法提供默认委托，禁止发出网络请求。 */
private val offlineApi by lazy {
    Retrofit.Builder()
        .baseUrl("http://127.0.0.1/")
        .callFactory { error("未装配的测试请求：${it.url.encodedPath}") }
        .build()
        .create(WanApi::class.java)
}

/** 兼容原有会话和收藏夹具，直接调用挂起函数，不改变调用方的调度顺序。 */
internal fun fakeWanApi(
    calls: MutableList<Pair<String, List<Any?>>>,
    respond: suspend (String, List<Any?>) -> DuskHttpResult<*>,
): WanApi = LegacyWanApi(calls, respond)

private class LegacyWanApi(
    private val calls: MutableList<Pair<String, List<Any?>>>,
    private val respond: suspend (String, List<Any?>) -> DuskHttpResult<*>,
) : WanApi by offlineApi {
    private suspend inline fun <reified T> call(name: String, vararg args: Any?): DuskHttpResult<T> {
        val values = args.toList()
        calls += name to values
        return when (val result = respond(name, values)) {
            is DuskHttpResult.Success -> success(result.value as T)
            is DuskHttpResult.ApiFailure -> result
            is DuskHttpResult.Failure -> result
            is DuskHttpResult.NetworkFailure -> result
            is DuskHttpResult.SerializationFailure -> result
        }
    }

    override suspend fun articles(page: Int, cid: Int?, author: String?, order: Int?) =
        call<PageBean<Article>>("articles", page, cid, author, order)
    override suspend fun questions(page: Int) = call<PageBean<Article>>("questions", page)
    override suspend fun search(page: Int, keyword: String) = call<PageBean<Article>>("search", page, keyword)
    override suspend fun wxArticles(id: Int, page: Int, keyword: String?) = call<PageBean<Article>>("wxArticles", id, page, keyword)
    override suspend fun square(page: Int) = call<PageBean<Article>>("square", page)
    override suspend fun collections(page: Int) = call<PageBean<Article>>("collections", page)
    override suspend fun banners() = call<List<Banner>>("banners")
    override suspend fun top() = call<List<Article>>("top")
    override suspend fun popularQuestions() = call<List<Article>>("popularQuestions")
    override suspend fun hotkeys() = call<List<HotKey>>("hotkeys")
    override suspend fun userInfo() = call<UserInfo>("userInfo")
    override suspend fun coinInfo() = call<CoinInfo>("coinInfo")
    override suspend fun unreadCount() = call<Int>("unreadCount")
    override suspend fun login(username: String, password: String) = call<User>("login", username, password)
    override suspend fun logout() = call<Unit?>("logout")
    override suspend fun collect(id: Int) = call<Unit?>("collect", id)
    override suspend fun uncollectOrigin(id: Int) = call<Unit?>("uncollectOrigin", id)
    override suspend fun uncollect(id: Int, originId: Int) = call<Unit?>("uncollect", id, originId)
    override suspend fun addCollection(title: String, author: String, link: String) =
        call<CollectionReceipt>("addCollection", title, author, link)
}

/** 首页附加列表仍参与调用计数，分页响应独立交给窄数据源。 */
internal fun feedModel(
    calls: MutableList<Pair<PageKey, Int>>,
    extras: MutableList<String>,
    source: TestArticleFeed,
): WanViewModel {
    val api = object : WanApi by offlineApi {
        private suspend fun load(key: PageKey, page: Int): DuskHttpResult<PageBean<Article>> {
            calls += key to page
            return source.load(key, page)
        }

        override suspend fun articles(page: Int, cid: Int?, author: String?, order: Int?) = load(PageKey(Feed.HOME), page)
        override suspend fun questions(page: Int) = load(PageKey(Feed.QA), page)
        override suspend fun search(page: Int, keyword: String) = load(PageKey(Feed.SEARCH, query = keyword), page)
        override suspend fun wxArticles(id: Int, page: Int, keyword: String?) = load(PageKey(Feed.WX, id, keyword.orEmpty()), page)
        override suspend fun banners() = success(emptyList<Banner>()).also { extras += "banners" }
        override suspend fun top() = success(emptyList<Article>()).also { extras += "top" }
        override suspend fun popularQuestions() = success(emptyList<Article>()).also { extras += "popularQuestions" }
    }
    val storage = testStorage().apply { saveUser(User(id = 99)) }
    return WanViewModel(WanClient(api, storage), testCookies())
}

/** 内存存储装配的本地快照，落盘在非受限调度器上同步完成。 */
internal fun testStorage(store: KeyValueStore = FakeKeyValueStore()): WanStorage =
    WanStorage(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

/** 内存存储装配的会话容器。 */
internal fun testCookies(
    store: KeyValueStore = FakeKeyValueStore(),
    now: () -> Long = System::currentTimeMillis,
): DuskCookieJar = DuskCookieJar(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), now)

/** 模型装配：登录用户、内存存储与假接口。 */
internal fun testModel(
    calls: MutableList<Pair<String, List<Any?>>>,
    user: User = User(id = 99),
    respond: suspend (String, List<Any?>) -> DuskHttpResult<*>,
): WanViewModel {
    val storage = testStorage().apply { saveUser(user) }
    return WanViewModel(WanClient(fakeWanApi(calls, respond), storage), testCookies())
}
