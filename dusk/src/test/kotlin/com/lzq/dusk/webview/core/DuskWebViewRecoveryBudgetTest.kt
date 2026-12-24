/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 12:12
 * @version 2.11.0
 * @description: 渲染进程崩溃恢复预算测试
 *
 * 覆盖预算占用的正常路径、零预算的边界与非法参数，确保生产承载在连续崩溃时停止重建。
 */
package com.lzq.dusk.webview.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskWebViewRecoveryBudgetTest {
    @Test
    fun recoveriesAreCappedUntilReset() {
        val budget = DuskWebViewRecoveryBudget(maxRecoveries = 2)

        assertTrue(budget.tryRecover())
        assertTrue(budget.tryRecover())

        assertEquals(2, budget.used)
        assertFalse("达到上限后不得继续占用预算", budget.tryRecover())
        assertEquals("被拒绝的恢复不得计入已用次数", 2, budget.used)

        budget.reset()

        assertEquals(0, budget.used)
        assertTrue("页面成功加载后必须可以再次恢复", budget.tryRecover())
    }

    @Test
    fun zeroBudgetGivesUpImmediately() {
        val budget = DuskWebViewRecoveryBudget(maxRecoveries = 0)

        assertFalse("零预算表示不允许重建", budget.tryRecover())
        assertEquals(0, budget.used)
    }

    @Test
    fun defaultBudgetMatchesControllerRecoveryLimit() {
        val budget = DuskWebViewRecoveryBudget()

        repeat(DuskWebViewController.DEFAULT_MAX_RECOVERIES) {
            assertTrue("默认上限内必须允许恢复", budget.tryRecover())
        }

        assertFalse("默认上限必须与独立控制器的恢复上限一致", budget.tryRecover())
    }

    @Test
    fun negativeBudgetIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewRecoveryBudget(maxRecoveries = -1) }
    }
}
