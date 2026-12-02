package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import com.lzq.dawn.util.throwable.ThrowableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T00:00:00+08:00
 * @version 0.0.32
 * @description 验证公开时间日历和异常堆栈工具的确定性用法。
 */
class TimeThrowableAlgorithmApiTest {
    @Test
    fun defaultDateOverloadsAndCalendarHelpersUseExpectedValues() {
        val format = TimeUtils.getSafeDateFormat("yyyy-MM-dd HH:mm:ss")
        val previousFormatTimeZone = format.timeZone
        val previousLenient = format.isLenient
        val previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            format.timeZone = TimeZone.getTimeZone("UTC")
            format.isLenient = false
            val leapDay = "2000-02-29 12:34:56"
            val expectedMillis = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
                clear()
                set(2000, Calendar.FEBRUARY, 29, 12, 34, 56)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val expectedDate = Date(expectedMillis)

            assertEquals(expectedMillis, TimeUtils.string2Millis(leapDay))
            assertEquals(expectedDate, TimeUtils.string2Date(leapDay))
            assertEquals(leapDay, TimeUtils.millis2String(expectedMillis))
            assertEquals(leapDay, TimeUtils.date2String(expectedDate))
            assertTrue(TimeUtils.isLeapYear(leapDay))
            assertFalse(TimeUtils.isLeapYear("1900-03-01 00:00:00"))
            assertTrue(TimeUtils.isLeapYear(expectedDate))
            assertFalse(TimeUtils.isLeapYear(1900))

            assertEquals("周二", TimeUtils.getChineseWeek(leapDay))
            assertEquals("Tuesday", TimeUtils.getUSWeek(leapDay))
            assertEquals("龙", TimeUtils.getChineseZodiac(leapDay))
            assertEquals("龙", TimeUtils.getChineseZodiac(expectedDate))
            assertEquals("龙", TimeUtils.getChineseZodiac(expectedMillis))
            assertEquals("龙", TimeUtils.getChineseZodiac(2000))
            assertEquals("水瓶座", TimeUtils.getZodiac(2, 18))
            assertEquals("双鱼座", TimeUtils.getZodiac(leapDay))
            assertEquals("双鱼座", TimeUtils.getZodiac(expectedDate))
            assertEquals("双鱼座", TimeUtils.getZodiac(expectedMillis))
        } finally {
            format.timeZone = previousFormatTimeZone
            format.isLenient = previousLenient
            TimeZone.setDefault(previousTimeZone)
        }
    }

    @Test
    fun getMillisByNowAddsItsSpanWithinTheObservedCallInterval() {
        val before = System.currentTimeMillis()
        val actual = TimeUtils.getMillisByNow(125L, TimeConstants.MSEC)
        val after = System.currentTimeMillis()

        assertTrue(actual >= before + 125L)
        assertTrue(actual <= after + 125L)

        val beforeSeconds = System.currentTimeMillis()
        val oneSecondAhead = TimeUtils.getMillisByNow(1L, TimeConstants.SEC)
        val afterSeconds = System.currentTimeMillis()
        assertTrue(oneSecondAhead >= beforeSeconds + 1_000L)
        assertTrue(oneSecondAhead <= afterSeconds + 1_000L)
    }

    @Test
    fun fullStackTraceIncludesCauseAndItsNonSharedFrames() {
        val sharedFrame = StackTraceElement("sample.Shared", "call", "Shared.kt", 1)
        val cause = IllegalArgumentException("root").apply {
            stackTrace = arrayOf(sharedFrame)
        }
        val outerFrame = StackTraceElement("sample.Outer", "run", "Outer.kt", 20)
        val outer = IllegalStateException("outer", cause).apply {
            stackTrace = arrayOf(outerFrame, sharedFrame)
        }

        val trace = ThrowableUtils.getFullStackTrace(outer)

        assertTrue(trace.contains("java.lang.IllegalStateException: outer"))
        assertTrue(trace.contains("java.lang.IllegalArgumentException: root"))
        assertTrue(trace.contains("sample.Outer.run(Outer.kt:20)"))
        assertTrue(trace.contains("sample.Shared.call(Shared.kt:1)"))
        assertEquals(1, trace.split("sample.Shared.call(Shared.kt:1)").size - 1)
        assertFalse(trace.isEmpty())
    }
}
