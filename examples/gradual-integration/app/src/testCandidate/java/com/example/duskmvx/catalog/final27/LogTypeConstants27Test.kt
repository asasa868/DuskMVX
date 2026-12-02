package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.log.LogUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-02T00:10:00+08:00
 * @version 1.0.0
 * @description LogUtils 编译期日志类型常量的消费者示例；常量内联，断言按字段逐条固定数值。
 */
class LogTypeConstants27Test {
    @Test
    fun logTypeConstantsMatchFixedValues() {
        assertEquals(16, LogUtils.FILE)
        assertEquals(32, LogUtils.JSON)
        assertEquals(48, LogUtils.XML)
    }
}
