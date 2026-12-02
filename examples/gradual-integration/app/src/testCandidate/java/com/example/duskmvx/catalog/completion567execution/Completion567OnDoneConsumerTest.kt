package com.example.duskmvx.catalog.completion567execution

import android.app.Application
import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:05:00+08:00
 * @version 1.0.0
 * @description Task#onDone 的独立消费者补例：测试类本身继承公开抽象类 Task<Int>，实现全部公开抽象钩子，
 * 使用同步直接交付器，在 @Test 正文中以真实 super.onDone() 调用受保护终态钩子，验证只清理当前任务登记。
 *
 * 依赖初始化：Robolectric API 28 宿主，manifest 为空，主 Looper 为 PAUSED；不依赖 DawnBridge 初始化。
 * 调用边界：onDone 为 protected final，只能由子类以 super 调用；本类不覆写 onDone，也不改写库契约。
 * 数据边界：调用前把本测试实例与另一真实任务登记到自建单线程池对应的 TASK_POOL_MAP 条目，
 * 该登记只用于观察 onDone 的清理范围，不伪造被测结果、不预置 cleaned 状态。
 * 清理边界：finally 移除两条登记、取消两个自有任务、关闭自建线程池并 awaitTermination 有界等待。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class Completion567OnDoneConsumerTest : Task<Int>() {
    /** 只累计真实取消交付次数；onDone 之后由 finally 的取消路径触发一次。 */
    private val cancelDeliveries = AtomicInteger()

    init {
        setDeliver(Executor { command -> command.run() })
    }

    /** 测试类自身只作为 Task 子类承载受保护钩子，不执行后台计算。 */
    override fun doInBackground(): Int = 7

    /** 本用例不经过成功交付路径。 */
    override fun onSuccess(result: Int) = Unit

    /** 只累计真实取消交付次数。 */
    override fun onCancel() {
        cancelDeliveries.incrementAndGet()
    }

    /** 本用例不经过失败交付路径。 */
    override fun onFail(t: Throwable) = Unit

    /**
     * 用途：验证 Task#onDone 只移除当前任务在 TASK_POOL_MAP 中的登记，保留另一任务登记。
     * 初始化：本测试类实例本身继承 Task<Int> 并已设置同步直接交付器；另一任务使用同包夹具；
     *      自建单线程池仅作为登记值，不使用 ThreadUtils 共享池。
     * 调用：先登记本实例与另一任务，再在正文执行 super.onDone()（protected final 的真实子类调用）。
     * 预期：调用前本实例在表中；调用后本实例登记被移除，另一任务登记保留；随后取消本实例恰好交付一次 onCancel。
     * 边界：不覆写 onDone；不直接调用 mTimer 等私有成员；清理只依赖公开 cancel 与自建池关闭。
     * 清理：finally 移除两条登记、取消两个自有任务、shutdownNow 并 awaitTermination 2 秒。
     */
    @Test
    fun completion567DoneHookRemovesOnlyTheCurrentTaskRegistration() {
        val other: Task<Int> = Completion567HookTask()
        val pool: ExecutorService = Executors.newSingleThreadExecutor()
        try {
            ThreadUtils.TASK_POOL_MAP[this] = pool
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(this))
            ThreadUtils.TASK_POOL_MAP[other] = pool; super.onDone()
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(this))
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(other))
            cancel(false)
            assertEquals(1, cancelDeliveries.get())
        } finally {
            ThreadUtils.TASK_POOL_MAP.remove(this)
            ThreadUtils.TASK_POOL_MAP.remove(other)
            cancel(false)
            other.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }
}
