package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.app.AndroidVersion
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:10:00+08:00
 * @version 1.0.0
 * @description AndroidVersion 全部公开 SDK 常量与平台 VERSION_CODES 数值一致的消费者示例；常量在编译期内联，断言按字段逐条固定数值。
 *
 * 前置条件：无运行期依赖；常量通过源码引用与同一行编译断言证明取值。
 * 限制：仅覆盖列出的 SDK 等级，不代表更高版本行为。
 */
class AndroidVersionConstantsFinal27Test {
    @Test fun constantsMatchPlatformSdkLevels() {
        assertEquals(34, AndroidVersion.ANDROID_14)
        assertEquals(33, AndroidVersion.ANDROID_13)
        assertEquals(32, AndroidVersion.ANDROID_12_L)
        assertEquals(31, AndroidVersion.ANDROID_12)
        assertEquals(30, AndroidVersion.ANDROID_11)
        assertEquals(29, AndroidVersion.ANDROID_10)
        assertEquals(28, AndroidVersion.ANDROID_9)
        assertEquals(27, AndroidVersion.ANDROID_8_1)
        assertEquals(26, AndroidVersion.ANDROID_8)
        assertEquals(25, AndroidVersion.ANDROID_7_1)
        assertEquals(24, AndroidVersion.ANDROID_7)
        assertEquals(23, AndroidVersion.ANDROID_6)
        assertEquals(22, AndroidVersion.ANDROID_5_1)
        assertEquals(21, AndroidVersion.ANDROID_5)
        assertEquals(19, AndroidVersion.ANDROID_4_4)
        assertEquals(18, AndroidVersion.ANDROID_4_3)
        assertEquals(17, AndroidVersion.ANDROID_4_2)
        assertEquals(16, AndroidVersion.ANDROID_4_1)
    }
}
