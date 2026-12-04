package com.lzq.dusk.statetask

import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** 真实新页面与旧页面保持相反的任务策略断言。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ManagedScenariosPageTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var controller: ActivityController<ManagedScenariosActivity>

    @Before fun openPage() {
        Dispatchers.setMain(dispatcher)
        controller = Robolectric.buildActivity(ManagedScenariosActivity::class.java).setup()
    }
    @After fun closePage() {
        controller.pause().stop().destroy()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun searchPageKeepsBWhenSlowAWouldHaveFinished() = runTest(dispatcher) {
        drainMain()
        view<View>("managed-search-interleave").performClick()
        advanceTimeBy(1_501)
        drainMain()

        assertTrue(view<TextView>("managed-search-output").text.contains("搜索结果：结果：B"))
        assertEquals("活动任务：0", view<TextView>("managed-tasks").text.toString())
    }

    @Test fun refreshDoubleClickProducesOnlyFirstRequestAndOneEffect() = runTest(dispatcher) {
        drainMain()
        repeat(2) { view<View>("managed-refresh").performClick() }
        advanceTimeBy(1_001)
        drainMain()

        assertTrue(view<TextView>("managed-refresh-output").text.contains("第 1 次刷新完成"))
        assertEquals("最近一次输出：刷新完成", view<TextView>("managed-effect").text.toString())
    }

    @Test fun parallelPageKeepsLoadingUntilItsLastRegionFinishesOrIsCancelled() = runTest(dispatcher) {
        drainMain()
        view<View>("managed-parallel").performClick()
        advanceTimeBy(1_001)
        drainMain()
        assertEquals("活动任务：1", view<TextView>("managed-tasks").text.toString())
        assertEquals("左区：无；右区：右区数据", view<TextView>("managed-parallel-output").text.toString())

        view<View>("managed-cancel-left").performClick()
        drainMain()

        assertEquals("活动任务：0", view<TextView>("managed-tasks").text.toString())
        assertEquals("左区：无；右区：右区数据", view<TextView>("managed-parallel-output").text.toString())
    }

    @Test fun recreationReadsRetainedStateWithoutReplayingOldEffect() = runTest(dispatcher) {
        drainMain()
        view<View>("managed-refresh").performClick()
        advanceTimeBy(1_001)
        drainMain()
        assertEquals("最近一次输出：刷新完成", view<TextView>("managed-effect").text.toString())

        controller.configurationChange(Configuration(controller.get().resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        })
        drainMain()

        assertTrue(view<TextView>("managed-refresh-output").text.contains("第 1 次刷新完成"))
        assertEquals("最近一次输出：无", view<TextView>("managed-effect").text.toString())
    }

    @Test fun restoringInputDoesNotRestartACompletedSearch() = runTest(dispatcher) {
        drainMain()
        view<View>("managed-search-interleave").performClick()
        advanceTimeBy(151)
        drainMain()
        assertEquals("活动任务：0", view<TextView>("managed-tasks").text.toString())

        controller.configurationChange(Configuration(controller.get().resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        })
        drainMain()

        assertTrue(view<TextView>("managed-search-output").text.contains("搜索结果：结果：B"))
        assertEquals("活动任务：0", view<TextView>("managed-tasks").text.toString())
    }

    private fun TestScope.drainMain() { repeat(4) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() } }
    private fun <T : View> view(tag: String): T = controller.get().window.decorView.findViewWithTag(tag)
}
