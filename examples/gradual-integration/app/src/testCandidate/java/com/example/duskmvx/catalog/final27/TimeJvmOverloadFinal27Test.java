package com.example.duskmvx.catalog.final27;

import static org.junit.Assert.assertEquals;

import com.lzq.dawn.util.time.TimeUtils;

import java.util.Date;
import java.util.TimeZone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:03:13+08:00
 * @version 1.0.0
 * @description TimeUtils 中 {@code @JvmOverloads} 生成的单参数 Java 重载（默认格式 yyyy-MM-dd HH:mm:ss）的外部消费者示例。
 *
 * <p>这些重载只在 Java 调用时直接出现（Kotlin 调用走带默认值的合成方法），因此用 Java 源码验证；
 * 前置条件：默认时区固定为 UTC 并在结束后恢复，每个测试方法只调用一个重载。</p>
 */
public class TimeJvmOverloadFinal27Test {
    private final TimeZone previousZone = TimeZone.getDefault();

    @Before
    public void fixUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @After
    public void restoreZone() {
        TimeZone.setDefault(previousZone);
    }

    /** Date 单参数重载按默认格式输出纪元时刻。 */
    @Test
    public void date2StringSingleArgumentUsesDefaultPattern() {
        Date epoch = new Date(90_000L);
        String actual = TimeUtils.INSTANCE.date2String(epoch);
        assertEquals("1970-01-01 00:01:30", actual);
    }

    /** 毫秒单参数重载按默认格式输出。 */
    @Test
    public void millis2StringSingleArgumentUsesDefaultPattern() {
        String actual = TimeUtils.INSTANCE.millis2String(3_661_000L);
        assertEquals("1970-01-01 01:01:01", actual);
    }

    /** 字符串单参数重载按默认格式解析为 Date。 */
    @Test
    public void string2DateSingleArgumentParsesDefaultPattern() {
        Date actual = TimeUtils.INSTANCE.string2Date("1970-01-02 00:00:00");
        assertEquals(86_400_000L, actual.getTime());
    }

    /** 字符串单参数重载按默认格式解析为毫秒；格式不符返回 -1。 */
    @Test
    public void string2MillisSingleArgumentParsesDefaultPattern() {
        long actual = TimeUtils.INSTANCE.string2Millis("1970-01-02 00:00:00");
        assertEquals(86_400_000L, actual);
        assertEquals(-1L, TimeUtils.INSTANCE.string2Millis("1970/01/02"));
    }
}
