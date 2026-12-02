package com.example.duskmvx.quickstart

import com.lzq.dawn.util.string.StringUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 通过独立断言验证公开字符串工具的常用行为。
 */
class QuickStartApiTest {
    @Test
    fun emptyAndWhitespaceChecksHandleNullAndContent() {
        assertTrue(StringUtils.isEmpty(null))
        assertFalse(StringUtils.isEmpty("Dusk"))
        assertTrue(StringUtils.isTrimEmpty("  \t"))
        assertFalse(StringUtils.isTrimEmpty(" Dusk "))
        assertTrue(StringUtils.isSpace(null))
        assertTrue(StringUtils.isSpace(" \t"))
        assertFalse(StringUtils.isSpace(" Dusk "))
    }

    @Test
    fun equalityChecksSupportNullableAndCaseInsensitiveInputs() {
        assertTrue(StringUtils.equals("Dusk", "Dusk"))
        assertFalse(StringUtils.equals("Dusk", "dusk"))
        assertTrue(StringUtils.equals(StringBuilder("Dusk"), StringBuilder("Dusk")))
        assertTrue(StringUtils.equalsIgnoreCase("Dusk", "dUsK"))
        assertTrue(StringUtils.equalsIgnoreCase(null, null))
        assertFalse(StringUtils.equalsIgnoreCase("Dusk", null))
    }

    @Test
    fun nullAndLengthHelpersReturnStableValues() {
        assertEquals("", StringUtils.null2Length0(null))
        assertEquals("Dusk", StringUtils.null2Length0("Dusk"))
        assertEquals(0, StringUtils.length(null))
        assertEquals(4, StringUtils.length("Dusk"))
    }

    @Test
    fun firstLetterAndReverseHelpersTransformText() {
        assertEquals("Dusk", StringUtils.upperFirstLetter("dusk"))
        assertEquals("dusk", StringUtils.lowerFirstLetter("Dusk"))
        assertEquals("", StringUtils.upperFirstLetter(null))
        assertEquals("ksuD", StringUtils.reverse("Dusk"))
        assertEquals("", StringUtils.reverse(null))
    }

    @Test
    fun fullWidthAndHalfWidthConversionsRoundTripAscii() {
        assertEquals("ABC 123", StringUtils.toDBC("ＡＢＣ　１２３"))
        assertEquals("ＡＢＣ　１２３", StringUtils.toSBC("ABC 123"))
    }

    @Test
    fun formatUsesVarargsAndLeavesNullInputNull() {
        assertEquals("item-42", StringUtils.format("item-%s", "42"))
        assertNull(StringUtils.format(null, "unused"))
    }

    @Test
    fun formatReturnsOriginalTextWithoutArguments() {
        assertEquals("DuskMVX", StringUtils.format("DuskMVX"))
    }
}
