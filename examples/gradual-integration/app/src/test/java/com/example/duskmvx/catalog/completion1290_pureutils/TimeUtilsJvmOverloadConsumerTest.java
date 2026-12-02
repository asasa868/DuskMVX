package com.example.duskmvx.catalog.completion1290_pureutils;

import com.lzq.dawn.util.time.TimeUtils;
import java.util.Date;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * TimeUtils 的 @JvmOverloads 单参数 JVM 重载只能由 Java 消费者精确绑定，
 * 因此本类用 Java 直接调用这些合成重载，并在固定 UTC 默认时区下断言精确文本。
 */
public final class TimeUtilsJvmOverloadConsumerTest {
    private TimeZone previousTimeZone;

    /** 固定默认时区，使内部新建的默认 SimpleDateFormat 使用 UTC。 */
    @Before public void useUtcAsDefaultTimeZone() {
        previousTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    /** 恢复宿主时区，避免影响同 JVM 内的其他用例。 */
    @After public void restoreHostTimeZone() {
        TimeZone.setDefault(previousTimeZone);
    }

    /** millis2String(long) 单参数重载按默认模式输出 UTC 纪元文本。 */
    @Test public void millis2StringSingleArgumentUsesDefaultPatternInUtc() {
        Assert.assertEquals("1970-01-01 00:00:00", TimeUtils.INSTANCE.millis2String(0L));
        Assert.assertEquals(
                "2000-02-29 12:34:56",
                TimeUtils.INSTANCE.millis2String(951_827_696_000L));
    }

    /** date2String(Date) 单参数重载按默认模式输出 UTC 纪元文本。 */
    @Test public void date2StringSingleArgumentUsesDefaultPatternInUtc() {
        Assert.assertEquals("1970-01-01 00:00:00", TimeUtils.INSTANCE.date2String(new Date(0L)));
    }

    /** string2Millis(String) 单参数重载按默认模式解析，并在非法输入时返回 -1。 */
    @Test public void string2MillisSingleArgumentParsesDefaultPatternInUtc() {
        Assert.assertEquals(0L, TimeUtils.INSTANCE.string2Millis("1970-01-01 00:00:00"));
        Assert.assertEquals(-1L, TimeUtils.INSTANCE.string2Millis("not-a-time"));
        Assert.assertEquals(0L, TimeUtils.INSTANCE.string2Millis(null));
    }

    /** string2Date(String) 单参数重载按默认模式解析，并在非法输入时返回 null。 */
    @Test public void string2DateSingleArgumentParsesDefaultPatternInUtc() {
        Assert.assertEquals(new Date(0L), TimeUtils.INSTANCE.string2Date("1970-01-01 00:00:00"));
        Assert.assertNull(TimeUtils.INSTANCE.string2Date("not-a-time"));
        Assert.assertNull(TimeUtils.INSTANCE.string2Date(null));
    }
}
