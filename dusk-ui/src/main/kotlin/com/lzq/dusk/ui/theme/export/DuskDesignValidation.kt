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
import com.lzq.dusk.ui.theme.export.DuskDesignToken.*
import com.lzq.dusk.ui.token.DuskTypographyTokens

private fun designSchema(): Map<String, DesignType> = buildMap {
    fun add(group: String, names: String, type: DesignType) { names.split(" ").forEach { put("dusk.$group.$it", type) } }
    duskColorRoles(DuskLightColorScheme).keys.forEach { put("dusk.color.$it", DesignType.COLOR) }
    add("shape", "extraSmall small medium large extraLarge", DesignType.DIMENSION)
    add("spacing", "none xs sm md lg xl xxl xxxl", DesignType.DIMENSION)
    add("density", "compact regular touch row page panel", DesignType.DIMENSION)
    DuskTypographyTokens.Default.roles.keys.forEach { put("dusk.typography.$it", DesignType.TYPOGRAPHY) }
    add("motion", "short medium long", DesignType.DURATION)
    add("motion", "press travel grow settle", DesignType.SPRING)
    add("motion", "standard emphasized", DesignType.BEZIER)
    for (material in listOf("clear", "frosted", "tinted", "thick")) {
        add("glass.material.$material", "base", DesignType.STRING)
        add("glass.material.$material", "lightAlpha darkAlpha", DesignType.NUMBER)
        add("glass.material.$material", "elevation", DesignType.DIMENSION)
        add("glass.resolved.$material", "fill content rim shade", DesignType.COLOR)
        add("glass.resolved.$material", "elevation", DesignType.DIMENSION)
    }
    add("glass.config", "rimLightAlpha rimDarkAlpha rimHighContrastAlpha shadeLightAlpha shadeDarkAlpha highlightWhiteAlpha highlightBlackAlpha pressScale", DesignType.NUMBER)
    add("glass.config", "blurRadius edgeWidth", DesignType.DIMENSION)
    add("policy", "effectsEnabled scrolling highContrast reducedMotion glassEnabled", DesignType.BOOLEAN)
}

private val colorPattern = Regex("#[0-9A-F]{8}")
private val typographyFields = setOf("fontSize", "lineHeight", "fontWeight", "letterSpacing", "fontFamily")

internal fun validateDesignNodes(entries: List<Pair<String, DuskDesignToken>>): Map<String, DuskDesignToken> {
    val nodes = entries.toMap()
    require(nodes.size == entries.size) { "设计令牌标识重复" }
    val fonts = nodes.keys.filter { it.startsWith("dusk.font.") }.toSet()
    require(fonts.isNotEmpty()) { "设计字体声明缺失" }
    val expected = designSchema() + fonts.associateWith { DesignType.FONT }
    require(nodes.keys == expected.keys) { "设计令牌集合缺失或未知：缺失 ${expected.keys - nodes.keys}，额外 ${nodes.keys - expected.keys}" }
    val references = mutableSetOf<String>()
    nodes.forEach { (id, node) ->
        require(node.type == expected[id]) { "$id 类型错误" }
        when (node) {
            is Rgba -> require(colorPattern.matches(node.hex)) { "$id 颜色必须是大写八位红绿蓝透明度" }
            is Dimension -> require(node.size.value.isFinite() && node.size.value >= 0f) { "$id 尺寸必须非负且有限" }
            is Duration -> require(node.millis >= 0) { "$id 时长不得为负数" }
            is Ratio -> require(node.amount.isFinite() &&
                (if (id.endsWith("pressScale")) node.amount >= 1f else node.amount in 0f..1f)) { "$id 比例越界" }
            is Font -> require(id == "dusk.font.${node.family.designId}") { "$id 字体声明非法" }
            is Typography -> with(node.text) {
                val reference = "dusk.font.${fontFamily.designId}"
                require(nodes[reference] == Font(fontFamily)) { "$id 字体引用缺失或不一致：$reference" }
                references += reference
                require(inheritedFields.distinct().size == inheritedFields.size && inheritedFields.all { it in typographyFields }) { "$id 继承字段非法" }
                require(inheritedFields.isEmpty() || sourceRole == id.removePrefix("dusk.typography.")) { "$id 继承来源角色非法" }
            }
            // 布尔值和基础色组由类型限定，动效参数在构造时已校验。
            is Policy, is Base, is Spring, is Bezier -> Unit
        }
    }
    require(references == fonts) { "存在未引用的字体声明" }
    return nodes
}
