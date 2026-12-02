package com.example.duskmvx.gradual

import com.lzq.dawn.util.time.TimeUtils
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 验证渐进接入项目可调用独立工具并断言结果。
 */
class GradualIntegrationApiTest {
    @Test
    fun leapYearUsesGregorianRule() {
        assertTrue(TimeUtils.isLeapYear(2000))
    }
}
