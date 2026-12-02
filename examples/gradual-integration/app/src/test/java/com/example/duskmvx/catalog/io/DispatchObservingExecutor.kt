package com.example.duskmvx.catalog.io

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 从公开自定义执行器边界观察投递，不替换任务业务体或框架执行方法。
 */
internal class DispatchObservingExecutor : ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()) {
    val dispatched = CountDownLatch(1)

    /** 记录真实投递后仍交给标准执行器执行原任务。 */
    override fun execute(command: Runnable) {
        super.execute(command)
        dispatched.countDown()
    }
}
