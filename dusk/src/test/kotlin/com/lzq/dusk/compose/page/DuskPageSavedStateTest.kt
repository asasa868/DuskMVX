/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:50
 * @version 2.5.0
 * @description: 页面状态恢复测试
 *
 * 覆盖句柄已有值还原、缺省回退初始值、变化写回、坏数据回退与滚动位置还原，
 * 以及编码结果为空时清理句柄键的边界。
 */
package com.lzq.dusk.compose.page

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPageSavedStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun restoresValueStoredInHandle() {
        val handle = SavedStateHandle(mapOf("query" to "已保存"))
        var state: MutableState<String>? = null

        compose.setContent {
            state = rememberDuskPageState("query", handle, initial = { "初始" })
        }
        compose.waitForIdle()

        assertEquals("进程重建后必须还原句柄里的值", "已保存", state?.value)
    }

    @Test
    fun missingKeyUsesInitialAndWritesBack() {
        val handle = SavedStateHandle()
        var state: MutableState<String>? = null

        compose.setContent {
            state = rememberDuskPageState("query", handle, initial = { "初始" })
        }
        compose.waitForIdle()

        assertEquals("没有历史值时使用初始值", "初始", state?.value)
        assertEquals("初始值必须写回句柄，后续重建才有一致快照", "初始", handle.get<String>("query"))
    }

    @Test
    fun changesAreWrittenBackToHandle() {
        val handle = SavedStateHandle()
        var state: MutableState<String>? = null

        compose.setContent {
            state = rememberDuskPageState("query", handle, initial = { "初始" })
        }
        compose.waitForIdle()

        compose.runOnIdle { state?.value = "新值" }
        compose.waitForIdle()

        assertEquals("变化必须写回句柄", "新值", state?.value)
        assertEquals("句柄里保存的必须是最新值", "新值", handle.get<String>("query"))
    }

    @Test
    fun corruptStoredValueFallsBackToInitial() {
        val handle = SavedStateHandle(mapOf("query" to "坏数据"))
        var state: MutableState<String>? = null

        compose.setContent {
            state = rememberDuskPageState("query", handle, saver = CorruptSaver, initial = { "初始" })
        }
        compose.waitForIdle()

        assertEquals("还原失败必须回退初始值而不是崩溃", "初始", state?.value)
        assertEquals("回退后的值要覆盖坏数据", "初始", handle.get<String>("query"))
    }

    @Test
    fun restoresLazyListScrollPosition() {
        val handle = SavedStateHandle(mapOf("list" to listOf(3, 0)))
        var state: MutableState<LazyListState>? = null

        compose.setContent {
            state = rememberDuskPageState("list", handle, saver = LazyListState.Saver, initial = { LazyListState() })
        }
        compose.waitForIdle()

        assertEquals("必须还原滚动位置", 3, state?.value?.firstVisibleItemIndex)
    }

    @Test
    fun unsaveableValueRemovesKey() {
        val handle = SavedStateHandle(mapOf("query" to "旧值"))
        var state: MutableState<String>? = null

        compose.setContent {
            state = rememberDuskPageState("query", handle, saver = DroppingSaver, initial = { "初始" })
        }
        compose.waitForIdle()

        assertEquals("无法编码的值仍要可用", "初始", state?.value)
        assertNull("编码结果为空的键必须从句柄移除，避免残留旧快照", handle.get<Any?>("query"))
    }

    /** 还原即失败的编码器，模拟句柄里存着与当前结构不兼容的旧快照。 */
    private object CorruptSaver : Saver<String, Any> {
        override fun SaverScope.save(value: String): Any = value

        override fun restore(value: Any): String = throw IllegalStateException("无法还原")
    }

    /** 永远不产出可保存结果的编码器。 */
    private object DroppingSaver : Saver<String, Any> {
        override fun SaverScope.save(value: String): Any? = null

        override fun restore(value: Any): String? = null
    }
}
