package com.example.duskmvx.catalog.io

import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立模拟环境验证所有共享池完成路径，全部使用完毕后统一释放。
 */
@Config(sdk = [31])
class SharedPoolCompletionCatalogTest : IoCatalogTestBase() {
    /** 各工厂和属性均应执行确定的原始任务，不能在前一用例关闭后再复用。 */
    @Test
    fun everyPoolFactoryAndPropertyExecutesFixedWork() {
        val pools = listOf(
            ThreadUtils.getFixedPool(2),
            ThreadUtils.getFixedPool(2, Thread.NORM_PRIORITY),
            ThreadUtils.getSinglePool(Thread.NORM_PRIORITY),
            ThreadUtils.getCachedPool(Thread.NORM_PRIORITY),
            ThreadUtils.getIoPool(Thread.NORM_PRIORITY),
            ThreadUtils.getCpuPool(Thread.NORM_PRIORITY),
            ThreadUtils.singlePool,
            ThreadUtils.cachedPool,
            ThreadUtils.ioPool,
            ThreadUtils.cpuPool,
        )
        try {
            val values = pools.map { it.submit(Callable { 42 }).get(2, TimeUnit.SECONDS) }

            assertEquals(listOf(42, 42, 42, 42, 42, 42, 42, 42, 42, 42), values)
        } finally {
            pools.toSet().forEach { it.shutdownNow() }
            pools.toSet().forEach { assertTrue(it.awaitTermination(2, TimeUnit.SECONDS)) }
        }
    }
}
