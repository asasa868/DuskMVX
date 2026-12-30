/**
 * @projectName com.lzq.dusk.compose.theme
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:43
 * @version 2.8.0
 * @description 验证伪语言切换时主题资源、书写方向与数字展示同步更新
 *
 * 同一界面依次切换两种伪语言再恢复英语，检查旧配置是否污染下一次渲染。
 */
package com.lzq.dusk.compose.theme

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.R
import com.lzq.dusk.core.system.DuskLocalizer
import com.lzq.dusk.core.ui.DuskThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.NumberFormat
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPseudoLocaleTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun switchingPseudoLocalesReplacesResourcesAndDirectionTogether() {
        val requested = mutableStateOf("en-XA")
        var tag: String? = null
        var direction: LayoutDirection? = null
        var summary = ""
        compose.setContent {
            DuskAppTheme(themeMode = DuskThemeMode.LIGHT, systemDark = false, localeTag = requested.value) {
                val resources = LocalResources.current
                val currentDirection = LocalLayoutDirection.current
                val localizer = DuskLocalizer(resources)
                val text = localizer.plural(R.plurals.dusk_download_summary, 2, "2026-12-15", localizer.number(1234.5))
                SideEffect {
                    tag = resources.configuration.locales[0]?.toLanguageTag()
                    direction = currentDirection
                    summary = text
                }
            }
        }

        fun verify(expectedTag: String, expectedDirection: LayoutDirection) = compose.runOnIdle {
            assertEquals(expectedTag, tag)
            assertEquals(expectedDirection, direction)
            val number = NumberFormat.getNumberInstance(Locale.forLanguageTag(expectedTag)).format(1234.5)
            assertTrue(summary, summary.contains(number))
            assertTrue(summary, summary.contains("2026-12-15"))
        }

        verify("en-XA", LayoutDirection.Ltr)
        compose.runOnIdle { requested.value = "ar-XB" }
        verify("ar-XB", LayoutDirection.Rtl)
        compose.runOnIdle { requested.value = "en-US" }
        verify("en-US", LayoutDirection.Ltr)
        assertEquals("On 2026-12-15, 2 articles were downloaded (1,234.5 MB total)", summary)
    }
}
