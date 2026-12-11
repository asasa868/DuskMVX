/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面内容前置钩子回归
 *
 * 宿主需要在 `setContent` 之前准备依赖与启动参数；钩子必须在内容组合前执行且只执行一次。
 */
package com.lzq.dusk.compose.activity

import android.os.Bundle
import androidx.compose.runtime.Composable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 验证 `beforeSetContent` 的调用时机。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskComposeActivityHookTest {
    @Test
    fun beforeSetContentRunsOnceBeforeContent() {
        val controller = Robolectric.buildActivity(HookActivity::class.java)
        controller.setup()
        val activity = controller.get()
        assertEquals("钩子必须先于内容执行", "before", activity.events.first())
        assertEquals(1, activity.events.count { it == "before" })
        assertTrue(activity.events.contains("content"))
    }

    /** 记录钩子与内容执行顺序的测试页面。 */
    class HookActivity : DuskComposeActivity() {
        /** 执行顺序记录。 */
        val events = mutableListOf<String>()

        override fun beforeSetContent(savedInstanceState: Bundle?) {
            events += "before"
        }

        @Composable
        override fun content() {
            events += "content"
        }
    }
}
