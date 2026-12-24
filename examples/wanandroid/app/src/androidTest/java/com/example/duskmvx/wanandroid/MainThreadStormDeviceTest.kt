package com.example.duskmvx.wanandroid

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.User
import org.junit.*
import org.junit.Assert.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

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
}
