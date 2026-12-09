package com.example.duskmvx.wanandroid

import android.os.Looper
import org.junit.*
import org.junit.Assert.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** 注入可观察出口，让看门狗失效、重复触发或漏撤防都能使设备自检失败。 */
class DeviceGuardSelfCheckDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @Before fun guardAlreadyArmed(){assertTrue("看门狗必须在准备阶段之前布防",DeviceEvidence.armed)}
    @Test fun timeoutExitsExactlyOnceWithNamedMainThreadEvidence(){
        val count=AtomicInteger();val fired=CountDownLatch(1);val report=AtomicReference<File>();val message=AtomicReference<String>()
        val core=DeviceGuardCore(100,"超时自检用例"){text,file->count.incrementAndGet();message.set(text);report.set(file);fired.countDown()}
        try{assertTrue(fired.await(3,TimeUnit.SECONDS))}finally{core.close()}
        assertEquals(1,count.get());assertFalse(core.thread.isAlive);assertTrue(message.get().contains("超时自检用例"))
        val evidence=report.get().readText();assertTrue(evidence.contains("超时自检用例"));assertTrue(evidence.contains("线程：main"));assertTrue(evidence.contains("    at android."))
        assertTrue(evidence.indexOf("线程：main")<evidence.indexOf("线程：${Thread.currentThread().name}"))
    }
    @Test fun finishingBeforeDeadlineDisarmsAndJoinsDaemon(){
        val count=AtomicInteger();val core=DeviceGuardCore(1000,"及时结束自检"){_,_->count.incrementAndGet()}
        core.close();assertEquals(0,count.get());assertFalse(core.thread.isAlive)
    }
    @Test fun mainThreadFailureReturnsToTestThread(){
        val expected=AssertionError("受控断言失败")
        val actual=runCatching{mainThreadAccess{assertSame(Looper.getMainLooper(),Looper.myLooper());throw expected}}.exceptionOrNull()
        assertSame(expected,actual)
    }
}
