package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:02:41+08:00
 * @version 1.0.0
 * @description TimeUtils 相对当前时刻的时间差、友好描述、偏移格式化与模式解析各重载的外部消费者示例。
 *
 * 前置条件：默认时区固定为 UTC 并在结束后恢复；相对“现在”的用例在目标时刻上额外留 30 秒余量，
 * 使整数截断不受执行耗时影响；字符串重载使用秒级默认格式或显式 UTC 格式。
 */
class TimeSpanFinal27Test {
    private val previousZone: TimeZone = TimeZone.getDefault()
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val slashFormat: SimpleDateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.US).apply { timeZone = utc }
    private val defaultFormat: SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = utc }
    private val threeHoursAhead: Long get() = System.currentTimeMillis() + 3 * 3_600_000L + 30_000L
    private val twoDaysThreeHoursAhead: Long get() = System.currentTimeMillis() + 2 * 86_400_000L + 3 * 3_600_000L + 30_000L
    private val fiveMinutesAgo: Long get() = System.currentTimeMillis() - 330_000L

    @Before fun fixUtc() = TimeZone.setDefault(utc)

    @After fun restoreZone() = TimeZone.setDefault(previousZone)

    /** 毫秒重载：3 小时 30 秒后按小时截断为 3。 */
    @Test fun timeSpanByNowFromMillis() {
        val actual = TimeUtils.getTimeSpanByNow(threeHoursAhead, TimeConstants.HOUR)
        assertEquals(3L, actual)
    }

    /** 默认格式字符串重载：按小时截断为 3。 */
    @Test fun timeSpanByNowFromText() {
        val text: String = defaultFormat.format(Date(threeHoursAhead))
        val actual = TimeUtils.getTimeSpanByNow(text, TimeConstants.HOUR)
        assertEquals(3L, actual)
    }

    /** 自定义格式字符串重载：按小时截断为 3。 */
    @Test fun timeSpanByNowFromTextWithFormat() {
        val text: String = slashFormat.format(Date(threeHoursAhead))
        val actual = TimeUtils.getTimeSpanByNow(text, slashFormat, TimeConstants.HOUR)
        assertEquals(3L, actual)
    }

    /** Date 重载：按小时截断为 3。 */
    @Test fun timeSpanByNowFromDate() {
        val date: Date = Date(threeHoursAhead)
        val actual = TimeUtils.getTimeSpanByNow(date, TimeConstants.HOUR)
        assertEquals(3L, actual)
    }

    /** 毫秒重载：精度 2 只输出天与小时。 */
    @Test fun fitTimeSpanByNowFromMillis() {
        val actual = TimeUtils.getFitTimeSpanByNow(twoDaysThreeHoursAhead, 2)
        assertEquals("2天3小时", actual)
    }

    /** 默认格式字符串重载：精度 2 只输出天与小时。 */
    @Test fun fitTimeSpanByNowFromText() {
        val text: String = defaultFormat.format(Date(twoDaysThreeHoursAhead))
        val actual = TimeUtils.getFitTimeSpanByNow(text, 2)
        assertEquals("2天3小时", actual)
    }

    /** 自定义格式字符串重载：精度 2 只输出天与小时。 */
    @Test fun fitTimeSpanByNowFromTextWithFormat() {
        val text: String = slashFormat.format(Date(twoDaysThreeHoursAhead))
        val actual = TimeUtils.getFitTimeSpanByNow(text, slashFormat, 2)
        assertEquals("2天3小时", actual)
    }

    /** Date 重载：精度 2 只输出天与小时。 */
    @Test fun fitTimeSpanByNowFromDate() {
        val date: Date = Date(twoDaysThreeHoursAhead)
        val actual = TimeUtils.getFitTimeSpanByNow(date, 2)
        assertEquals("2天3小时", actual)
    }

    /** 毫秒重载：5 分 30 秒前描述为“5分钟前”。 */
    @Test fun friendlyTimeSpanByNowFromMillis() {
        val actual = TimeUtils.getFriendlyTimeSpanByNow(fiveMinutesAgo)
        assertEquals("5分钟前", actual)
    }

    /** 默认格式字符串重载：5 分 30 秒前描述为“5分钟前”。 */
    @Test fun friendlyTimeSpanByNowFromText() {
        val text: String = defaultFormat.format(Date(fiveMinutesAgo))
        val actual = TimeUtils.getFriendlyTimeSpanByNow(text)
        assertEquals("5分钟前", actual)
    }

    /** Date 重载：5 分 30 秒前描述为“5分钟前”。 */
    @Test fun friendlyTimeSpanByNowFromDate() {
        val date: Date = Date(fiveMinutesAgo)
        val actual = TimeUtils.getFriendlyTimeSpanByNow(date)
        assertEquals("5分钟前", actual)
    }

    /** 默认格式字符串重载：当前时刻文本属于今天。 */
    @Test fun todayFromText() {
        val text: String = defaultFormat.format(Date())
        val actual = TimeUtils.isToday(text)
        assertTrue(actual)
    }

    /** Date 偏移毫秒：纪元加 90 秒。 */
    @Test fun millisShiftedFromDate() {
        val epoch: Date = Date(0L)
        val actual = TimeUtils.getMillis(epoch, 90L, TimeConstants.SEC)
        assertEquals(90_000L, actual)
    }

    /** Date 偏移后按默认格式输出。 */
    @Test fun stringShiftedFromDate() {
        val epoch: Date = Date(0L)
        val actual = TimeUtils.getString(epoch, 90L, TimeConstants.SEC)
        assertEquals("1970-01-01 00:01:30", actual)
    }

    /** Date 偏移后按指定格式输出。 */
    @Test fun stringShiftedFromDateWithFormat() {
        val epoch: Date = Date(0L)
        val actual = TimeUtils.getString(epoch, slashFormat, 3_661L, TimeConstants.SEC)
        assertEquals("1970/01/01 01:01:01", actual)
    }

    /** 指定格式输出当前时刻：解析结果落在调用前后的时钟区间内。 */
    @Test fun nowStringWithFormatFallsInClockWindow() {
        val before = System.currentTimeMillis() / 1000L * 1000L
        val actual = TimeUtils.getNowString(slashFormat)
        val parsed = slashFormat.parse(actual)!!.time
        assertTrue(parsed in before..System.currentTimeMillis())
    }

    /** nowString 属性按默认格式输出当前时刻：解析结果落在时钟区间内。 */
    @Test fun nowStringPropertyFallsInClockWindow() {
        val before = System.currentTimeMillis() / 1000L * 1000L
        val actual = TimeUtils.nowString
        val parsed = defaultFormat.parse(actual)!!.time
        assertTrue(parsed in before..System.currentTimeMillis())
    }

    /** 模式字符串解析为 Date：纪元后一天零点。 */
    @Test fun string2DateWithPattern() {
        val actual = TimeUtils.string2Date("1970/01/02 00:00", "yyyy/MM/dd HH:mm")
        assertEquals(86_400_000L, actual?.time)
    }

    /** 模式字符串解析为毫秒：纪元后一天零点。 */
    @Test fun string2MillisWithPattern() {
        val actual = TimeUtils.string2Millis("1970/01/02 00:00", "yyyy/MM/dd HH:mm")
        assertEquals(86_400_000L, actual)
    }
}
