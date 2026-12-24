/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 14:10
 * @version 2.3.1
 * @description: 页面宿主回调更新测试
 *
 * 效果协程的启动键不包含回调，重组换掉 onEffect / onExposure 后必须调用新回调：
 * 否则宿主在重组中替换回调（如切换到新的导航/埋点实例）后仍会调到旧闭包。
 */
package com.lzq.dusk.compose.screen

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.lzq.dusk.core.state.PageController
import com.lzq.dusk.core.util.DuskDispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskScreenHostCallbackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controller = PageController<Int, String>(0, MainDispatchers)

    @After
    fun tearDown() {
        controller.close()
    }

    @Test
    fun effectCollectorUsesLatestCallbackAfterRecomposition() {
        val effects = mutableListOf<Int>()
        var version by mutableStateOf(1)
        compose.setContent {
            val current = version
            DuskScreenHost(controller = controller, onEffect = { effects += current }) { }
        }
        compose.waitForIdle()

        version = 2
        compose.waitForIdle()
        compose.runOnIdle { controller.tryEmitEffect("tap") }
        compose.waitForIdle()

        assertEquals("重组后必须调用最新的 onEffect，实际：$effects", listOf(2), effects)
    }

    @Test
    fun exposureUsesLatestCallbackWhenEffectRestarts() {
        val exposures = mutableListOf<Int>()
        var version by mutableStateOf(1)
        var key by mutableStateOf("screen-a")
        compose.setContent {
            val current = version
            DuskScreenHost(
                controller = controller,
                exposureKey = key,
                onExposure = { exposures += current },
                onEffect = {},
            ) { }
        }
        compose.waitForIdle()
        assertEquals("首次曝光必须使用当时的回调", listOf(1), exposures)

        version = 2
        key = "screen-b"
        compose.waitForIdle()

        assertEquals("曝光协程重启后必须调用最新的 onExposure，实际：$exposures", listOf(1, 2), exposures)
    }

    @Test
    fun exposureUsesLatestCallbackWhenScreenStartsAfterRecomposition() {
        val exposures = mutableListOf<Int>()
        var version by mutableStateOf(1)
        // 页面在非 STARTED 状态组合（例如后台恢复前被创建），回调在真正可见前被替换。
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.setContent {
            val current = version
            DuskScreenHost(
                controller = controller,
                exposureKey = "screen-a",
                onExposure = { exposures += current },
                onEffect = {},
            ) { }
        }
        compose.waitForIdle()
        assertTrue("未进入 STARTED 前不得曝光", exposures.isEmpty())

        version = 2
        compose.waitForIdle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        assertEquals("曝光必须调用进入可见时最新的回调，实际：$exposures", listOf(2), exposures)
    }

    /** 组合测试里页面控制器只需要一个可用的主线程调度器。 */
    private object MainDispatchers : DuskDispatchers {
        private val dispatcher: CoroutineDispatcher = Dispatchers.Main

        override val main: CoroutineDispatcher get() = dispatcher

        override val mainImmediate: CoroutineDispatcher get() = dispatcher

        override val io: CoroutineDispatcher get() = dispatcher

        override val default: CoroutineDispatcher get() = dispatcher
    }
}
