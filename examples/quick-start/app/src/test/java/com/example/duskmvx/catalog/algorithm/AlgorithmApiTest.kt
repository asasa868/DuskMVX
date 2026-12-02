package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.DawnConstants
import com.lzq.dawn.util.encrypt.EncryptUtils
import com.lzq.dawn.util.regex.RegexConstants
import com.lzq.dawn.util.regex.RegexUtils
import com.lzq.dawn.util.string.StringUtils
import com.lzq.dawn.util.throwable.ThrowableUtils
import com.lzq.dawn.util.time.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:00:00+08:00
 * @version 0.0.32
 * @description 验证公开算法、格式与常量 API 的真实调用和语义结果。
 */
class AlgorithmApiTest {
    @Test
    fun stringHelpersHandleNullWhitespaceAndUnicode() {
        assertTrue(StringUtils.isEmpty(null))
        assertFalse(StringUtils.isEmpty("Dusk"))
        assertTrue(StringUtils.isTrimEmpty(" \t"))
        assertFalse(StringUtils.isTrimEmpty(" Dusk "))
        assertTrue(StringUtils.isSpace(null))
        assertTrue(StringUtils.isSpace(" \t"))
        assertFalse(StringUtils.isSpace(" Dusk "))
        assertEquals("Dusk", StringUtils.upperFirstLetter("dusk"))
        assertEquals("dusk", StringUtils.lowerFirstLetter("Dusk"))
        assertEquals("ＡＢＣ　１２３", StringUtils.toSBC("ABC 123"))
        assertEquals("ABC 123", StringUtils.toDBC("ＡＢＣ　１２３"))
    }

    @Test
    fun regexHelpersValidateFormatsAndReturnMatches() {
        assertTrue(RegexUtils.isMobileSimple("13812345678"))
        assertFalse(RegexUtils.isMobileSimple("23812345678"))
        assertTrue(RegexUtils.isMobileExact("13812345678"))
        assertTrue(RegexUtils.isMobileExact("19912345678"))
        assertTrue(RegexUtils.isMobileExact("19912345678", listOf("199")))
        assertFalse(RegexUtils.isMobileExact("00000000000", listOf("199")))
        assertTrue(RegexUtils.isTel("010-12345678"))
        assertTrue(RegexUtils.isIDCard15("110105491231002"))
        assertTrue(RegexUtils.isIDCard18("11010519491231002X"))
        assertTrue(RegexUtils.isIDCard18Exact("11010519491231002X"))
        assertFalse(RegexUtils.isIDCard18Exact("110105194912310021"))
        assertTrue(RegexUtils.isEmail("person@example.com"))
        assertTrue(RegexUtils.isURL("https://example.com/path"))
        assertTrue(RegexUtils.isZh("中文"))
        assertTrue(RegexUtils.isUsername("user_01"))
        assertTrue(RegexUtils.isDate("2024-02-29"))
        assertFalse(RegexUtils.isDate("2023-02-29"))
        assertTrue(RegexUtils.isIP("192.168.1.10"))
        assertFalse(RegexUtils.isMatch("\\d+", null))
        assertEquals(listOf("12", "34"), RegexUtils.getMatches("\\d+", "a12b34"))
        assertEquals(listOf("a", "b", "c"), RegexUtils.getSplits("a,b,c", ",").toList())
        assertEquals("x-12-34", RegexUtils.getReplaceFirst("12-34", "(\\d+)", "x-$1"))
        assertEquals("x-x", RegexUtils.getReplaceAll("12-34", "\\d+", "x"))
        assertEquals("", RegexUtils.getReplaceFirst(null, "x", "y"))
        assertTrue(RegexUtils.isMatch(RegexConstants.REGEX_DATE, "2024-02-29"))
    }

    @Test
    fun digestApisMatchKnownVectors() {
        val sample = "abc"
        assertEquals("900150983CD24FB0D6963F7D28E17F72", EncryptUtils.encryptMD5ToString(sample))
        assertEquals("A9993E364706816ABA3E25717850C26C9CD0D89D", EncryptUtils.encryptSHA1ToString(sample))
        assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", EncryptUtils.encryptSHA256ToString(sample))
        fun bytes(hex: String) = ByteArray(hex.length / 2) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        assertArrayEquals(bytes("900150983CD24FB0D6963F7D28E17F72"), EncryptUtils.encryptMD5(sample.toByteArray()))
        assertArrayEquals(bytes("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"), EncryptUtils.encryptSHA256(sample.toByteArray()))

    }

