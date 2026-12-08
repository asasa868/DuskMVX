package com.example.duskmvx.wanandroid.core

import android.content.Context
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.lzq.dawn.DawnBridge
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InterruptedIOException
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED

/** 第三轮回归覆盖身份持久化、会话续做与独立账户读取。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], manifest=Config.NONE)
class WanThirdReviewTest {
    private val calls=mutableListOf<Pair<String,List<Any?>>>()
    private fun json(text:String)=JsonParser.parseString(text)
    private var respond:suspend (String,List<Any?>)->JsonElement?={name,_->json(when(name){
        "login"->"""{"id":100,"collectIds":[]}"""
        "userInfo"->"""{"userInfo":{"id":99,"collectIds":[7]}}"""
        "coinInfo"->"{}"
        "unreadCount"->"0"
        "addCollection"->"""{"id":567}"""
        "collections","articles"->"""{"datas":[],"over":true}"""
        "top"->"""[{"id":7,"title":"置顶","link":"https://wanandroid.com/blog/show/3956","collect":true}]"""
        "collect","uncollect","uncollectOrigin","logout"->"null"
        else->"[]"
    })}
    private fun model():WanViewModel {
        val app=RuntimeEnvironment.getApplication() as android.app.Application
        DawnBridge.init(app)
        val prefs=app.getSharedPreferences(java.util.UUID.randomUUID().toString(),Context.MODE_PRIVATE)
        val api=Proxy.newProxyInstance(WanApi::class.java.classLoader,arrayOf(WanApi::class.java)){_,method,args->
            val values=args.orEmpty().dropLast(1);calls+=method.name to values
            @Suppress("UNCHECKED_CAST")
            val continuation=args!!.last() as Continuation<JsonElement?>
            val work:suspend ()->JsonElement?={respond(method.name,values)}
            work.startCoroutine(continuation)
            COROUTINE_SUSPENDED
        } as WanApi
        return WanViewModel(WanClient(api,WanStorage(prefs).apply{saveUser(User(id=99))}),PersistentCookieJar(prefs))
    }
    private fun check(work:suspend TestScope.()->Unit)=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try{work()}finally{Dispatchers.resetMain()}
    }
    @Test fun collectedOfficialLinkCancelsRecordAndUndoAddsLink()=check {
        val model=model()
        val article=model.client.collectionArticle(json("""{"id":77,"originId":-1,"title":"轮播收藏","link":"https://www.wanandroid.com/blog/show/3352"}""").asJsonObject)
        model.favorite(article);advanceUntilIdle()
        assertEquals("uncollect" to listOf(77,-1),calls.last{it.first.startsWith("uncollect")})
        val undo=(model.pendingEffects.value.last().effect as WanEffect.Notice).undo!!
        model.undo(undo);advanceUntilIdle()
        assertTrue(calls.any{it.first=="addCollection"})
        assertFalse(calls.any{it.first=="collect" || it.first=="uncollectOrigin"})
    }
    @Test fun collectedArticleKeepsOriginIdForRecordCancellation()=check {
        val model=model()
        val article=model.client.collectionArticle(json("""{"id":77,"originId":3956,"title":"文章收藏","link":"https://juejin.cn/post/a"}""").asJsonObject)
        model.favorite(article);advanceUntilIdle()
        assertEquals("uncollect" to listOf(77,3956),calls.last{it.first.startsWith("uncollect")})
        model.undo((model.pendingEffects.value.last().effect as WanEffect.Notice).undo!!);advanceUntilIdle()
        assertTrue(calls.any{it=="collect" to listOf(3956)})
    }
    @Test fun externalHostArticleUsesResponseArticleId()=check {
        val model=model();val article=model.client.article(json("""{"id":32075,"title":"首页掘金文章","link":"https://juejin.cn/post/a"}""").asJsonObject)
        model.favorite(article);advanceUntilIdle()
        assertEquals("collect" to listOf(32075),calls.last())
        model.favorite(article);advanceUntilIdle()
        assertEquals("uncollectOrigin" to listOf(32075),calls.last())
    }
    @Test fun bannerHistoryAndReaderSerializationNeverInventArticleId()=check {
        val model=model();val article=Banner(77,"轮播",url="https://www.wanandroid.com/blog/show/3352").readerArticle()
        model.storage.rememberArticle(article)
        val gson=com.google.gson.Gson()
        val restored=gson.fromJson(gson.toJson(model.storage.history().single()),Article::class.java)
        assertNull(internalArticleId(restored))
        model.favorite(restored);advanceUntilIdle()
        assertEquals("addCollection",calls.last().first)
    }
    @Test fun historyKeepsTwoBannersAndWebsiteAsIndividuallyOpenableRows()=check {
        val model=model();val entries=listOf(Banner(1,"轮播一",url="https://example.com/a").readerArticle(),Banner(2,"轮播二",url="https://example.com/b").readerArticle(),Article.linkEntry("收藏网站","https://example.com/c"))
        entries.forEach(model.storage::rememberArticle)
        val key=PageKey(Feed.HISTORY);model.enter(key);advanceUntilIdle()
        val rows=model.state.value.pages.getValue(key).items
        assertEquals(3,rows.size)
        assertEquals(entries.map{it.link}.toSet(),rows.map{model.client.article(it).link}.toSet())
        assertEquals(3,rows.map(::rowIdentity).toSet().size)
    }
    @Test fun reopeningSameLinkKeepsOnlyItsMostRecentSummary()=check {
        val model=model();val article=Article.linkEntry("第一次","https://example.com/a")
        model.storage.rememberArticle(article);model.storage.rememberArticle(article.copy(title="第二次"))
        val key=PageKey(Feed.HISTORY);model.enter(key);advanceUntilIdle()
        assertEquals("第二次",model.client.article(model.state.value.pages.getValue(key).items.single()).title)
    }
    @Test fun historyDoesNotConfuseCollectionRecordIdWithArticleId()=check {
        val model=model()
        model.storage.rememberArticle(model.client.collectionArticle(json("""{"id":77,"originId":-1,"title":"收藏链接","link":"https://example.com/link"}""").asJsonObject))
        model.storage.rememberArticle(Article(77,"文章","https://example.com/article"))
        val key=PageKey(Feed.HISTORY);model.enter(key);advanceUntilIdle()
        assertEquals(2,model.state.value.pages.getValue(key).items.size)
    }
    @Test fun expiredCancellationReplaysCancellationAfterLogin()=check {
        val model=model();val article=Article(7,"已收藏文章","https://wanandroid.com/a",collect=true)
        var expired=true;val fallback=respond
        respond={name,args->if(name=="uncollectOrigin" && expired)throw WanFailure.LoginRequired else fallback(name,args)}
        model.favorite(article);advanceUntilIdle();assertEquals(0,model.storage.user.value.id)
        expired=false;calls.clear();model.login("读者","口令",null){};advanceUntilIdle()
        assertTrue(calls.any{it=="uncollectOrigin" to listOf(7)})
        assertFalse(calls.any{it.first=="collect"});assertFalse(model.isFavorite(article))
    }
    @Test fun guestFavoriteReplaysCollectionAfterLogin()=check {
        val model=model();model.storage.saveUser(User());val article=Article(8,"新收藏文章","https://juejin.cn/post/b")
        model.favorite(article);advanceUntilIdle();assertFalse(calls.any{it.first=="collect"})
        model.login("读者","口令",null){};advanceUntilIdle()
        assertTrue(calls.any{it=="collect" to listOf(8)});assertTrue(model.isFavorite(article))
    }
    @Test fun refreshReplacesTrueSnapshotWithFalse()=check {
        val model=model();val fallback=respond;var selected=true
        respond={name,args->if(name=="articles")json("""{"datas":[{"id":9,"title":"文章","link":"https://example.com/snapshot","collect":$selected}],"over":true}""")else fallback(name,args)}
        val key=PageKey(Feed.ARTICLES);val article=Article(9,"文章","https://example.com/snapshot")
        model.refresh(key);advanceUntilIdle();assertTrue(model.isFavorite(article))
        selected=false;model.refresh(key);advanceUntilIdle();assertFalse(model.isFavorite(article))
    }
    @Test fun refreshingOneLinkPreservesUnrelatedSnapshots()=check {
        val model=model();val fallback=respond;var selected=true
        respond={name,args->when(name){"articles"->json("""{"datas":[{"id":9,"title":"文章","link":"https://example.com/snapshot","collect":$selected}],"over":true}""");else->fallback(name,args)}}
        model.homeExtras();model.refresh(PageKey(Feed.ARTICLES));advanceUntilIdle()
        selected=false;model.refresh(PageKey(Feed.ARTICLES));advanceUntilIdle()
        assertTrue(model.isFavorite(model.state.value.top.single()))
    }
    @Test fun sessionExpiryCancelsActionSoNextLoginIsNotSilentlyIgnored()=check {
        val model=model();var lateWrite=false
        model.action{delay(10000);lateWrite=true};runCurrent()
        val fallback=respond;respond={name,args->if(name=="userInfo")throw WanFailure.LoginRequired else fallback(name,args)}
        model.account();runCurrent();assertEquals(0,model.storage.user.value.id)
        respond=fallback;model.login("读者","口令",null){};advanceUntilIdle()
        assertTrue(calls.any{it.first=="login"});assertFalse(lateWrite)
    }
    @Test fun competingLoginReportsBusyThenWorksAfterActionCompletes()=check {
        val model=model();model.action{delay(1000)};runCurrent()
        model.login("读者","口令",null){};runCurrent()
        assertTrue(model.pendingEffects.value.any{(it.effect as? WanEffect.Notice)?.text?.contains("操作正在进行")==true})
        advanceUntilIdle();model.login("读者","口令",null){};advanceUntilIdle()
        assertEquals(1,calls.count{it.first=="login"})
    }
    @Test fun offlineLogoutEndsLocallyWithoutFailureNotice()=check {
        val model=model();val fallback=respond
        respond={name,args->if(name=="logout")throw IOException("离线")else fallback(name,args)}
        model.logout();advanceUntilIdle()
        assertEquals(0,model.storage.user.value.id);assertFalse(model.state.value.loggingOut)
        assertFalse(model.pendingEffects.value.any{it.effect is WanEffect.Notice})
    }
    @Test fun successfulLogoutAlsoClearsLocalSession()=check {
        val model=model();model.logout();advanceUntilIdle()
        assertEquals(0,model.storage.user.value.id);assertTrue(calls.any{it.first=="logout"})
    }
    @Test fun coinFailureDoesNotHideUserCollectionsOrUnreadCount()=check {
        val model=model();val fallback=respond
        respond={name,args->when(name){"coinInfo"->throw IOException("积分暂时不可用");"unreadCount"->json("3");else->fallback(name,args)}}
        model.account();advanceUntilIdle()
        assertEquals(setOf(7),model.state.value.collected);assertEquals(3,model.state.value.unread)
    }
    @Test fun unreadFailureDoesNotHideCoinOrUserCollections()=check {
        val model=model();val fallback=respond
        respond={name,args->when(name){"coinInfo"->json("""{"coinCount":123}""");"unreadCount"->throw IOException("消息暂时不可用");else->fallback(name,args)}}
        model.account();advanceUntilIdle()
        assertEquals(setOf(7),model.state.value.collected);assertEquals(123,model.state.value.coin.coinCount)
    }
}
