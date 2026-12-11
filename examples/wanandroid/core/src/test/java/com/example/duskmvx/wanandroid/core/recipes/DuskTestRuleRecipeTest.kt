/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 测试规则配方自检
 *
 * 规则本身也要被真实用例执行，确认基座可用且全局浮层事件能记录。
 */
package com.example.duskmvx.wanandroid.core.recipes

import com.lzq.dusk.Dusk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** JUnit 4 规则自检。 */
class DuskTestRuleRecipeTest {
    @get:Rule
    val dusk = DuskTestRule()

    @Test
    fun ruleProvidesWorkingOverlayRecorder() {
        Dusk.snackbar("配方自检")
        assertEquals(listOf("配方自检"), dusk.harness.snackbars.snapshot().map { it.message })
    }
}
