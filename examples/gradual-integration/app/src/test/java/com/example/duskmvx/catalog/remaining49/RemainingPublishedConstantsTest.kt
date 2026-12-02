package com.example.duskmvx.catalog.remaining49

import com.lzq.dawn.util.app.AndroidVersion
import com.lzq.dawn.util.notification.NotificationUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * @projectName DuskMVX
 * @description 逐项固定公开常量字面预期，保留源码归属与编译断言的独立证据。
 */
class RemainingPublishedConstantsTest {
    @Test fun android14() {
        assertEquals(34, AndroidVersion.ANDROID_14)
    }
    @Test fun android13() {
        assertEquals(33, AndroidVersion.ANDROID_13)
    }
    @Test fun android12L() {
        assertEquals(32, AndroidVersion.ANDROID_12_L)
    }
    @Test fun android12() {
        assertEquals(31, AndroidVersion.ANDROID_12)
    }
    @Test fun android11() {
        assertEquals(30, AndroidVersion.ANDROID_11)
    }
    @Test fun android10() {
        assertEquals(29, AndroidVersion.ANDROID_10)
    }
    @Test fun android9() {
        assertEquals(28, AndroidVersion.ANDROID_9)
    }
    @Test fun android81() {
        assertEquals(27, AndroidVersion.ANDROID_8_1)
    }
    @Test fun android8() {
        assertEquals(26, AndroidVersion.ANDROID_8)
    }
    @Test fun android71() {
        assertEquals(25, AndroidVersion.ANDROID_7_1)
    }
    @Test fun android7() {
        assertEquals(24, AndroidVersion.ANDROID_7)
    }
    @Test fun android6() {
        assertEquals(23, AndroidVersion.ANDROID_6)
    }
    @Test fun android51() {
        assertEquals(22, AndroidVersion.ANDROID_5_1)
    }
    @Test fun android5() {
        assertEquals(21, AndroidVersion.ANDROID_5)
    }
    @Test fun android44() {
        assertEquals(19, AndroidVersion.ANDROID_4_4)
    }
    @Test fun android43() {
        assertEquals(18, AndroidVersion.ANDROID_4_3)
    }
    @Test fun android42() {
        assertEquals(17, AndroidVersion.ANDROID_4_2)
    }
    @Test fun android41() {
        assertEquals(16, AndroidVersion.ANDROID_4_1)
    }
    @Test fun importanceDefault() {
        assertEquals(3, NotificationUtils.IMPORTANCE_DEFAULT)
    }
    @Test fun importanceHigh() {
        assertEquals(4, NotificationUtils.IMPORTANCE_HIGH)
    }
    @Test fun importanceLow() {
        assertEquals(2, NotificationUtils.IMPORTANCE_LOW)
    }
    @Test fun importanceMin() {
        assertEquals(1, NotificationUtils.IMPORTANCE_MIN)
    }
    @Test fun importanceNone() {
        assertEquals(0, NotificationUtils.IMPORTANCE_NONE)
    }
    @Test fun importanceUnspecified() {
        assertEquals(-1000, NotificationUtils.IMPORTANCE_UNSPECIFIED)
    }
}