    @Test
    fun timeFormattingAndCalendarConversionsUseExplicitUtcInputs() {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val epoch = Date(0)
        assertEquals("1970-01-01 00:00:00", TimeUtils.millis2String(0L, format))
        assertEquals(0L, TimeUtils.string2Millis("1970-01-01 00:00:00", format))
        assertEquals(epoch, TimeUtils.string2Date("1970-01-01 00:00:00", format))
        assertEquals("1970-01-01", TimeUtils.date2String(epoch, "yyyy-MM-dd"))
        assertEquals(3_661L, TimeUtils.getTimeSpan(3_661_000L, 0L, 1_000))
        assertEquals("1小时1分钟", TimeUtils.millis2FitTimeSpan(3_661_000L, 3))
        assertTrue(TimeUtils.isLeapYear(2000))
        assertFalse(TimeUtils.isLeapYear(1900))
        assertEquals("猴", TimeUtils.getChineseZodiac(2028))
        assertEquals("水瓶座", TimeUtils.getZodiac(1, 20))
        assertEquals(1970, TimeUtils.getValueByCalendarField(epoch, java.util.Calendar.YEAR))
        assertEquals(-1L, TimeUtils.string2Millis("bad-date", format))
        assertNotEquals("", TimeUtils.getChineseWeek(epoch))
    }

