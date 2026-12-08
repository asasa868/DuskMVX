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
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED

/** 收口回归覆盖繁忙撤销、首载恢复与旧版身份迁移。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], manifest=Config.NONE)
class WanFourthReviewTest {
    private val calls=mutableListOf<String>()
    private fun json(text:String)=JsonParser.parseString(text)
    private var respond:suspend (String)->JsonElement?={name->json(when(name){
        "login"->"""{"id":100,"collectIds":[]}"""
        "userInfo"->"""{"userInfo":{"id":100,"collectIds":[]}}"""
        "coinInfo"->"{}"
        "unreadCount"->"0"
        "square","articles"->"""{"datas":[{"id":7,"title":"公开内容","link":"https://example.com/a"}],"over":true}"""
        else->"[]"
    })}
    private fun preferences():android.content.SharedPreferences {
        val app=RuntimeEnvironment.getApplication() as android.app.Application
        DawnBridge.init(app)
        return app.getSharedPreferences(java.util.UUID.randomUUID().toString(),Context.MODE_PRIVATE)
    }
    private fun model():WanViewModel {
        val prefs=preferences()
        val api=Proxy.newProxyInstance(WanApi::class.java.classLoader,arrayOf(WanApi::class.java)){_,method,args->
            calls+=method.name
            @Suppress("UNCHECKED_CAST")
            val continuation=args!!.last() as Continuation<JsonElement?>
            val work:suspend ()->JsonElement?={respond(method.name)}
            work.startCoroutine(continuation);COROUTINE_SUSPENDED
        } as WanApi
        return WanViewModel(WanClient(api,WanStorage(prefs)),PersistentCookieJar(prefs))
    }
    private fun check(work:suspend TestScope.()->Unit)=runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try{work()}finally{Dispatchers.resetMain()}
    }
    @Test fun busyActionDoesNotDiscardUndo()=check {
        val model=model();val gate=CompletableDeferred<Unit>();var restored=false
        model.action{gate.await()};runCurrent();assertTrue(model.state.value.actionRunning)

        model.undo{restored=true};runCurrent()

        assertTrue("其他动作仍在途时撤销必须被接受",restored)
        assertTrue(model.state.value.actionRunning);gate.complete(Unit);advanceUntilIdle()
    }
    @Test fun undoFailureStillProducesFailureNotice()=check {
        val model=model();model.undo{throw WanFailure.Business(-1,"撤销失败，请重试")};advanceUntilIdle()
        assertTrue(model.pendingEffects.value.any{(it.effect as? WanEffect.Notice)?.text=="撤销失败，请重试"})
    }
    @Test fun rapidUndoRequestsAreBothRetainedAndRunSerially()=check {
        val model=model();val gate=CompletableDeferred<Unit>();val order=mutableListOf<Int>()
        model.undo{order+=1;gate.await();order+=2};runCurrent()
        model.undo{order+=3};runCurrent();assertEquals(listOf(1),order)
        gate.complete(Unit);advanceUntilIdle();assertEquals(listOf(1,2,3),order)
    }
    @Test fun sessionChangeCancelsQueuedAndRunningUndoWithoutLateNotice()=check {
        val model=model();val gate=CompletableDeferred<Unit>();var queued=false
        model.undo{gate.await()};model.undo{queued=true};runCurrent()
        model.login("读者","口令",null){};advanceUntilIdle();gate.complete(Unit);advanceUntilIdle()
        assertFalse(queued);assertEquals(100,model.storage.user.value.id)
        assertFalse(model.pendingEffects.value.any{it.effect is WanEffect.Notice})
    }
    @Test fun sessionChangeMakesUnfinishedPublicFirstLoadEligibleForImmediateReload()=check {
        val model=model();val key=PageKey(Feed.SQUARE);val gate=CompletableDeferred<Unit>();val fallback=respond
        respond={name->if(name=="square" && calls.count{it=="square"}==1){gate.await();fallback(name)}else fallback(name)}
        model.enter(key);runCurrent();assertTrue(model.state.value.pages.getValue(key).loading)

        model.login("读者","口令",null){};runCurrent()

        assertFalse("未完成首载不应保留为空内容页",model.state.value.pages.containsKey(key))
        model.enter(key);advanceUntilIdle()
        assertEquals("公开内容",model.state.value.pages.getValue(key).items.single().text("title"))
        assertEquals(2,calls.count{it=="square"});gate.complete(Unit)
    }
    @Test fun completedPublicRowsStayReadableUntilNextEntry()=check {
        val model=model();val key=PageKey(Feed.SQUARE);model.enter(key);advanceUntilIdle()
        model.login("读者","口令",null){};advanceUntilIdle()
        assertEquals(1,calls.count{it=="square"});assertEquals("公开内容",model.state.value.pages.getValue(key).items.single().text("title"))
        model.enter(key);advanceUntilIdle();assertEquals(2,calls.count{it=="square"})
    }
    @Test fun guestPrivateEntryDoesNotRequestOrOpenLogin()=check {
        val model=model();model.enter(PageKey(Feed.TODOS));advanceUntilIdle()
        assertTrue(calls.isEmpty());assertFalse(model.pendingEffects.value.any{it.effect==WanEffect.Login})
    }
    @Test fun legacyHistoryInfersLinkAndCollectionIdentityFromSavedFields(){
        val prefs=preferences();val gson=com.google.gson.Gson()
        val legacy=gson.toJsonTree(listOf(Article.linkEntry("旧链接","https://example.com/link"),Article(77,"旧收藏文章","https://example.com/collection",originId=3956),Article(8,"旧文章","https://example.com/article"))).asJsonArray
        legacy.forEach{it.asJsonObject.remove("collectionEntry");it.asJsonObject.remove("linkOnly")}
        prefs.edit().putString("history",legacy.toString()).commit()
        val rows=WanStorage(prefs).history()
        assertTrue(rows[0].linkOnly);assertNull(internalArticleId(rows[0]))
        assertTrue(rows[1].collectionEntry);assertEquals(3956,internalArticleId(rows[1]))
        assertFalse(rows[2].linkOnly);assertEquals(8,internalArticleId(rows[2]))
    }
    @Test fun explicitHistoryIdentitySurvivesStorageAndReaderRoundTrips(){
        val prefs=preferences();val storage=WanStorage(prefs)
        val entries=listOf(Article.linkEntry("链接","https://example.com/link"),Article(77,"收藏链接","https://example.com/collection",collectionEntry=true),Article(8,"文章","https://example.com/article"))
        entries.forEach(storage::rememberArticle)
        val gson=com.google.gson.Gson();val restored=WanStorage(prefs).history().reversed().map{gson.fromJson(gson.toJson(it),Article::class.java)}
        assertEquals(entries,restored);assertEquals(listOf(null,null,8),restored.map(::internalArticleId))
    }
}
