package com.example.duskmvx.wanandroid

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.User
import com.lzq.dusk.Dusk
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.operation.DuskPendingOperation
import com.lzq.dusk.work.operation.DuskWorkState
import org.junit.*
import org.junit.Assert.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** 每次绘制都申请下一帧，稳定重现持续重绘导致空闲回调无法执行的状态。 */
internal class RedrawStormView(context:Context):View(context) {
    val draws=AtomicInteger()
    var running=true
    override fun onDraw(canvas:Canvas){super.onDraw(canvas);draws.incrementAndGet();if(running)invalidate()}
    fun remove(){running=false;(parent as? ViewGroup)?.removeView(this)}
}

/** 不依赖甩动时序，证明普通主线程消息和页面收尾在重绘风暴下仍能完成。 */
class MainThreadStormDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    @Test fun continuousRedrawAllowsBoundedAccessAndClose(){
        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WanApplication
        MockWanServer().use{backend->
            app.storage.saveUser(User());app.cookies.clear()
            var scenario:ActivityScenario<MainActivity>?=null;var storm:RedrawStormView?=null;var waiter:Thread?=null
            val completed=CountDownLatch(1);val entered=CountDownLatch(1);val result=AtomicReference<Throwable?>()
            try {
                val launched=ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));scenario=launched
                val activity=launched.withActivity{it}
                storm=launched.withActivity{RedrawStormView(it).also{view->it.addContentView(view,ViewGroup.LayoutParams(100,100))}}
                val view=storm;val started=SystemClock.elapsedRealtime()
                while(view.draws.get()<5&&SystemClock.elapsedRealtime()-started<3000)SystemClock.sleep(10)
                assertTrue("风暴必须持续绘制",view.draws.get()>=5)
                val before=view.draws.get();SystemClock.sleep(250);assertTrue(view.draws.get()>before)
                val accessStarted=SystemClock.elapsedRealtime()
                assertTrue(launched.withActivity(timeoutMs=2000){Looper.myLooper()==Looper.getMainLooper()})
                assertTrue(SystemClock.elapsedRealtime()-accessStarted<2000)
                waiter=Thread({
                    entered.countDown()
                    try{launched.onActivity{assertSame(activity,it)}}catch(error:Throwable){result.set(error)}finally{completed.countDown()}
                },"storm-idle-proof").apply{isDaemon=true;start()}
                assertTrue(entered.await(1,TimeUnit.SECONDS));assertFalse("风暴中危险入口不应返回",completed.await(600,TimeUnit.MILLISECONDS))
                val closeStarted=SystemClock.elapsedRealtime();closeScenario(compose,launched,3000);scenario=null
                assertTrue("风暴中关闭应在时限内完成",SystemClock.elapsedRealtime()-closeStarted<10000)
                assertTrue(mainThreadAccess{activity.isDestroyed})
                assertTrue("停止风暴后空闲等待线程必须返回",completed.await(3,TimeUnit.SECONDS));waiter.join(1000);assertFalse(waiter.isAlive)
                // 新版 ActivityScenario 在页面销毁后仍会把动作调度到主线程，只允许落到已销毁实例；
                // 若框架直接拒绝，也只认「页面已销毁」这一种原因，别的异常一律算失败。
                val failure=result.get()
                if(failure==null) assertTrue("页面销毁后动作不得拿到可用页面",activity.isDestroyed)
                else assertTrue("销毁后仅允许框架报告页面已关闭：$failure",failure is NullPointerException&&failure.message?.endsWith("Activity has been destroyed already")==true)
                val next=ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));scenario=next
                val old=next.withActivity{it};next.recreate();assertNotSame(old,next.withActivity{it})
                closeScenario(compose,next);scenario=null
            }finally{
                try{mainThreadAccess(description="移除重绘风暴"){storm?.remove()}}finally{try{closeScenario(compose,scenario)}finally{waiter?.join(5000);assertFalse("危险入口辅助线程不得残留",waiter?.isAlive==true)}}
            }
        }
    }

    @Test fun stormAllowsConcurrentLifecycleAndRuntimeCallbacks() {
        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WanApplication
        MockWanServer().use{backend->
            app.storage.saveUser(User())
            PushDemo.reset()
            TelemetryDemo.reset()
            Dusk.telemetry().setConsent(true)
            val workHandlerId="device-storm-${System.nanoTime()}"
            val workCallbacks=CopyOnWriteArrayList<String>()
            val workHandler=DuskOperationHandler{payload->workCallbacks+=payload;Result.success(Unit)}
            DuskWork.registerHandler(workHandlerId,workHandler)
            val workIds=ConcurrentLinkedQueue<UUID>()
            val cookieExpectations=ConcurrentHashMap<String,Pair<String,String>>()
            assertNotNull("Work 队列快照必须可读取",DuskWork.pendingOperations.value)

            var scenario:ActivityScenario<MainActivity>?=null
            var storm:RedrawStormView?=null
            val executor=Executors.newFixedThreadPool(STORM_WORKERS,stormThreadFactory("main-thread-storm"))
            var futures:List<Future<*>> = emptyList()
            var primary:Throwable?=null
            try {
                val launched=ActivityScenario.launch<MainActivity>(
                    Intent(app,MainActivity::class.java)
                        .putExtra("wan_base_url",backend.base)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                scenario=launched
                storm=launched.withActivity{attachRedrawStorm(it)}
                assertTrue("持续重绘必须启动",awaitDrawCount(storm,5,3000))

                val started=CountDownLatch(STORM_WORKERS)
                val roleFactories=listOf<() -> Unit>(
                    {
                        runStormRounds(started){
                            DuskLog.i("StormTest","日志-$it")
                            Dusk.telemetry().track("storm.device",mapOf("round" to it.toString()))
                        }
                    },
                    {runStormRounds(started){stressCookie(app,0,it,cookieExpectations)} },
                    {runStormRounds(started){stressCookie(app,1,it,cookieExpectations)} },
                    {stressPush(started)},
                    {stressWorkQueue(started,workHandlerId,workIds)},
                    {
                        runStormRounds(started){
                            val result=runBlocking{workHandler.execute("direct-$it")}
                            assertTrue("Work 处理器回调必须成功",result.isSuccess)
                        }
                    },
                    {stressNavigation(started)},
                    {
                        runStormRounds(started){round->
                            val tag="storm-$round"
                            val binding=StormBinding(round)
                            Dusk.put(StormBinding::class,binding,tag)
                            assertSame(binding,Dusk.find(StormBinding::class,tag))
                            assertTrue(Dusk.remove(StormBinding::class,tag))
                            assertNull(Dusk.findOrNull(StormBinding::class,tag))
                            assertTrue("初始化快照必须始终可用",Dusk.snapshot().isInitialized)
                        }
                    },
                )
                futures=roleFactories.map{role->executor.submit(Runnable{role()})}
                assertTrue("后台并发角色必须全部启动",started.await(5,TimeUnit.SECONDS))

                val old=launched.withActivity{it}
                mainThreadAccess(description="触发页面重建"){old.recreate()}
                val recreated=awaitReplacementActivity(launched,old,10_000)
                assertNotSame(old,recreated)
                storm=launched.withActivity{attachRedrawStorm(it)}
                assertTrue("重建后的页面也必须持续重绘",awaitDrawCount(storm,5,3000))
                SystemClock.sleep(60)

                val closeStarted=SystemClock.elapsedRealtime()
                closeScenario(compose,launched,10_000)
                scenario=null
                assertTrue("风暴中关闭应在时限内完成",SystemClock.elapsedRealtime()-closeStarted<10_000)
                futures.forEach{future->
                    try{future.get(15,TimeUnit.SECONDS)}
                    catch(error:ExecutionException){throw error.cause?:error}
                }
                executor.shutdown()
                assertTrue("后台并发角色线程不得泄漏",executor.awaitTermination(5,TimeUnit.SECONDS))

                runBlocking(Dispatchers.IO){withTimeout(5_000){app.cookies.flush()}}
                assertEquals("Cookie 写入必须留下可恢复记录",STORM_COOKIE_DOMAINS_PER_WORKER*2,cookieExpectations.size)
                cookieExpectations.forEach{(domain,expected)->
                    val loaded=app.cookies.loadForRequest(stormUrl(domain))
                    assertTrue("Cookie 水合写入后必须可读：$domain",loaded.any{it.name==expected.first&&it.value==expected.second})
                }
                assertTrue("遥测事件必须汇聚到示例观察器",awaitCondition(5_000){
                    TelemetryDemo.events.value.any{it.name=="storm.device"}
                })
                assertTrue("推送消息必须汇聚到示例观察器",awaitCondition(5_000){
                    PushDemo.messages.value.any{it.body?.startsWith("storm-")==true}
                })
                assertTrue("Work 处理器回调必须至少执行一次",workCallbacks.isNotEmpty())

                val ids=workIds.toSet()
                ids.forEach{DuskWork.cancel(it)}
                awaitNoActiveOperations(ids,10_000)
            }catch(error:Throwable){
                primary=error
                throw error
            }finally{
                val cleanupFailures=mutableListOf<Throwable>()
                fun cleanup(block:()->Unit){
                    try{block()}catch(error:Throwable){cleanupFailures+=error}
                }
                cleanup{mainThreadAccess(description="移除重绘风暴"){storm?.remove()}}
                cleanup{closeScenario(compose,scenario)}
                cleanup{
                    executor.shutdownNow()
                    check(executor.awaitTermination(5,TimeUnit.SECONDS)){"后台并发角色线程未退出"}
                }
                cleanup{workIds.forEach{DuskWork.cancel(it)}}
                cleanup{
                    cookieExpectations.keys.forEach{app.cookies.clear(it)}
                    runBlocking(Dispatchers.IO){withTimeout(5_000){app.cookies.flush()}}
                }
                cleanup{Dusk.telemetry().setConsent(false);TelemetryDemo.reset()}
                cleanup{PushDemo.reset()}
                if(cleanupFailures.isNotEmpty()){
                    val cleanupError=cleanupFailures.first()
                    cleanupFailures.drop(1).forEach(cleanupError::addSuppressed)
                    if(primary==null)throw cleanupError
                    primary.addSuppressed(cleanupError)
                }
            }
        }
    }

    private fun runStormRounds(started:CountDownLatch,block:(Int)->Unit) {
        started.countDown()
        repeat(STORM_ROUNDS){round->
            block(round)
            SystemClock.sleep(10)
        }
    }

    private fun stressCookie(
        app:WanApplication,
        worker:Int,
        round:Int,
        expectations:ConcurrentHashMap<String,Pair<String,String>>,
    ) {
        val domain="storm-$worker-${round%STORM_COOKIE_DOMAINS_PER_WORKER}.example.com"
        val name="sid-$round"
        val value="value-$worker-$round"
        val url=stormUrl(domain)
        app.cookies.saveFromResponse(url,listOf(stormCookie(name,value,domain)))
        expectations[domain]=name to value
        val loaded=app.cookies.loadForRequest(url)
        loaded.forEach{assertTrue("并发读取不得得到非法 Cookie 值",it.value.startsWith("value-"))}
        if(round%17==0){
            runBlocking(Dispatchers.IO){withTimeout(3_000){app.cookies.hydrate()}}
        }
    }

    private fun stressPush(started:CountDownLatch) {
        started.countDown()
        val before=PushDemo.adapter.registerCalls
        PushDemo.register()
        assertTrue("推送适配器必须在风暴中完成注册",awaitCondition(3_000){
            PushDemo.adapter.registerCalls>before
        })
        repeat(STORM_ROUNDS){round->
            PushDemo.adapter.emitMessage("storm-$round")
            if(round%4==0)PushDemo.adapter.emitClick("dusk://article/${1+round%5}")
            SystemClock.sleep(10)
        }
    }

    private fun stressWorkQueue(
        started:CountDownLatch,
        handlerId:String,
        ids:ConcurrentLinkedQueue<UUID>,
    ) {
        started.countDown()
        repeat(STORM_ROUNDS){round->
            if(round%8==0){
                ids.add(
                    DuskWork.enqueueOperation(
                        DuskOperationRequest(
                            idempotencyKey="storm-$handlerId-$round",
                            handlerId=handlerId,
                            payload="payload-$round",
                        ),
                    )
                )
            }
            SystemClock.sleep(10)
        }
    }

    private fun stressNavigation(started:CountDownLatch) {
        started.countDown()
        repeat(STORM_ROUNDS){round->
            val uri=Uri.parse("dusk://article/${1+round%5}")
            assertNotNull("深链解析不得丢失路由",Dusk.navigation().parseDeepLink(uri))
            if(round%8==0){
                mainThreadAccess(timeoutMs=2_000,description="风暴中分发深链"){
                    Dusk.navigation().handleDeepLink(uri)
                }
            }
            SystemClock.sleep(10)
        }
    }

    private fun attachRedrawStorm(activity:MainActivity):RedrawStormView =
        RedrawStormView(activity).also{view->activity.addContentView(view,ViewGroup.LayoutParams(100,100))}

    private fun awaitDrawCount(view:RedrawStormView,minimum:Int,timeoutMs:Long):Boolean {
        val started=SystemClock.elapsedRealtime()
        while(view.draws.get()<minimum&&SystemClock.elapsedRealtime()-started<timeoutMs)SystemClock.sleep(10)
        return view.draws.get()>=minimum
    }

    private fun awaitCondition(timeoutMs:Long,condition:()->Boolean):Boolean {
        val started=SystemClock.elapsedRealtime()
        while(!condition()&&SystemClock.elapsedRealtime()-started<timeoutMs)SystemClock.sleep(10)
        return condition()
    }

    private fun awaitReplacementActivity(
        scenario:ActivityScenario<MainActivity>,
        previous:MainActivity,
        timeoutMs:Long,
    ):MainActivity {
        val started=SystemClock.elapsedRealtime()
        var lastFailure:Throwable?=null
        while(SystemClock.elapsedRealtime()-started<timeoutMs){
            try{
                val current=scenario.withActivity(timeoutMs=500,description="确认页面重建"){it}
                if(current!==previous&&!current.isDestroyed)return current
            }catch(error:Throwable){lastFailure=error}
            SystemClock.sleep(20)
        }
        throw AssertionError("Activity 未在 $timeoutMs 毫秒内重建",lastFailure)
    }

    private fun awaitNoActiveOperations(ids:Set<UUID>,timeoutMs:Long) {
        val started=SystemClock.elapsedRealtime()
        var latest:List<DuskPendingOperation> = emptyList()
        while(SystemClock.elapsedRealtime()-started<timeoutMs){
            latest=DuskWork.pendingOperations.value
            val ours=latest.filter{it.id in ids}
            val active=ours.filter{it.state in ACTIVE_WORK_STATES}
            if(ours.size==ids.size&&active.isEmpty())return
            SystemClock.sleep(25)
        }
        val active=latest.filter{it.id in ids&&it.state in ACTIVE_WORK_STATES}
        throw AssertionError("后台任务未在 $timeoutMs 毫秒内收敛：$active")
    }

    private fun stormUrl(domain:String):HttpUrl="https://$domain/".toHttpUrl()

    private fun stormCookie(name:String,value:String,domain:String):Cookie=Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain(domain)
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()

    private fun stormThreadFactory(prefix:String):ThreadFactory {
        val sequence=AtomicInteger()
        return ThreadFactory{runnable->
            Thread(runnable,"$prefix-${sequence.incrementAndGet()}").apply{isDaemon=true}
        }
    }

    private class StormBinding(val round:Int)

    private companion object {
        const val STORM_WORKERS=8
        const val STORM_ROUNDS=80
        const val STORM_COOKIE_DOMAINS_PER_WORKER=8
        val ACTIVE_WORK_STATES=setOf(
            DuskWorkState.ENQUEUED,
            DuskWorkState.RUNNING,
            DuskWorkState.BLOCKED,
        )
    }
}
