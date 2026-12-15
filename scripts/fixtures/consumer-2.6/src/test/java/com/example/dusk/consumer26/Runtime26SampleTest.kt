/**
 * @projectName com.example.dusk.consumer26
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15
 * @version 2.6.0
 * @description: 2.6 公开契约的外部消费单元测试
 *
 * 验证 2.6 宿主在 2.7 候选制品下表单、品牌对比度、操作模型与分页游标的行为不变。
 */
package com.example.dusk.consumer26

import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.ui.theme.duskContrast
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Runtime26SampleTest {
    @Test
    fun formValidatesRegistrationOrderAndSubmitsSnapshot() {
        val form = Runtime26Sample.noteForm()
        assertFalse(form.submit { error("不应提交") })
        assertEquals("title", form.firstInvalid)
        assertEquals("请输入标题", form.error("title"))
        form.update("title", "短")
        assertEquals("标题需要二至四十字", form.error("title"))
        form.update("title", "晨读笔记")
        form.update("body", "记录清晨读到的一段文字")
        var saved = emptyMap<String, String>()
        assertTrue(form.submit { saved = it })
        form.update("title", "")
        assertEquals("晨读笔记", saved["title"])
        assertEquals("记录清晨读到的一段文字", saved["body"])
    }

    @Test
    fun brandPaletteKeepsContrastOnLightAndDark() {
        val palette = Runtime26Sample.palette()
        for (scheme in listOf(palette.light, palette.dark)) {
            assertTrue(duskContrast(scheme.primary, scheme.onPrimary) >= 4.5f)
            assertTrue(duskContrast(scheme.onSurface, scheme.surface) >= 4.5f)
            assertTrue(duskContrast(scheme.outline, scheme.surface) >= 3f)
        }
        val actions = Runtime26Sample.actions()
        assertTrue(actions.first().enabled)
        assertFalse(actions.last().enabled)
    }

    @Test
    fun pageListRestoresThroughSavedCursor() = runBlocking {
        val dispatchers = object : DuskDispatchers {
            override val main: CoroutineDispatcher = Dispatchers.Unconfined
            override val mainImmediate: CoroutineDispatcher = Dispatchers.Unconfined
            override val io: CoroutineDispatcher = Dispatchers.Default
            override val default: CoroutineDispatcher = Dispatchers.Default
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val pages = PageListController<String>(
            pageSize = 2,
            dispatchers = dispatchers,
            scope = scope,
            loader = { page, _ -> listOf("$page-a", "$page-b") },
        )
        try {
            pages.restoreThrough(page = 2, maxPages = 5)?.join()
            val state = pages.state.value
            assertEquals(2, state.page)
            assertEquals(listOf("1-a", "1-b", "2-a", "2-b"), state.items)
        } finally {
            pages.close()
            scope.cancel()
        }
    }
}