    @Test
    fun publicClockPropertiesAndTimeSpanOverloadsReturnExpectedShapes() {
        val before = System.currentTimeMillis()
        val now = TimeUtils.nowMills
        val after = System.currentTimeMillis()
        assertTrue(now in before..after)
        val beforeDate = System.currentTimeMillis()
        val nowDate = TimeUtils.nowDate
        val afterDate = System.currentTimeMillis()
        assertTrue(nowDate.time in beforeDate..afterDate)
        assertTrue(TimeUtils.nowString.matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        assertTrue(TimeUtils.getNowString(formatUtc()).matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        assertTrue(TimeUtils.getNowString(SimpleDateFormat("yyyy", Locale.US)).matches(Regex("\\d{4}")))
        assertEquals(60_000L, TimeUtils.getMillis(0L, 60L, 1_000))
        assertEquals("1970-01-01 00:00:01", TimeUtils.getString(0L, formatUtc(), 1L, 1_000))
        assertEquals(Date(1_000L), TimeUtils.getDate(Date(0L), 1L, 1_000))
        assertTrue(TimeUtils.getFitTimeSpan(3_661_000L, 0L, 3).orEmpty().contains("小时"))
        assertTrue(TimeUtils.getFriendlyTimeSpanByNow(TimeUtils.nowMills).isNotEmpty())
        assertEquals("1970-01-01 00:00:01", TimeUtils.getString("1970-01-01 00:00:00", formatUtc(), 1L, 1_000))
        assertEquals(1_000L, TimeUtils.getMillis("1970-01-01 00:00:00", formatUtc(), 1L, 1_000))
        assertEquals(1_000L, TimeUtils.getMillis(Date(0L), 1L, 1_000))
        assertEquals("1970-01-01", TimeUtils.millis2String(0L, "yyyy-MM-dd"))
        assertEquals(Date(0L), TimeUtils.string2Date("1970-01-01 00:00:00", formatUtc()))
    }

    @Test
    fun timeUtilityOverloadsBindStringDateAndMillisecondInputsConsistently() {
        val format = formatUtc()
        val yearFormat = SimpleDateFormat("yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val first = Date(0L)
        val second = Date(3_661_000L)
        val firstText = "1970-01-01 00:00:00"
        val secondText = "1970-01-01 01:01:01"

        assertEquals(3_661L, TimeUtils.getTimeSpan(secondText, firstText, format, 1_000))
        assertEquals(3_661L, TimeUtils.getTimeSpan(second, first, 1_000))
        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpan(secondText, firstText, format, 3))
        assertEquals("1小时1分钟", TimeUtils.getFitTimeSpan(second, first, 3))
        assertTrue(TimeUtils.getTimeSpanByNow(TimeUtils.nowMills - 3_661_000L, 1_000) in -3_662L..-3_661L)
        assertTrue(TimeUtils.getFitTimeSpanByNow(TimeUtils.nowMills + 3_661_000L, 3).orEmpty().contains("小时"))
        assertTrue(TimeUtils.getFriendlyTimeSpanByNow(Date(System.currentTimeMillis())).isNotEmpty())
        assertTrue(TimeUtils.getFriendlyTimeSpanByNow(format.format(Date(System.currentTimeMillis())), format).isNotEmpty())

        assertEquals(3_661_000L, TimeUtils.getMillis(firstText, format, 3_661L, 1_000))
        assertEquals(3_661_000L, TimeUtils.getMillis(first, 3_661L, 1_000))
        assertEquals("1970-01-01 01:01:01", TimeUtils.getString(0L, format, 3_661L, 1_000))
        assertEquals("1970-01-01 01:01:01", TimeUtils.getString(firstText, format, 3_661L, 1_000))
        assertEquals("1970-01-01 01:01:01", TimeUtils.getString(first, format, 3_661L, 1_000))
        assertEquals(Date(3_661_000L), TimeUtils.getDate(0L, 3_661L, 1_000))
        assertEquals(Date(3_661_000L), TimeUtils.getDate(firstText, format, 3_661L, 1_000))
        assertEquals(Date(3_661_000L), TimeUtils.getDate(first, 3_661L, 1_000))

        val now = TimeUtils.nowDate
        val nowText = TimeUtils.date2String(now, format)
        assertTrue(TimeUtils.isToday(nowText, format))
        assertTrue(TimeUtils.isToday(now))
        assertTrue(TimeUtils.isToday(now.time))
        assertTrue(TimeUtils.isLeapYear("2000", yearFormat))
        assertTrue(TimeUtils.isLeapYear(Date(946_684_800_000L)))
        assertTrue(TimeUtils.isLeapYear(946_684_800_000L))
        val stableThursday = Date(43_200_000L)
        val stableThursdayText = format.format(stableThursday)
        val chineseWeek = TimeUtils.getChineseWeek(stableThursday)
        assertTrue(chineseWeek.contains("四"))
        assertEquals(chineseWeek, TimeUtils.getChineseWeek(stableThursdayText, format))
        assertEquals("Thursday", TimeUtils.getUSWeek(stableThursday))
        assertEquals("Thursday", TimeUtils.getUSWeek(stableThursdayText, format))
        assertEquals(1970, TimeUtils.getValueByCalendarField(firstText, format, java.util.Calendar.YEAR))
        assertEquals(1970, TimeUtils.getValueByCalendarField(0L, java.util.Calendar.YEAR))
        assertEquals("猴", TimeUtils.getChineseZodiac("2028", yearFormat))
        assertEquals("猴", TimeUtils.getChineseZodiac(Date(1_830_297_600_000L + 43_200_000L)))
        assertEquals("猴", TimeUtils.getChineseZodiac(1_830_297_600_000L + 43_200_000L))
        assertEquals("水瓶座", TimeUtils.getZodiac("2024-01-20 00:00:00", format))
        assertEquals("水瓶座", TimeUtils.getZodiac(Date(1_705_708_800_000L + 43_200_000L)))
        assertEquals("水瓶座", TimeUtils.getZodiac(1_705_708_800_000L + 43_200_000L))
        assertTrue(TimeUtils.getNowString(format).matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        assertTrue(TimeUtils.getStringByNow(1L, format, 1_000).isNotEmpty())
        assertTrue(TimeUtils.getStringByNow(1L, 1_000).isNotEmpty())
        assertTrue(TimeUtils.getDateByNow(1L, 1_000).time > 0L)
        val defaultZoneFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val defaultZoneDate = defaultZoneFormat.parse(firstText)!!
        assertEquals(defaultZoneDate.time, TimeUtils.string2Millis(firstText))
        assertEquals(defaultZoneDate, TimeUtils.string2Date(firstText))
        assertEquals("1970-01-01 00:00:00", TimeUtils.date2String(first, format))
        assertEquals(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR), TimeUtils.getValueByCalendarField(java.util.Calendar.YEAR))
        assertEquals(TimeUtils.isAm(now), TimeUtils.isAm(nowText, format))
        assertEquals(TimeUtils.isPm(now), TimeUtils.isPm(nowText, format))
        assertEquals(TimeUtils.isPm(now), TimeUtils.isPm(now.time))
    }

    @Test
    fun dawnConstantsExposeStableUnitsHttpCodesAndCharsets() {
        val memory = DawnConstants.MemoryConstants
        assertEquals(1, memory.BYTE)
        assertEquals(1_024, memory.KB)
        assertEquals(1_048_576, memory.MB)
        assertEquals(1_073_741_824, memory.GB)

        val network = DawnConstants.NetWorkConstants
        assertEquals(60_000L, network.CONNECT_TIMEOUT)
        assertEquals(60_000L, network.READ_TIMEOUT)
        assertEquals(60_000L, network.WRITE_TIMEOUT)
        assertEquals(30_000L, network.CALL_TIMEOUT)
        assertEquals(200, network.HTTP_OK_CODE)
        assertEquals(400, network.HTTP_BAD_REQUEST_CODE)
        assertEquals(404, network.HTTP_NOT_FOUND_CODE)
        assertEquals(500, network.HTTP_INTERNAL_SERVER_ERROR_CODE)
        assertEquals("UTF-8", network.UTF_8.name())
        assertEquals("application", network.MEDIA_TYPE.type)
        assertEquals("json", network.MEDIA_TYPE.subtype)
    }

    @Test
    fun throwableFormatterIncludesCauseAndStackFrame() {
        val failure = IllegalArgumentException("bad input", IllegalStateException("root cause"))
        val trace = ThrowableUtils.getFullStackTrace(failure)
        assertTrue(trace.contains("IllegalArgumentException: bad input"))
        assertTrue(trace.contains("IllegalStateException: root cause"))
    }

    @Test
    fun nullableDateAndRegexUtilitiesExposeDocumentedFailureEdges() {
        assertFalse(RegexUtils.isEmail(""))
        assertFalse(RegexUtils.isMobileExact(null, listOf("138")))
        assertEquals("", RegexUtils.getSplits(null, ",").joinToString())
        assertEquals("example.com", RegexUtils.extractEmailProvider("name@example.com"))
        assertEquals("name", RegexUtils.extractEmailUsername("name@example.com"))
        assertTrue(RegexUtils.isFromEmailProvider("name@EXAMPLE.COM", "example.com"))
        assertTrue(TimeUtils.getChineseZodiac(Date(0L)).isNotEmpty())
    }

    private fun formatUtc(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}
