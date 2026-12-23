/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 确定性设计数据编码与校验
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.theme.export

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

internal fun canonicalDesignNumber(value: Number): String {
    val decimal = when (value) {
        is Float -> { require(value.isFinite()) { "设计数值必须有限" }; BigDecimal(value.toString()) }
        is Double -> { require(value.isFinite()) { "设计数值必须有限" }; BigDecimal(value.toString()) }
        is BigDecimal -> value
        is Int, is Long, is Short, is Byte -> BigDecimal(value.toString())
        else -> throw IllegalArgumentException("不支持的设计数值类型")
    }.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (decimal.signum() == 0) "0" else decimal.toPlainString()
}

internal fun designColor(value: Color): String {
    require(value.isSpecified && listOf(value.red, value.green, value.blue, value.alpha).all { it.isFinite() }) { "颜色缺失或非有限" }
    val argb = value.convert(ColorSpaces.Srgb).toArgb()
    return String.format(Locale.ROOT, "#%02X%02X%02X%02X", argb ushr 16 and 255, argb ushr 8 and 255, argb and 255, argb ushr 24 and 255)
}

internal fun designQuote(value: String): String = buildString {
    append(34.toChar())
    value.forEach { character ->
        when (character.code) {
            34, 92 -> { append(92.toChar()); append(character) }
            8 -> { append(92.toChar()); append('b') }
            12 -> { append(92.toChar()); append('f') }
            10 -> { append(92.toChar()); append('n') }
            13 -> { append(92.toChar()); append('r') }
            9 -> { append(92.toChar()); append('t') }
            else -> if (character.code < 32) {
                append(92.toChar()); append('u'); append(character.code.toString(16).padStart(4, '0'))
            } else append(character)
        }
    }
    append(34.toChar())
}

internal fun canonicalDesignJson(value: Any?): String {
    fun encode(item: Any?, depth: Int): String = when (item) {
        null -> "null"
        is String -> designQuote(item)
        is Boolean -> if (item) "true" else "false"
        is Number -> canonicalDesignNumber(item)
        is Map<*, *> -> {
            require(item.keys.all { it is String }) { "设计对象键必须为字符串" }
            val entries = item.entries.sortedBy { it.key as String }
            if (entries.isEmpty()) "{}" else entries.joinToString(",\n", "{\n", "\n" + "  ".repeat(depth) + "}") {
                "  ".repeat(depth + 1) + designQuote(it.key as String) + ": " + encode(it.value, depth + 1)
            }
        }
        is List<*> -> if (item.isEmpty()) "[]" else item.joinToString(",\n", "[\n", "\n" + "  ".repeat(depth) + "]") {
            "  ".repeat(depth + 1) + encode(it, depth + 1)
        }
        else -> throw IllegalArgumentException("无法结构化的设计值")
    }
    return encode(value, 0) + "\n"
}

