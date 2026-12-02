package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:10:00+08:00
 * @version 1.0.0
 * @description TimeUtils 字符串/日期/毫秒互转、星期与上下午判断、闰年、今天判断、距今时间跨度、适配跨度及当前时间字符串的外部消费者示例。
 *
 * 前置条件：无宿主依赖；固定时间字符串使用东八区可解析的 yyyy-MM-dd HH:mm:ss 模式。
 * 限制：距今跨度断言使用宽区间以容忍执行耗时，不验证毫秒级边界。
 */
class TimeRemainingFinal27Test {
    private val pattern = "yyyy-MM-dd HH:mm:ss"

    @Test fun stringConversionOverloadsKeepTheSameInstant() {
        val parsed = TimeUtils.string2Date("2024-02-29 13:45:00", pattern)!!
        val calendar = java.util.Calendar.getInstance().apply { time = parsed }
        assertEquals(2024, calendar.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, calendar.get(java.util.Calendar.MONTH))
        assertEquals(29, calendar.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(13, calendar.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(45, calendar.get(java.util.Calendar.MINUTE))
    }

    @Test fun chineseWeekOverloadsAgreeForTheSameInstant() {
        val parsed = TimeUtils.string2Date("2024-02-29 13:45:00", pattern)!!
        assertEquals(TimeUtils.getChineseWeek(parsed.time), TimeUtils.getChineseWeek(parsed))
        assertTrue(TimeUtils.getChineseWeek(parsed).isNotEmpty())
    }

    @Test fun usWeekNamesTheFixedThursday() {
        val parsed = TimeUtils.string2Date("2024-02-29 13:45:00", pattern)!!
        assertEquals("Thursday", TimeUtils.getUSWeek(parsed.time))
        assertEquals("Thursday", TimeUtils.getUSWeek(parsed))
    }

    @Test fun amAndPmFlagsFollowTheParsedHour() {
        val morning = TimeUtils.string2Date("2024-02-29 09:15:00", pattern)!!
        val afternoon = TimeUtils.string2Date("2024-02-29 13:45:00", pattern)!!
        assertTrue(TimeUtils.isAm("2024-02-29 09:15:00"))
        assertTrue(TimeUtils.isAm(morning))
        assertTrue(TimeUtils.isPm("2024-02-29 13:45:00"))
        assertTrue(TimeUtils.isPm(afternoon))
        val expectedPm = java.util.Calendar.getInstance().get(java.util.Calendar.AM_PM) == java.util.Calendar.PM
        assertEquals(expectedPm, TimeUtils.isPm)
    }

    @Test fun todayFlagDistinguishesNowFromFixedPast() {
        assertTrue(TimeUtils.isToday(TimeUtils.nowDate))
        assertFalse(TimeUtils.isToday("2000-01-01 00:00:00"))
        assertFalse(TimeUtils.isToday(TimeUtils.string2Date("2000-01-01 00:00:00", pattern)!!))
    }

    @Test fun leapYearRecognizesFebruaryTwentyNine() {
        assertTrue(TimeUtils.isLeapYear(TimeUtils.string2Date("2024-02-29 13:45:00", pattern)!!))
    }

    @Test fun timeSpanByNowOverloadsMeasureRecentSeconds() {
        val unit = TimeConstants.SEC
        val now = System.currentTimeMillis()
        val format = TimeUtils.getSafeDateFormat(pattern)
        val recentMillis = TimeUtils.getTimeSpanByNow(now + 5000, unit)
        val recentDate = TimeUtils.getTimeSpanByNow(Date(now + 5000), unit)
        val recentString = TimeUtils.getTimeSpanByNow(TimeUtils.millis2String(now + 5000, format), unit)
        val recentFormatted = TimeUtils.getTimeSpanByNow(TimeUtils.millis2String(now + 5000, format), format, unit)
        assertTrue(recentMillis in 4..60)
        assertTrue(recentDate in 4..60)
        assertTrue(recentString in 4..60)
        assertTrue(recentFormatted in 4..60)
    }

    @Test fun fitTimeSpanByNowUsesRequestedPrecision() {
        val format = TimeUtils.getSafeDateFormat(pattern)
        val stamp = TimeUtils.millis2String(System.currentTimeMillis() + 5000, format)
        val fit = TimeUtils.getFitTimeSpanByNow(stamp, format, 4)
        assertTrue(fit!!.endsWith("秒"))
    }

    @Test fun nowStringPropertiesUseDeclaredPatterns() {
        assertTrue(TimeUtils.nowString.matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        val slash = TimeUtils.getSafeDateFormat("yyyy/MM/dd")
        assertTrue(TimeUtils.getNowString(slash).matches(Regex("\\d{4}/\\d{2}/\\d{2}")))
    }
}
