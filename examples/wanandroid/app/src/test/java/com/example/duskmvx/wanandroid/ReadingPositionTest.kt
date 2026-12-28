/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:44
 * @version 2.11.3
 * @description 阅读位置的恢复、用户接管与进度落盘时序回归
 *
 * 用假视口和虚拟时间驱动：`scrollTo` 与 `View` 一样同步回调滚动监听，读者滚动与网页自己的位移由用例直接触发，
 * 覆盖恢复落位、排版未完成时重复施加、读者动手后立即停手、网页自己的位移不算进度、节流落盘与切换网页后的再次恢复。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.ReadingProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读位置的时序回归。
 *
 * 推进虚拟时间与执行已排队任务用的是协程测试的实验接口（`advanceTimeBy`、`runCurrent`），编译器要求显式选择。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReadingPositionTest {
    /** 可驱动的视口。 */
    private class FakeViewport : ReadingViewport {
        var current = ReadingProgress(height = 20_000)
            private set
        var listener: ((byUser: Boolean) -> Unit)? = null
        val requests = mutableListOf<ReadingProgress>()

        override fun position(): ReadingProgress = current

        override fun scrollTo(x: Int, y: Int) {
            requests += ReadingProgress(x, y)
            current = current.copy(x = x, y = y)
            // 按「此刻读者正按着网页」回报，恢复施加时的同步回调靠施加标记挡住。
            listener?.invoke(true)
        }

        override fun page(down: Boolean): Boolean {
            val target = (current.y + if (down) 800 else -800).coerceIn(0, current.height)
            if (target == current.y) return false
            scroll(target)
            return true
        }

        override fun onScrolled(listener: (byUser: Boolean) -> Unit) {
            this.listener = listener
        }

        /** 读者拖动或滑动网页。 */
        fun scroll(y: Int) = move(y, byUser = true)

        /** 网页自己挪动位置：排版变化、旋转或内核重建后回到顶部。 */
        fun shift(y: Int) = move(y, byUser = false)

        private fun move(y: Int, byUser: Boolean) {
            current = current.copy(y = y)
            listener?.invoke(byUser)
        }

        /** 页面排版后内容高度变化，滚动位置不变时不产生滚动事件。 */
        fun layOut(height: Int) {
            current = current.copy(height = height)
        }
    }

    private val saved = ReadingProgress(y = 1600, height = 9000)
    private val saves = mutableListOf<ReadingProgress>()

    private fun position(scope: kotlinx.coroutines.CoroutineScope) = ReadingPosition(scope, saves::add)

    @Test
    fun pagingWaitsForTheBodyAndOnlySavesActualMovement() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)
        position.attach(viewport)
        position.arm(ReadingProgress())
        assertFalse(position.page(down = true))
        position.pageReady()
        assertFalse(position.page(down = false))
        position.flush()
        assertTrue(saves.isEmpty())

        assertTrue(position.page(down = true))
        position.flush()
        assertEquals(listOf(800), saves.map { it.y })

        assertTrue(position.page(down = false))
        position.flush()
        assertEquals(listOf(800, 0), saves.map { it.y })
    }

    @Test
    fun pageReadyRestoresSavedPositionAndStopsOnceSettled() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)

        position.attach(viewport)
        position.pageReady()
        position.arm(saved)
        advanceTimeBy(5_000)
        runCurrent()

        // 每次施加之后检查一次，连续两次都稳定才收手，所以一共施加两次、不多做一次。
        assertEquals(listOf(ReadingProgress(0, 1600), ReadingProgress(0, 1600)), viewport.requests)
        assertEquals(1600, viewport.current.y)
        assertTrue("回到原位置不算新的阅读进度，不重复落盘", saves.isEmpty())
    }

    @Test
    fun restoreWaitsForRegistrationAndRepeatsWhileLayoutIsIncomplete() = runTest {
        val viewport = FakeViewport().apply { layOut(0) }
        val position = position(backgroundScope)

        position.attach(viewport)
        position.arm(saved)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("页面没有就绪时不施加位置", emptyList<ReadingProgress>(), viewport.requests)

        position.pageReady()
        runCurrent()
        assertEquals("内容还没排出来时只能停在顶部", listOf(ReadingProgress(0, 0)), viewport.requests)

        viewport.layOut(9000)
        advanceTimeBy(150)
        runCurrent()
        assertEquals(listOf(ReadingProgress(0, 0), ReadingProgress(0, 1600)), viewport.requests)
    }

    @Test
    fun shorterPageKeepsPositionInsideContentAndGivesUpAfterBoundedAttempts() = runTest {
        val viewport = FakeViewport().apply { layOut(0) }
        val position = position(backgroundScope)

        position.attach(viewport)
        position.pageReady()
        position.arm(saved)
        advanceTimeBy(150)
        runCurrent()
        viewport.layOut(700)
        viewport.shift(650)
        advanceTimeBy(10_000)
        runCurrent()

        assertTrue("位置不超出当前内容高度", viewport.requests.all { it.y <= 700 })
        assertEquals(700, viewport.current.y)
        assertEquals("内容始终比保存时短，重试有上限", 12, viewport.requests.size)
        assertTrue("放弃恢复后也不把网页自己的位移记成进度", saves.isEmpty())
    }

    @Test
    fun userScrollDuringRestoreTakesOverImmediately() = runTest {
        val viewport = FakeViewport().apply { layOut(0) }
        val position = position(backgroundScope)

        position.attach(viewport)
        position.pageReady()
        position.arm(saved)
        runCurrent()
        assertEquals(listOf(ReadingProgress(0, 0)), viewport.requests)

        viewport.layOut(9000)
        viewport.scroll(300)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals("用户滚动后不再替他改动位置", 1, viewport.requests.size)
        assertEquals(300, viewport.current.y)
        assertEquals(listOf(ReadingProgress(0, 300, 9_000)), saves)
    }

    @Test
    fun pageMovingItselfDoesNotInterruptRestoreOrCountAsProgress() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)

        position.attach(viewport)
        position.pageReady()
        position.arm(saved)
        runCurrent()
        // 排版还没稳定，网页自己回到了顶部：恢复没有被打断，位置被重新施加。
        viewport.shift(0)
        advanceTimeBy(150)
        runCurrent()
        assertEquals(listOf(ReadingProgress(0, 1600), ReadingProgress(0, 1600)), viewport.requests)

        // 不到下一个施加时刻就推进，保证恢复已经收手。
        advanceTimeBy(2_990)
        runCurrent()
        assertEquals("回到原位并确认排版稳定后收手", 3, viewport.requests.size)
        // 稳定之后图片晚到，网页自己又挪了 300 像素：不算读者的意图，也不记成进度。
        viewport.shift(1_900)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals("网页自己挪到哪里就停在哪里，不替读者改回去", 1_900, viewport.current.y)
        assertTrue("网页自己的位移不记成阅读进度", saves.isEmpty())
    }

    @Test
    fun progressIsSavedThrottledWithTheLatestPosition() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)

        position.attach(viewport)
        position.pageReady()
        position.arm(ReadingProgress())
        viewport.scroll(300)
        advanceTimeBy(999)
        runCurrent()
        assertEquals(emptyList<ReadingProgress>(), saves)

        viewport.scroll(900)
        advanceTimeBy(1)
        runCurrent()
        assertEquals("间隔内的多次滚动只落盘一次，取最后位置", listOf(ReadingProgress(0, 900, 20_000)), saves)

        viewport.scroll(1_200)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(ReadingProgress(0, 1_200, 20_000), saves.last())
        assertEquals(2, saves.size)
    }

    @Test
    fun flushSavesPendingProgressWithoutWaiting() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)
        position.attach(viewport)
        position.pageReady()
        position.arm(ReadingProgress())

        viewport.scroll(300)
        position.flush()

        assertEquals(listOf(ReadingProgress(0, 300, 20_000)), saves)
        position.flush()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("同一位置不重复落盘", 1, saves.size)
    }

    @Test
    fun newWebViewRestoresLatestPositionAndIgnoresTheOldOne() = runTest {
        val first = FakeViewport()
        val second = FakeViewport()
        val position = position(backgroundScope)
        position.attach(first)
        position.pageReady()
        position.arm(saved)
        advanceTimeBy(300)
        runCurrent()
        first.scroll(1_700)

        // 在线正文切换到离线缓存正文：换了一个网页，位置恢复到最近一次阅读位置。
        position.attach(second)
        position.pageReady()
        // 不到第二个检查点就推进：此刻已经施加两次，第二次检查通过后恢复收手，不会有第三次。
        advanceTimeBy(250)
        runCurrent()
        first.scroll(50)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(listOf(ReadingProgress(0, 1_700), ReadingProgress(0, 1_700)), second.requests)
        assertEquals("已销毁网页的滚动事件不再影响进度", ReadingProgress(0, 1_700, 20_000), saves.last())
    }

    @Test
    fun laterPageLoadsDoNotRestoreAgain() = runTest {
        val viewport = FakeViewport()
        val position = position(backgroundScope)
        position.attach(viewport)
        position.pageReady()
        position.arm(saved)
        advanceTimeBy(300)
        runCurrent()
        val applied = viewport.requests.size
        viewport.scroll(300)

        position.pageReady()
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals("页内跳转后的加载完成不重复恢复", applied, viewport.requests.size)
        assertEquals(300, viewport.current.y)
    }

    @Test
    fun topOfArticleRestoresNothingAndUnregisteredPositionIgnoresScroll() = runTest {
        val top = FakeViewport()
        val atTop = position(backgroundScope)
        atTop.attach(top)
        atTop.pageReady()
        atTop.arm(ReadingProgress())
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue("保存的位置在顶部时不请求滚动", top.requests.isEmpty())

        val unregistered = FakeViewport()
        val pending = position(backgroundScope)
        pending.attach(unregistered)
        pending.pageReady()
        unregistered.scroll(480)
        pending.flush()
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue("会话登记之前到达的网页事件不产生进度", saves.isEmpty())
    }
}
