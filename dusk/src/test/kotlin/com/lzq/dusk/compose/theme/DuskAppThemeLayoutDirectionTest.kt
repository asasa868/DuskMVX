/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 03:10
 * @version 2.3.2
 * @description: 主题层布局方向随语言标签切换
 *
 * `DuskAppTheme` 显式设置语言时必须同时下发 `LocalLayoutDirection`，
 * 否则阿拉伯语等 RTL 语言在 Compose 中仍按 LTR 排版；未设置语言时保持环境默认方向。
 */
package com.lzq.dusk.compose.theme

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.core.ui.DuskThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskAppThemeLayoutDirectionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun arabicLocaleProvidesRtlLayoutDirection() {
        var actual: LayoutDirection? = null

        compose.setContent {
            DuskAppTheme(themeMode = DuskThemeMode.LIGHT, systemDark = false, localeTag = "ar") {
                actual = LocalLayoutDirection.current
            }
        }
        compose.waitForIdle()

        assertEquals("阿拉伯语必须下发 RTL 布局方向", LayoutDirection.Rtl, actual)
    }

    @Test
    fun nullLocaleKeepsEnvironmentLayoutDirection() {
        var actual: LayoutDirection? = null

        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                DuskAppTheme(themeMode = DuskThemeMode.LIGHT, systemDark = false, localeTag = null) {
                    actual = LocalLayoutDirection.current
                }
            }
        }
        compose.waitForIdle()

        assertEquals("跟随系统时不得覆盖环境布局方向", LayoutDirection.Ltr, actual)
    }

    @Test
    fun rtlLanguagesResolveToRtl() {
        listOf("ar", "he", "fa", "ur").forEach { tag ->
            assertEquals("$tag 必须解析为 RTL", LayoutDirection.Rtl, resolveDuskLayoutDirection(tag))
        }
    }

    @Test
    fun ltrLanguagesResolveToLtr() {
        listOf("en", "zh", "zh-CN").forEach { tag ->
            assertEquals("$tag 必须解析为 LTR", LayoutDirection.Ltr, resolveDuskLayoutDirection(tag))
        }
    }

    @Test
    fun absentLocaleResolvesToNull() {
        assertNull(resolveDuskLayoutDirection(null))
        assertNull(resolveDuskLayoutDirection(""))
        assertNull(resolveDuskLayoutDirection("   "))
    }
}
