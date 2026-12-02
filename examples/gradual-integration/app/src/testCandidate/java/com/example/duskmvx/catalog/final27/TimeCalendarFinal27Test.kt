package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:02:06+08:00
 * @version 1.0.0
 * @description TimeUtils 星期、生肖、星座、闰年、上下午与“今天”判断各重载的外部消费者示例。
 *
 * 前置条件：每个用例前把默认时区固定为 UTC、结束后恢复，避免宿主时区影响日期字段；
 * 固定时刻 2026-07-02（周四）09:00/12:00/15:00 UTC 与 2024-02-29 12:00 UTC。
 * 每个测试方法只调用一个重载，期望值来自日历事实，不由其他 TimeUtils 重载推出。
 */
class TimeCalendarFinal27Test {
    private val previousZone: TimeZone = TimeZone.getDefault()
    private val thursdayNoon: Long = 1_782_993_600_000L
    private val morning: Long = 1_782_982_800_000L
    private val afternoon: Long = 1_783_004_400_000L
    private val leapNoon: Long = 1_709_208_000_000L

    @Before fun fixUtc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After fun restoreZone() = TimeZone.setDefault(previousZone)

    /** 毫秒重载按中文短星期输出。 */
    @Test fun chineseWeekFromMillis() {
        val actual = TimeUtils.getChineseWeek(thursdayNoon)
        assertEquals("周四", actual)
    }

    /** Date 重载按中文短星期输出。 */
    @Test fun chineseWeekFromDate() {
        val date: Date = Date(thursdayNoon)
        val actual = TimeUtils.getChineseWeek(date)
        assertEquals("周四", actual)
    }

    /** 毫秒重载按美式完整星期输出。 */
    @Test fun usWeekFromMillis() {
        val actual = TimeUtils.getUSWeek(thursdayNoon)
        assertEquals("Thursday", actual)
    }

    /** 毫秒重载：2026 年对应生肖马。 */
    @Test fun chineseZodiacFromMillis() {
        val actual = TimeUtils.getChineseZodiac(thursdayNoon)
        assertEquals("马", actual)
    }

    /** 默认格式字符串重载：2026 年对应生肖马。 */
    @Test fun chineseZodiacFromText() {
        val actual = TimeUtils.getChineseZodiac("2026-07-02 12:00:00")
        assertEquals("马", actual)
    }

    /** Date 重载：2024 年对应生肖龙。 */
    @Test fun chineseZodiacFromDate() {
        val date: Date = Date(leapNoon)
        val actual = TimeUtils.getChineseZodiac(date)
        assertEquals("龙", actual)
    }

    /** 毫秒重载：7 月 2 日属巨蟹座。 */
    @Test fun zodiacFromMillis() {
        val actual = TimeUtils.getZodiac(thursdayNoon)
        assertEquals("巨蟹座", actual)
    }

    /** 默认格式字符串重载：7 月 2 日属巨蟹座。 */
    @Test fun zodiacFromText() {
        val actual = TimeUtils.getZodiac("2026-07-02 12:00:00")
        assertEquals("巨蟹座", actual)
    }

    /** Date 重载：2 月 29 日属双鱼座。 */
    @Test fun zodiacFromDate() {
        val date: Date = Date(leapNoon)
        val actual = TimeUtils.getZodiac(date)
        assertEquals("双鱼座", actual)
    }

    /** 默认格式字符串重载区分闰年与平年。 */
    @Test fun leapYearFromText() {
        val actual = TimeUtils.isLeapYear("2024-02-29 12:00:00")
        assertTrue(actual)
        assertFalse(TimeUtils.isLeapYear("2026-07-02 12:00:00"))
    }

    /** Date 重载识别 2024 为闰年。 */
    @Test fun leapYearFromDate() {
        val date: Date = Date(leapNoon)
        val actual = TimeUtils.isLeapYear(date)
        assertTrue(actual)
    }

    /** 毫秒重载：09:00 为上午，15:00 不是上午。 */
    @Test fun amFromMillis() {
        val actual = TimeUtils.isAm(morning)
        assertTrue(actual)
        assertFalse(TimeUtils.isAm(afternoon))
    }

    /** 默认格式字符串重载：09:00 为上午。 */
    @Test fun amFromText() {
        val actual = TimeUtils.isAm("2026-07-02 09:00:00")
        assertTrue(actual)
    }

    /** Date 重载：09:00 为上午。 */
    @Test fun amFromDate() {
        val date: Date = Date(morning)
        val actual = TimeUtils.isAm(date)
        assertTrue(actual)
    }

    /** 毫秒重载：15:00 为下午，09:00 不是下午。 */
    @Test fun pmFromMillis() {
        val actual = TimeUtils.isPm(afternoon)
        assertTrue(actual)
        assertFalse(TimeUtils.isPm(morning))
    }

    /** 默认格式字符串重载：15:00 为下午。 */
    @Test fun pmFromText() {
        val actual = TimeUtils.isPm("2026-07-02 15:00:00")
        assertTrue(actual)
    }

    /** Date 重载：15:00 为下午。 */
    @Test fun pmFromDate() {
        val date: Date = Date(afternoon)
        val actual = TimeUtils.isPm(date)
        assertTrue(actual)
    }

    /** isPm 属性读取当前时刻，与 JDK 日历的 AM_PM 字段一致。 */
    @Test fun pmPropertyMatchesJdkCalendar() {
        val expected = Calendar.getInstance().get(Calendar.AM_PM) == Calendar.PM
        val actual = TimeUtils.isPm
        assertEquals(expected, actual)
    }

    /** 毫秒重载：当前时刻属于今天，纪元零点不属于。 */
    @Test fun todayFromMillis() {
        val actual = TimeUtils.isToday(System.currentTimeMillis())
        assertTrue(actual)
        assertFalse(TimeUtils.isToday(0L))
    }

    /** Date 重载：当前 Date 属于今天。 */
    @Test fun todayFromDate() {
        val date: Date = Date()
        val actual = TimeUtils.isToday(date)
        assertTrue(actual)
    }

    /** 常量对象：时间单位常量取值固定。 */
    @Test fun timeConstantsObjectExposesUnits() {
        val constants = TimeConstants
        assertEquals(3_600_000, constants.HOUR)
        assertEquals(86_400_000, constants.DAY)
    }

    /** 线程本地格式缓存：新实例首次读取得到空映射。 */
    @Test fun timeThreadLocalStartsEmpty() {
        val local = TimeUtils.TimeThreadLocal()
        assertEquals(emptyMap<String, Any>(), local.get())
    }
}
