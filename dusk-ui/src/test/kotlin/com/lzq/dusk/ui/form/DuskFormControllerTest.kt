/**
 * @projectName com.lzq.dusk.ui.form
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 表单状态测试
 *
 * 覆盖空表单、重复注册、规则优先级、未编辑字段与提交快照。
 */
package com.lzq.dusk.ui.form

import org.junit.Assert.*
import org.junit.Test

class DuskFormControllerTest {
    private val form = DuskFormController()

    @Test fun invalidRegistrationDoesNotOverwriteInput() {
        assertFalse(form.submit { fail() })
        assertThrows(IllegalArgumentException::class.java) { form.register(" ") }
        assertThrows(IllegalArgumentException::class.java) { form.update("missing", "x") }
        form.register("title", "原文")
        assertThrows(IllegalArgumentException::class.java) { form.register("title") }
        assertEquals("原文", form.value("title"))
    }

    @Test fun validateAllAndSubmitSnapshot() {
        form.register("title", " ", DuskFormRule.required("必填"), DuskFormRule.matches(Regex(".{2,}"), "太短"))
        form.register("body", "", DuskFormRule.required("正文缺失"))
        assertFalse(form.submit { fail() })
        assertEquals("title", form.firstInvalid)
        assertEquals("必填", form.error("title"))
        assertEquals("正文缺失", form.error("body"))
        form.update("title", "短")
        assertEquals("太短", form.error("title"))
        form.update("title", "标题")
        assertEquals("body", form.firstInvalid)
        form.update("body", "正文")
        var saved = emptyMap<String, String>()
        assertTrue(form.submit { saved = it })
        form.update("title", "")
        assertEquals("标题", saved["title"])
        assertFalse(form.submit { fail() })
    }
}
