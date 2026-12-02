package com.example.duskmvx.catalog.completion1290_pureutils

import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * @projectName DuskMVX
 * @version 1.0.0
 * @description TimeUtils 剩余公开重载的外部消费者验证。
 *
 * 所有默认格式重载都在固定 UTC 默认时区下执行，预期值由固定毫秒或显式格式推导，
 * 不依赖宿主本地时间；每个用例都包含实际调用与可独立失败的语义断言。
 */
class TimeUtilsRemainingConsumerTest {
    private lateinit var previousTimeZone: TimeZone

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    /** 固定默认时区并预热工具类，使“刚刚”等时间敏感断言不受首次类加载影响。 */
    @Before
    fun useUtcAsDefaultTimeZone() {
        previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(utc)
        TimeUtils.getSafeDateFormat("yyyy-MM-dd HH:mm:ss")
    }

    /** 恢复宿主时区，避免影响同 JVM 内的其他用例。 */
    @After
    fun restoreHostTimeZone() {
        TimeZone.setDefault(previousTimeZone)
    }

    /** 默认模式 `yyyy-MM-dd HH:mm:ss` 的 UTC 形式。 */
    private fun utcDefaultFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = utc }

    /** 指定模式的 UTC 形式。 */
    private fun utcPattern(pattern: String): SimpleDateFormat =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = utc }

    /** 1970-01-01 12:00 UTC 是星期四；同时验证中文/美国星期与 Date 重载。 */
    @Test
    fun chineseAndUsWeekLongOverloadsUseFixedInstant() {
        val thursdayNoon = 43_200_000L

        assertEquals("周四", TimeUtils.getChineseWeek(thursdayNoon))
        assertEquals("Thursday", TimeUtils.getUSWeek(thursdayNoon))
        assertEquals("周四", TimeUtils.getChineseWeek(Date(thursdayNoon)))
        assertEquals("周四", TimeUtils.getChineseWeek(utcDefaultFormat().format(Date(thursdayNoon))))
    }

    /** 默认模式字符串重载按 UTC 解析到固定日历字段。 */
    @Test
    fun calendarFieldFromDefaultPatternString() {
        assertEquals(1970, TimeUtils.getValueByCalendarField("1970-01-01 00:00:00", Calendar.YEAR))
        assertEquals(
            Calendar.JANUARY,
            TimeUtils.getValueByCalendarField("1970-01-01 00:00:00", Calendar.MONTH),
        )
        assertEquals(
            Calendar.THURSDAY,
            TimeUtils.getValueByCalendarField("1970-01-01 12:00:00", Calendar.DAY_OF_WEEK),
        )
    }

    /** 带模式字符串的重载使用调用方提供的模式，并保留解析失败边界。 */
    @Test
    fun patternStringOverloadsParseWithSuppliedPattern() {
        val pattern = "yyyy/MM/dd HH:mm"

        assertEquals(0L, TimeUtils.string2Millis("1970/01/01 00:00", pattern))
        assertEquals(Date(0L), TimeUtils.string2Date("1970/01/01 00:00", pattern))
        assertEquals(-1L, TimeUtils.string2Millis("not-a-time", pattern))
        assertNull(TimeUtils.string2Date("not-a-time", pattern))
    }

    /** 默认格式的 getString 毫秒/日期重载输出精确的平移后时间。 */
    @Test
    fun stringSpanOverloadsFormatShiftedInstants() {
        assertEquals("1970-01-01 00:00:01", TimeUtils.getString(0L, 1L, TimeConstants.SEC))
        assertEquals("1970-01-01 00:00:01", TimeUtils.getString(Date(0L), 1L, TimeConstants.SEC))
        assertEquals("1970-01-01 01:01:01", TimeUtils.getString(0L, 3_661L, TimeConstants.SEC))
    }

    /** 毫秒差值重载按精度输出天/小时/分钟。 */
    @Test
    fun fitTimeSpanMillisecondOverloadReportsWholeUnits() {
        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpan(3_661_000L, 0L, 3))
        assertEquals("1天1小时1分钟", TimeUtils.getFitTimeSpan(90_061_000L, 0L, 3))
        assertNull(TimeUtils.getFitTimeSpan(3_661_000L, 0L, 0))
    }

    /** 以当前时钟为基准的四种时间差重载测量整秒差值。 */
    @Test
    fun timeSpanByNowOverloadsMeasureAgainstCurrentClock() {
        val wholeSecondFiveSecondsAgo = System.currentTimeMillis() / 1000L * 1000L - 5_000L
        val format = utcDefaultFormat()

        assertTrue(
            TimeUtils.getTimeSpanByNow(wholeSecondFiveSecondsAgo, TimeConstants.SEC) in -6L..-5L,
        )
        assertTrue(
            TimeUtils.getTimeSpanByNow(Date(wholeSecondFiveSecondsAgo), TimeConstants.SEC) in
                -6L..-5L,
        )
        assertTrue(
            TimeUtils.getTimeSpanByNow(
                format.format(Date(wholeSecondFiveSecondsAgo)),
                TimeConstants.SEC,
            ) in -6L..-5L,
        )
        assertTrue(
            TimeUtils.getTimeSpanByNow(
                format.format(Date(wholeSecondFiveSecondsAgo)),
                format,
                TimeConstants.SEC,
            ) in -6L..-5L,
        )
    }

    /** 以当前时钟为基准的四种适配时间差重载输出整单位文本。 */
    @Test
    fun fitTimeSpanByNowOverloadsReportWholeUnits() {
        val target = System.currentTimeMillis() + 3_661_000L
        val format = utcDefaultFormat()

        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpanByNow(target, 3))
        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpanByNow(Date(target), 3))
        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpanByNow(format.format(Date(target)), 3))
        assertEquals(
            "1小时1分钟",
            TimeUtils.getFitTimeSpanByNow(format.format(Date(target)), format, 3),
        )
    }

    /** 友好时间差四种重载对当前时刻都返回“刚刚”，并对两天前返回固定日期。 */
    @Test
    fun friendlyTimeSpanByNowOverloadsDescribeCurrentInstant() {
        val format = utcDefaultFormat()

        assertEquals("刚刚", TimeUtils.getFriendlyTimeSpanByNow(System.currentTimeMillis()))
        assertEquals("刚刚", TimeUtils.getFriendlyTimeSpanByNow(Date()))
        assertEquals("刚刚", TimeUtils.getFriendlyTimeSpanByNow(format.format(Date())))
        assertEquals("刚刚", TimeUtils.getFriendlyTimeSpanByNow(format.format(Date()), format))

        val twoDaysAgo = System.currentTimeMillis() - 2 * TimeConstants.DAY
        assertEquals(
            utcPattern("yyyy-MM-dd").format(Date(twoDaysAgo)),
            TimeUtils.getFriendlyTimeSpanByNow(twoDaysAgo),
        )
    }

    /** 四个 isAm 与四个 isPm 重载在固定上午/下午时刻给出互斥结果。 */
    @Test
    fun amPmOverloadsAndPropertyDistinguishFixedDayHalves() {
        val morning = 32_400_000L // 1970-01-01 09:00 UTC
        val afternoon = 54_000_000L // 1970-01-01 15:00 UTC
        val format = utcDefaultFormat()

        assertTrue(TimeUtils.isAm(morning))
        assertFalse(TimeUtils.isAm(afternoon))
        assertTrue(TimeUtils.isAm(format.format(Date(morning))))
        assertFalse(TimeUtils.isAm(format.format(Date(afternoon))))
        assertTrue(TimeUtils.isAm(format.format(Date(morning)), format))
        assertTrue(TimeUtils.isAm(Date(morning)))
        assertFalse(TimeUtils.isAm(Date(afternoon)))

        assertTrue(TimeUtils.isPm(afternoon))
        assertFalse(TimeUtils.isPm(morning))
        assertTrue(TimeUtils.isPm(format.format(Date(afternoon))))
        assertTrue(TimeUtils.isPm(format.format(Date(afternoon)), format))
        assertTrue(TimeUtils.isPm(Date(afternoon)))
        assertEquals(!TimeUtils.isAm(TimeUtils.nowMills), TimeUtils.isPm)
    }

    /** 毫秒闰年重载按该毫秒所在年份判断。 */
    @Test
    fun leapYearMillisecondOverloadUsesDateYear() {
        assertTrue(TimeUtils.isLeapYear(946_684_800_000L)) // 2000-01-01
        assertFalse(TimeUtils.isLeapYear(978_307_200_000L)) // 2001-01-01
    }

    /** 毫秒/字符串 isToday 重载接受当天并拒绝 1970 年。 */
    @Test
    fun isTodayOverloadsAcceptCurrentAndRejectEpoch() {
        assertTrue(TimeUtils.isToday(TimeUtils.nowMills))
        assertTrue(TimeUtils.isToday(utcDefaultFormat().format(Date())))
        assertFalse(TimeUtils.isToday(0L))
        assertFalse(TimeUtils.isToday("1970-01-01 00:00:00"))
    }

    /** 当前时钟加时间差的可观察区间覆盖 getDateByNow。 */
    @Test
    fun getDateByNowAddsSpanToCurrentClock() {
        val before = System.currentTimeMillis()

        val date = TimeUtils.getDateByNow(1L, TimeConstants.SEC)

        val after = System.currentTimeMillis()
        assertTrue(date.time >= before + 1_000L)
        assertTrue(date.time <= after + 1_000L)
    }

    /** getStringByNow 的默认与显式格式重载输出可回解到当前时钟加时间差。 */
    @Test
    fun getStringByNowOverloadsFormatShiftedCurrentClock() {
        val pattern = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"
        val before = System.currentTimeMillis()

        val defaultText = TimeUtils.getStringByNow(1L, TimeConstants.SEC)
        val explicitText = TimeUtils.getStringByNow(1L, utcDefaultFormat(), TimeConstants.SEC)

        val after = System.currentTimeMillis()
        assertTrue(defaultText.matches(Regex(pattern)))
        assertTrue(utcDefaultFormat().parse(defaultText)!!.time in before..(after + 1_000L))
        assertTrue(explicitText.matches(Regex(pattern)))
        assertTrue(utcDefaultFormat().parse(explicitText)!!.time in before..(after + 1_000L))
    }
}
