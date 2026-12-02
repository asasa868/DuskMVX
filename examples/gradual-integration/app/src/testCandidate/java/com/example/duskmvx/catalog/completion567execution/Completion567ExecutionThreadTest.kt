package com.example.duskmvx.catalog.completion567execution

import android.app.Application
import com.lzq.dawn.util.execution.thread.LinkedBlockingQueue4Util
import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadPoolExecutor4Util
import com.lzq.dawn.util.execution.thread.ThreadUtils
import com.lzq.dawn.util.execution.thread.UtilsThreadFactory
import java.lang.reflect.Modifier
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLog

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T22:38:00+08:00
 * @version 1.0.0
 * @description 事项27线程执行域剩余精确 ID 的离树补例：对 LinkedBlockingQueue4Util、SimpleTask、
 * Task、ThreadPoolExecutor4Util 与 UtilsThreadFactory 的真实公开重载逐一调用并做独立断言。
 *
 * 依赖初始化：Robolectric API 28 宿主，manifest 为空，主 Looper 为 PAUSED；
 * 不依赖 DawnBridge 初始化，不启动业务模块，不访问外网与用户数据。
 * 线程边界：所有 Task 都显式设置为同步直接交付器；真实工作池只使用本用例自建的
 * ThreadPoolExecutor4Util 实例，不使用也不关闭 ThreadUtils 共享池；框架 Timer 由任务自身取消。
 * 清理边界：@After 统一取消任务、关闭自建线程池并 awaitTermination、汇合自建 runner 线程；
 * 任一清理失败都会汇总后重新抛出，不静默遗留线程。
 * 分工：Task#onDone 由同包独立消费者类 Completion567OnDoneConsumerTest 以真实子类 super 调用验证；
 * 本类只登记 ThreadPoolExecutor4Util#afterExecute 的访问边界（final 类 + protected 方法，外部普通消费者
 * 不能覆写也不能直接调用）与既有黑盒限定契约，不以反射或字符串手段伪造调用。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class Completion567ExecutionThreadTest {
    private val ownedTasks = mutableListOf<Task<*>>()
    private val ownedPools = linkedSetOf<ExecutorService>()
    private val ownedThreads = mutableListOf<Thread>()

    /**
     * 用途：验证 LinkedBlockingQueue4Util#setPool 真实解绑与重绑线程池，并保持队列可承载固定工作。
     * 初始化：本用例自建 TYPE_SINGLE 线程池（核心/最大均为 1），队列取自该池的真实 workQueue。
     * 调用：先 queue.setPool(null)，再 queue.setPool(pool)，随后通过该池提交固定 Runnable。
     * 预期：解绑后 getmPool 为 null；重绑后与池同一实例；固定工作在线程池内把值写成 42 并释放闸门。
     * 边界：队列与池均不来自共享注册表，finally 关闭该池；不触碰 ThreadUtils 共享池。
     * 清理：finally 执行 shutdownNow 并 awaitTermination，未终止即失败。
     */
    @Test
    fun completion567LinkedQueueSetPoolRebindsBoundExecutorAndKeepsFixedWork() {
        val pool: ThreadPoolExecutor4Util = ownPool(
            ThreadPoolExecutor4Util.createPool(ThreadUtils.TYPE_SINGLE.toInt(), Thread.NORM_PRIORITY) as ThreadPoolExecutor4Util,
        )
        val queue: LinkedBlockingQueue4Util = pool.queue as LinkedBlockingQueue4Util
        try {
            queue.setPool(null)
            assertNull(queue.getmPool())
            queue.setPool(pool)
            assertSame(pool, queue.getmPool())
            val done = CountDownLatch(1)
            val value = AtomicInteger()
            pool.execute { value.set(42); done.countDown() }
            assertTrue(done.await(2, TimeUnit.SECONDS))
            assertEquals(42, value.get())
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /**
     * 用途：验证 SimpleTask 默认 onCancel 的真实诊断输出。
     * 初始化：夹具覆写 onCancel 后显式调用 super，保留框架默认日志并计数；清空 ShadowLog 后执行。
     * 调用：probe.onCancel()，无参数。
     * 预期：覆写入口计数为 1；ThreadUtils 标签下恰好一条以 onCancel: 开头的消息，正文等于
     *      "onCancel: " 加当前线程，证明默认实现确实在调用线程执行。
     * 边界：本用例不启动任务，不进入后台线程；日志只读取本方法清空后的窗口。
     * 清理：任务仅存在于局部变量，@After 仍会统一取消，不遗留计时器。
     */
    @Test
    fun completion567SimpleTaskOnCancelWritesDefaultThreadDiagnostic() {
        val probe: Completion567SimpleTaskRecorder = ownTask(Completion567SimpleTaskRecorder())
        ShadowLog.clear()
        probe.onCancel()
        assertEquals(1, probe.cancelHooks.get())
        assertEquals("onCancel: " + Thread.currentThread(), ShadowLog.getLogsForTag("ThreadUtils").single { it.msg.startsWith("onCancel:") }.msg)
        assertEquals(1, ShadowLog.getLogsForTag("ThreadUtils").count { it.msg.startsWith("onCancel:") })
    }

    /**
     * 用途：验证 Task#doInBackground 抽象契约在具体实现上的真实返回与失败抛出。
     * 初始化：使用固定结果 42 的夹具；失败场景使用携带固定异常的第二个夹具。
     * 调用：probe.doInBackground() 直接调用；失败场景在 assertThrows 中调用 failing.doInBackground()。
     * 预期：首次返回 42 且后台计数为 1；run() 把同一 42 交给 onSuccess 并进入终态；
     *      失败场景抛出的对象与注入对象同一实例，run() 后由 onFail 接收同一实例。
     * 边界：直接调用不改变任务状态；run() 只执行一次，重复执行不再进入后台。
     * 清理：两个任务均由 @After 取消，均未注册到共享池。
     */
    @Test
    fun completion567TaskDoInBackgroundReturnsFixedValueAndDrivesRun() {
        val probe: Completion567HookTask = ownTask(Completion567HookTask(fixedResult = 42))
        assertEquals(42, probe.doInBackground())
        assertEquals(1, probe.backgroundCalls.get())
        probe.run()
        assertEquals(listOf(42), probe.successValues)
        assertTrue(probe.isDone)
        assertEquals(2, probe.backgroundCalls.get())

        val failure = IllegalStateException("固定后台失败")
        val failing: Completion567HookTask = ownTask(Completion567HookTask(fixedFailure = failure))
        assertThrows(IllegalStateException::class.java) { failing.doInBackground() }
        failing.run()
        assertSame(failure, failing.failureValues.single())
        assertTrue(failing.isDone)
    }

    /**
     * 用途：验证 Task#onCancel 抽象钩子的直接调用与取消生命周期交付。
     * 初始化：同步直接交付器夹具，初始状态为 NEW。
     * 调用：先 probe.onCancel() 直接调用；再 probe.cancel(false) 走真实取消入口。
     * 预期：直接调用后计数为 1；取消入口把 NEW 置为 CANCELLED 并再次交付，计数为 2；
     *      isCanceled 与 isDone 均为真；重复 cancel(false) 不再交付，计数保持 2。
     * 边界：取消不中断任何线程（本用例没有后台线程）；onDone 清理由取消路径执行。
     * 清理：@After 再次 cancel(false) 幂等，不产生额外回调。
     */
    @Test
    fun completion567TaskOnCancelHookCountsDirectAndLifecycleDelivery() {
        val probe: Completion567HookTask = ownTask(Completion567HookTask())
        probe.onCancel()
        assertEquals(1, probe.cancellations.get())
        probe.cancel(false)
        assertEquals(2, probe.cancellations.get())
        assertTrue(probe.isCanceled)
        assertTrue(probe.isDone)
        probe.cancel(false)
        assertEquals(2, probe.cancellations.get())
    }

    /**
     * 用途：验证 Task#onFail 接收到的是原始异常对象而非包装或重建对象。
     * 初始化：同步直接交付器夹具；第二个夹具在后台抛出注入的固定异常。
     * 调用：probe.onFail(failure) 直接调用；failing.run() 走真实执行路径。
     * 预期：直接调用后列表中唯一对象与注入对象同一；运行场景 onFail 收到同一后台异常实例，
     *      任务进入终态且成功值保持为空。
     * 边界：失败路径不进入 onSuccess；后台异常不向调用线程继续抛出。
     * 清理：任务由 @After 取消；未使用共享池。
     */
    @Test
    fun completion567TaskOnFailHookReceivesOriginalThrowable() {
        val probe: Completion567HookTask = ownTask(Completion567HookTask())
        val failure = IllegalStateException("固定失败对象")
        probe.onFail(failure)
        assertSame(failure, probe.failureValues.single())
        assertEquals(emptyList<Int>(), probe.successValues)

        val second = IllegalArgumentException("后台抛出")
        val failing: Completion567HookTask = ownTask(Completion567HookTask(fixedFailure = second))
        failing.run()
        assertSame(second, failing.failureValues.single())
        assertTrue(failing.isDone)
        assertEquals(emptyList<Int>(), failing.successValues)
    }

    /**
     * 用途：验证 Task#onSuccess 接收的真实值来自 doInBackground 的固定返回。
     * 初始化：固定返回 42 的同步直接交付器夹具。
     * 调用：先 probe.onSuccess(42) 直接调用；再 probe.run() 走真实执行路径。
     * 预期：直接调用后成功值列表为 [42]；运行后追加同一个 42，列表为 [42, 42]；
     *      后台恰好执行一次且任务进入终态。
     * 边界：成功交付只发生一次；直接调用不改变任务状态。
     * 清理：任务由 @After 取消。
     */
    @Test
    fun completion567TaskOnSuccessHookReceivesFixedBackgroundValue() {
        val probe: Completion567HookTask = ownTask(Completion567HookTask(fixedResult = 42))
        probe.onSuccess(42)
        assertEquals(listOf(42), probe.successValues)
        probe.run()
        assertEquals(listOf(42, 42), probe.successValues)
        assertEquals(1, probe.backgroundCalls.get())
        assertTrue(probe.isDone)
    }

    /**
     * 用途：验证 ThreadPoolExecutor4Util#execute 在自有工作线程上真实执行固定任务，
     *      并在关闭后按重写契约拒绝新任务。
     * 初始化：本用例自建 TYPE_SINGLE 线程池，线程优先级为 NORM，队列与工厂均由该池公开属性取得。
     * 调用：pool.execute { ... } 提交一次性 Runnable。
     * 预期：Runnable 把值写成 42 并释放闸门；执行线程不是测试主线程，优先级为 NORM；
     *      执行完成后池大小保持 1、活动线程 0、队列为空；shutdownNow 后同一入口抛
     *      RejectedExecutionException（重写方法对已关闭池的真实分支）。
     * 边界：不关闭、不复用 ThreadUtils 共享池；拒绝分支在终止后验证。
     * 清理：finally 关闭并 awaitTermination，最后断言拒绝行为。
     */
    @Test
    fun completion567PoolExecuteRunsFixedRunnableOnOwnedWorker() {
        val pool: ThreadPoolExecutor4Util = ownPool(
            ThreadPoolExecutor4Util.createPool(ThreadUtils.TYPE_SINGLE.toInt(), Thread.NORM_PRIORITY) as ThreadPoolExecutor4Util,
        )
        val done = CountDownLatch(1)
        val value = AtomicInteger()
        val worker = AtomicReference<Thread?>()
        try {
            pool.execute { worker.set(Thread.currentThread()); value.set(42); done.countDown() }
            assertTrue(done.await(2, TimeUnit.SECONDS))
            assertEquals(42, value.get())
            val workerThread = worker.get()
            assertNotNull(workerThread)
            assertNotSame(Thread.currentThread(), workerThread)
            assertEquals(Thread.NORM_PRIORITY, workerThread!!.priority)
            assertEquals(1, pool.poolSize)
            assertEquals(0, pool.queue.size)
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
            assertEquals(0, pool.poolSize)
            assertEquals(0, pool.activeCount)
            assertThrows(RejectedExecutionException::class.java) { pool.execute(Completion567Noop) }
        }
    }

    /**
     * 用途：验证 ThreadPoolExecutor4Util.Companion 是发布到静态字段的真实伴生实例，
     *      并能通过伴生实例创建可执行固定工作的线程池。
     * 初始化：直接读取 Kotlin 伴生属性与 JVM 静态字段；不通过反射写任何状态。
     * 调用：ThreadPoolExecutor4Util.Companion 属性读取；companion.createPool(TYPE_SINGLE, 2)。
     * 预期：Kotlin 伴生属性与 getField("Companion") 取出的对象同一；创建的池核心/最大均为 1；
     *      提交 Callable 返回固定 42，Future.get 有界取得同一值。
     * 边界：本用例不验证伴生对象内部私有成员；线程池为本用例所有并在 finally 关闭。
     * 清理：finally 执行 shutdownNow 与 awaitTermination，并断言池大小为 0。
     */
    @Test
    fun completion567PoolCompanionIsPublishedStaticCompanionAndCreatesRunnablePool() {
        val companion: ThreadPoolExecutor4Util.Companion = ThreadPoolExecutor4Util.Companion
        assertSame(ThreadPoolExecutor4Util.Companion, ThreadPoolExecutor4Util::class.java.getField("Companion").get(null))
        val pool: ThreadPoolExecutor4Util = ownPool(
            companion.createPool(ThreadUtils.TYPE_SINGLE.toInt(), 2) as ThreadPoolExecutor4Util,
        )
        try {
            assertEquals(1, pool.corePoolSize)
            assertEquals(1, pool.maximumPoolSize)
            assertEquals(42, pool.submit(Callable { 42 }).get(2, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
            assertEquals(0, pool.poolSize)
        }
    }

    /**
     * 用途：验证 Task.OnTimeoutListener#onTimeout 的直接调用与真实超时调度两条路径。
     * 初始化：监听器夹具记录调用次数并释放触发闸门；任务夹具在后台等待释放闸门，超时 20 毫秒；
     *      任务交付器改为同步包装器：command.run() 返回（含 finally 的 onDone）后才释放完成闸门。
     * 调用：先 listener.onTimeout() 直接调用；再对第二个监听器执行 task.setTimeout(20L, listener)
     *      并在自建 runner 线程上运行任务，等待超时真实触发。
     * 预期：直接调用计数 1；真实超时后第二个监听器计数 1、触发闸门与交付完成闸门均在 2 秒内释放；
     *      交付完成后再断言 timeout 恰好一次、成功/失败集合为空、取消钩子零次，任务进入 TIMEOUT 终态。
     * 边界：join runner 只证明后台线程退出，不作为 Timer 交付完成证据；交付顺序由同步包装器闸门证明。
     * 清理：finally 释放闸门、有界 join runner 并断言已退出；runner 为守护线程，任务取消幂等。
     */
    @Test
    fun completion567TimeoutListenerOnTimeoutCountsDirectAndDeadlineDelivery() {
        val listener: Completion567TimeoutListener = Completion567TimeoutListener()
        listener.onTimeout()
        assertEquals(1, listener.invocations.get())

        val deadlineListener = Completion567TimeoutListener()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val delivered = CountDownLatch(1)
        val task: Completion567HookTask = ownTask(Completion567HookTask(started = started, release = release))
        task.setDeliver(Executor { command ->
            try {
                command.run()
            } finally {
                delivered.countDown()
            }
        })
        task.setTimeout(20L, deadlineListener)
        val runner = Thread(task, "completion567-timeout-runner").apply { isDaemon = true }
        ownedThreads.add(runner)
        try {
            runner.start()
            assertTrue(started.await(2, TimeUnit.SECONDS))
            assertTrue(deadlineListener.fired.await(2, TimeUnit.SECONDS))
            assertTrue(delivered.await(2, TimeUnit.SECONDS))
            assertEquals(1, deadlineListener.invocations.get())
            assertEquals(0, task.successValues.size)
            assertEquals(0, task.failureValues.size)
            assertEquals(0, task.cancellations.get())
            assertTrue(task.isDone)
            assertTrue(task.isCanceled)
        } finally {
            release.countDown()
            runner.join(2_000)
            assertFalse(runner.isAlive)
            task.cancel(false)
        }
    }

    /**
     * 用途：验证 Task.Companion 的固定发布类型与二进制结构身份。
     * 初始化：读取 Kotlin 伴生属性与 JVM 静态字段的声明元数据；期望值全部来自候选 AAR 的 javap 事实（固定字面量）。
     * 调用：Task.Companion 属性读取；getDeclaredField("Companion") 读取声明字段。
     * 预期：字段名为 Companion、类型简单名为 Companion、外层类为 Task、修饰符为 public static final；
     *      伴生实例的运行时类与字段声明类型同一。
     * 边界：伴生对象没有公开业务成员，本用例只覆盖“无业务成员伴生类型”的结构场景；
     *      不以同一字段两次读取互证，也不以非空自证；是否计入覆盖保持待语义审阅，不预晋升。
     * 清理：无资源创建，无清理动作。
     */
    @Test
    fun completion567TaskCompanionIsPublishedStaticCompanion() {
        val companion: Task.Companion = Task.Companion
        val companionField = Task::class.java.getDeclaredField("Companion")
        assertEquals("Companion", companionField.name)
        assertEquals("Companion", companionField.type.simpleName)
        assertSame(Task::class.java, companionField.type.enclosingClass)
        assertTrue(Modifier.isPublic(companionField.modifiers))
        assertTrue(Modifier.isStatic(companionField.modifiers))
        assertTrue(Modifier.isFinal(companionField.modifiers))
        assertSame(companionField.type, companion.javaClass)
    }

    /**
     * 用途：验证 UtilsThreadFactory.Companion 的固定发布类型与二进制结构身份。
     * 初始化：读取 Kotlin 伴生属性与 JVM 静态字段的声明元数据；期望值全部来自候选 AAR 的 javap 事实（固定字面量）。
     * 调用：UtilsThreadFactory.Companion 属性读取；getDeclaredField("Companion") 读取声明字段。
     * 预期：字段名为 Companion、类型简单名为 Companion、外层类为 UtilsThreadFactory、修饰符为 public static final；
     *      伴生实例的运行时类与字段声明类型同一。
     * 边界：伴生对象没有公开业务成员，本用例只覆盖“无业务成员伴生类型”的结构场景；
     *      不以同一字段两次读取互证，也不以非空自证；是否计入覆盖保持待语义审阅，不预晋升。
     * 清理：无资源创建，无清理动作。
     */
    @Test
    fun completion567ThreadFactoryCompanionIsPublishedStaticCompanion() {
        val companion: UtilsThreadFactory.Companion = UtilsThreadFactory.Companion
        val companionField = UtilsThreadFactory::class.java.getDeclaredField("Companion")
        assertEquals("Companion", companionField.name)
        assertEquals("Companion", companionField.type.simpleName)
        assertSame(UtilsThreadFactory::class.java, companionField.type.enclosingClass)
        assertTrue(Modifier.isPublic(companionField.modifiers))
        assertTrue(Modifier.isStatic(companionField.modifiers))
        assertTrue(Modifier.isFinal(companionField.modifiers))
        assertSame(companionField.type, companion.javaClass)
    }

    /** 登记任务，交由 @After 统一取消；返回同一实例便于链式声明。 */
    private fun <T : Task<*>> ownTask(task: T): T {
        ownedTasks.add(task)
        return task
    }

    /** 登记本用例自建线程池，交由 @After 兜底关闭；返回同一实例。 */
    private fun <T : ExecutorService> ownPool(pool: T): T {
        ownedPools.add(pool)
        return pool
    }

    /**
     * 统一释放本用例创建的任务、线程池与 runner 线程。
     * 先取消任务，再关闭池并 awaitTermination，最后汇合线程；所有异常汇总后重新抛出。
     */
    @After
    fun completion567ReleaseOwnedResources() {
        val errors = mutableListOf<Throwable>()
        ownedTasks.forEach { task ->
            try {
                task.cancel(false)
            } catch (error: Throwable) {
                errors.add(error)
            }
        }
        ownedPools.forEach { pool ->
            try {
                pool.shutdownNow()
            } catch (error: Throwable) {
                errors.add(error)
            }
        }
        ownedPools.forEach { pool ->
            try {
                assertTrue("自建线程池未在截止时间内退出", pool.awaitTermination(2, TimeUnit.SECONDS))
                assertTrue(pool.isShutdown)
                assertTrue(pool.isTerminated)
            } catch (error: Throwable) {
                if (error is InterruptedException) Thread.currentThread().interrupt()
                errors.add(error)
            }
        }
        ownedThreads.forEach { thread ->
            try {
                thread.join(2_000)
                assertFalse("自建 runner 线程未退出", thread.isAlive)
            } catch (error: Throwable) {
                if (error is InterruptedException) Thread.currentThread().interrupt()
                errors.add(error)
            }
        }
        if (errors.isNotEmpty()) {
            throw AssertionError("任务、线程池或 runner 释放失败", errors.first()).apply {
                errors.drop(1).forEach { addSuppressed(it) }
            }
        }
    }
}
