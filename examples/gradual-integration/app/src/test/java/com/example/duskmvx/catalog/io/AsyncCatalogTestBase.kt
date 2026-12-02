package com.example.duskmvx.catalog.io

import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.Executor
import org.junit.After
import org.junit.Before

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 异步回归使用同步交付器和真实截止时间，结束后恢复原交付器。
 */
abstract class AsyncCatalogTestBase : IoCatalogTestBase() {
    private var previous: Executor? = null

    /** 避免模拟主线程排队掩盖后台执行结果。 */
    @Before
    fun useDirectDelivery() {
        previous = ThreadUtils.globalDeliver
        ThreadUtils.setDeliver(Executor { it.run() })
    }

    /** 仅恢复本用例更改的全局交付器。 */
    @After
    fun restoreDelivery() {
        ThreadUtils.setDeliver(previous)
    }
}
