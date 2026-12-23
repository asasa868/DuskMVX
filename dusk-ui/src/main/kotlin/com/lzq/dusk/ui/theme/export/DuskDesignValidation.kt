/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 设计节点覆盖与异常输入校验
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.theme.export

import com.lzq.dusk.ui.theme.DuskLightColorScheme
import com.lzq.dusk.ui.theme.duskColorRoles
import com.lzq.dusk.ui.token.DuskBezierToken
import com.lzq.dusk.ui.token.DuskSpringToken
import com.lzq.dusk.ui.token.DuskTypographyTokens
import com.lzq.dusk.ui.token.requireDuskId
import java.util.Collections

internal fun designSchema(): Map<String, String> = buildMap {
    fun add(group: String, names: String, type: String) { names.split(" ").forEach { put("dusk.$group.$it", type) } }
    duskColorRoles(DuskLightColorScheme).keys.forEach { put("dusk.color.$it", "color") }
    add("shape", "extraSmall small medium large extraLarge", "dimension")
    add("spacing", "none xs sm md lg xl xxl xxxl", "dimension")
    add("density", "compact regular touch row page panel", "dimension")
    DuskTypographyTokens.Default.roles.keys.forEach { put("dusk.typography.$it", "typography") }
    add("motion", "short medium long", "duration")
    add("motion", "press travel grow settle", "spring")
    add("motion", "standard emphasized", "cubicBezier")
    for (material in listOf("clear", "frosted", "tinted", "thick")) {
        add("glass.material.$material", "base", "string")
        add("glass.material.$material", "lightAlpha darkAlpha", "number")
        add("glass.material.$material", "elevation", "dimension")
        add("glass.resolved.$material", "fill content rim shade", "color")
        add("glass.resolved.$material", "elevation", "dimension")
    }
    add("glass.config", "rimLightAlpha rimDarkAlpha rimHighContrastAlpha shadeLightAlpha shadeDarkAlpha highlightWhiteAlpha highlightBlackAlpha pressScale", "number")
    add("glass.config", "blurRadius edgeWidth", "dimension")
    add("policy", "effectsEnabled scrolling highContrast reducedMotion glassEnabled", "boolean")
}

private fun record(value: Any, fields: Set<String>, id: String): Map<String, Any> {
    require(value is Map<*, *> && value.keys == fields && value.values.none { it == null }) { "$id 结构字段缺失或未知" }
    @Suppress("UNCHECKED_CAST")
    return value as Map<String, Any>
}

private fun number(value: Any?, id: String): Double {
    require(value is Number) { "$id 必须是数字" }
    canonicalDesignNumber(value)
    return value.toDouble()
}

private fun checkDimension(value: Any, unit: String, id: String, negativeAllowed: Boolean = false) {
    val fields = record(value, setOf("amount", "unit"), id)
    require(fields["unit"] == unit) { "$id 单位必须为 $unit" }
    val amount = number(fields["amount"], id)
    require(negativeAllowed || amount >= 0) { "$id 不得为负数" }
}

private fun freeze(value: Any): Any = when (value) {
    is Map<*, *> -> Collections.unmodifiableMap(value.entries.associate { (key, item) ->
        require(key is String && item != null) { "设计映射非法" }
        key to freeze(item)
    })
    is List<*> -> Collections.unmodifiableList(value.map { requireNotNull(it); freeze(it) })
    else -> value
}

internal fun validateDesignNodes(entries: List<Pair<String, DuskDesignToken>>): Map<String, DuskDesignToken> {
    require(entries.map { it.first }.toSet().size == entries.size) { "设计令牌标识重复" }
    val nodes = entries.toMap()
    val fonts = nodes.keys.filter { it.startsWith("dusk.font.") }.toSet()
    require(fonts.isNotEmpty()) { "设计字体声明缺失" }
    val expected = designSchema() + fonts.associateWith { "font" }
    require(nodes.keys == expected.keys) { "设计令牌集合缺失或未知：缺失 ${expected.keys - nodes.keys}，额外 ${nodes.keys - expected.keys}" }
    val references = mutableSetOf<String>()
    nodes.forEach { (id, node) ->
        require(node.type == expected[id]) { "$id 类型错误" }
        when (node.type) {
            "color" -> require(node.value is String && Regex("#[0-9A-F]{8}").matches(node.value)) { "$id 颜色必须是大写八位红绿蓝透明度" }
            "dimension" -> checkDimension(node.value, "dp", id)
            "duration" -> {
                checkDimension(node.value, "ms", id)
                val amount = number((node.value as Map<*, *>)["amount"], id)
                require(amount % 1.0 == 0.0) { "$id 时长必须为整数" }
            }
            "number" -> {
                val value = number(node.value, id)
                require(if (id.endsWith("pressScale")) value >= 1.0 else value in 0.0..1.0) { "$id 比例越界" }
            }
            "boolean" -> require(node.value is Boolean) { "$id 必须为布尔" }
            "string" -> require(node.value == "SURFACE" || node.value == "PRIMARY") { "$id 基础色组非法" }
            "spring" -> {
                val value = record(node.value, setOf("dampingRatio", "stiffness"), id)
                DuskSpringToken(number(value["dampingRatio"], id).toFloat(), number(value["stiffness"], id).toFloat())
            }
            "cubicBezier" -> {
                val value = record(node.value, setOf("x1", "y1", "x2", "y2"), id)
                DuskBezierToken(number(value["x1"], id).toFloat(), number(value["y1"], id).toFloat(), number(value["x2"], id).toFloat(), number(value["y2"], id).toFloat())
            }
            "font" -> {
                val value = record(node.value, setOf("kind", "id", "designFamily"), id)
                val fontId = value["id"] as? String ?: throw IllegalArgumentException("$id 字体标识非法")
                requireDuskId(fontId)
                require(id == "dusk.font.$fontId" && value["designFamily"] is String && (value["designFamily"] as String).isNotBlank()) { "$id 字体声明非法" }
                require(if (fontId == "system-default") value["kind"] == "system-default" && value["designFamily"] == "Roboto" else value["kind"] == "named") { "$id 字体类别非法" }
            }
            "typography" -> {
                val value = record(node.value, setOf("fontSize", "lineHeight", "fontWeight", "letterSpacing", "fontFamily"), id)
                checkDimension(value.getValue("fontSize"), "sp", id)
                checkDimension(value.getValue("lineHeight"), "sp", id)
                checkDimension(value.getValue("letterSpacing"), "sp", id, true)
                val weight = number(value["fontWeight"], id)
                require(weight in 1.0..1000.0 && weight % 1.0 == 0.0) { "$id 字重非法" }
                val reference = value["fontFamily"] as? String ?: throw IllegalArgumentException("$id 字体引用非法")
                require("dusk.font.$reference" in fonts) { "$id 字体引用不存在：$reference" }
                references += "dusk.font.$reference"
                require(node.inheritedFields.toSet().size == node.inheritedFields.size && node.inheritedFields.all { it in value.keys }) { "$id 继承字段非法" }
                require(node.inheritedFields.isEmpty() || node.sourceRole == id.removePrefix("dusk.typography.")) { "$id 继承来源角色非法" }
            }
            else -> throw IllegalArgumentException("$id 未知类型")
        }
        canonicalDesignJson(node.value)
    }
    require(references == fonts) { "存在未引用的字体声明" }
    return nodes.mapValues { (_, node) -> node.copy(value = freeze(node.value), inheritedFields = Collections.unmodifiableList(node.inheritedFields.toList())) }
}

