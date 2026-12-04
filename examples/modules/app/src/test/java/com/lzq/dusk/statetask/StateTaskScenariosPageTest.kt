package com.lzq.dusk.statetask

import android.app.Application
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

/** 直接点击真实页面控件并断言文本，避免只有模型夹具而无消费者接线。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class StateTaskScenariosPageTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var controller: ActivityController<StateTaskScenariosActivity>

    @Before fun openPage() {
        Dispatchers.setMain(dispatcher)
        controller = Robolectric.buildActivity(StateTaskScenariosActivity::class.java).setup()
    }

    @After fun closePage() {
        controller.pause().stop().destroy()
        dispatcher.scheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        Dispatchers.resetMain()
    }

    @Test fun searchControlsDisplayStaleAAfterFastB() = runTest(dispatcher) {
        view<View>("search-interleave").performClick()
        drainMain()
        advanceTimeBy(151)
        drainMain()
        assertTrue(view<TextView>("search-output").text.contains("显示：结果：B"))

        advanceTimeBy(1_350)
        drainMain()

        val displayed = view<TextView>("search-output").text.toString()
        assertTrue(displayed.contains("当前输入：B"))
        assertTrue(displayed.contains("显示：结果：A"))
    }

    @Test fun refreshControlsRenderSecondRealRequestAfterDoubleClick() = runTest(dispatcher) {
        repeat(2) { view<View>("refresh-submit").performClick() }
        drainMain()
        assertEquals("刷新状态：加载中", view<TextView>("refresh-status").text.toString())

        advanceTimeBy(1_001)
        drainMain()

        assertEquals("第 2 次刷新完成", view<TextView>("refresh-output").text.toString())
        assertEquals("刷新状态：成功", view<TextView>("refresh-status").text.toString())
    }

    @Test fun parallelControlsExposeEarlyGlobalSuccessAndNeutralSourceCancellation() = runTest(dispatcher) {
        view<View>("parallel-submit").performClick()
        drainMain()
        advanceTimeBy(1_001)
        drainMain()
        assertEquals("总状态：成功", view<TextView>("parallel-status").text.toString())
        assertEquals("左区：无；右区：右区数据", view<TextView>("parallel-output").text.toString())

        view<View>("parallel-cancel").performClick()
        drainMain()

        assertEquals("总状态：空闲", view<TextView>("parallel-status").text.toString())
        advanceTimeBy(3_000)
        drainMain()
        assertEquals("左区：无；右区：右区数据", view<TextView>("parallel-output").text.toString())
    }

    @Test fun parallelErrorControlDisplaysOnlyRightRegionError() = runTest(dispatcher) {
        view<View>("parallel-error").performClick()
        drainMain()
        advanceTimeBy(1_001)
        drainMain()
        assertEquals("总状态：错误：右区离线", view<TextView>("parallel-status").text.toString())

        advanceTimeBy(2_000)
        drainMain()

        assertEquals("左区：左区数据；右区：右区离线", view<TextView>("parallel-output").text.toString())
        assertEquals("总状态：成功", view<TextView>("parallel-status").text.toString())
    }

    private fun TestScope.drainMain() {
        repeat(4) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() }
    }

    private fun <T : View> view(tag: String): T =
        controller.get().window.decorView.findViewWithTag(tag)
}
