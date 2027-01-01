/**
 * @projectName com.lzq.dusk.core.system
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:39
 * @version 2.8.0
 * @description 验证离线阅读摘要的复数分支、当地日期和数字格式
 *
 * 从打包资源生成真实文案，覆盖系统提供逐应用语言前后的两个版本。
 */
package com.lzq.dusk.core.system

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.format.FormatStyle
import java.util.Locale
import java.util.MissingFormatArgumentException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34])
class DuskLocalizerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun chineseSummaryUsesLocalDayAndGroupedSize() {
        // region snippet:adaptive.summary
        val localizer = DuskAppearanceController(initialLocaleTag = "zh-CN").localizer(context)
        val date = localizer.date(0L, ZoneId.of("Asia/Shanghai"), FormatStyle.LONG)
        val size = localizer.number(1234.5)

        assertEquals("1970年1月1日已下载 0 篇文章，共 1,234.5 兆字节",
            localizer.plural(R.plurals.dusk_download_summary, 0, date, size))
        // endregion snippet:adaptive.summary
        assertEquals("1969年12月31日", localizer.date(0L, ZoneId.of("America/Los_Angeles"), FormatStyle.LONG))
    }

    @Test
    fun englishResourcesSelectSingularOnlyForOneWithoutChangingHost() {
        val original = context.resources.configuration.locales
        val processLocale = Locale.getDefault()
        val localizer = DuskAppearanceController(initialLocaleTag = "en-US").localizer(context)
        val size = localizer.number(1234.5)

        fun summary(count: Int) = localizer.plural(R.plurals.dusk_download_summary, count, "2026-12-15", size)

        assertEquals("On 2026-12-15, 1 article was downloaded (1,234.5 MB total)", summary(1))
        assertEquals("On 2026-12-15, 2 articles were downloaded (1,234.5 MB total)", summary(2))
        assertEquals("On 2026-12-15, 0 articles were downloaded (1,234.5 MB total)", summary(0))
        assertEquals(original, context.resources.configuration.locales)
        assertEquals(processLocale, Locale.getDefault())
    }

    @Test
    fun germanOnlyWithoutHostOverridesUsesDefaultChineseResources() {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.GERMANY) }
        val german = context.createConfigurationContext(configuration)
        assertEquals(listOf(Locale.GERMANY), (0 until german.resources.configuration.locales.size())
            .map { german.resources.configuration.locales[it] })
        val localizer = DuskAppearanceController().localizer(german)

        assertEquals("上次运行异常退出。可将异常类型和发生时间发送给开发者，帮助排查问题。",
            german.getString(R.string.dusk_recovery_message))
        assertEquals("发送诊断并继续", german.getString(R.string.dusk_recovery_report))
        assertEquals("直接继续", german.getString(R.string.dusk_recovery_skip))
        for (count in 0..2) {
            assertEquals("15.12.2026已下载 $count 篇文章，共 1.234,5 兆字节",
                localizer.plural(R.plurals.dusk_download_summary, count, "15.12.2026", "1.234,5"))
        }
    }

    @Test
    fun followingSystemUsesSuppliedConfiguration() {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.GERMANY) }
        val localizer = DuskAppearanceController().localizer(context.createConfigurationContext(configuration))

        assertEquals("-1.234,5", localizer.number(-1234.5))
    }

    @Test
    fun missingSummaryArgumentsFailAtCallSite() {
        val localizer = DuskAppearanceController(initialLocaleTag = "zh-CN").localizer(context)

        assertThrows(MissingFormatArgumentException::class.java) {
            localizer.plural(R.plurals.dusk_download_summary, 1)
        }
    }
}
