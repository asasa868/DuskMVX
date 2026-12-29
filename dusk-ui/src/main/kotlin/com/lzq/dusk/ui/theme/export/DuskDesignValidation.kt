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
import com.lzq.dusk.ui.token.resolveDuskUiError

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
    require(nodes.size == entries.size) {
        resolveDuskUiError(null, "dusk_ui_error_design_duplicate_design_token_id")
    }
    val fonts = nodes.keys.filter { it.startsWith("dusk.font.") }.toSet()
    require(fonts.isNotEmpty()) {
        resolveDuskUiError(null, "dusk_ui_error_design_missing_design_font_declaration")
    }
    val expected = designSchema() + fonts.associateWith { DesignType.FONT }
    require(nodes.keys == expected.keys) {
        resolveDuskUiError(
            null,
            "dusk_ui_error_design_token_set_missing_has_unknown_ids",
            expected.keys - nodes.keys,
            nodes.keys - expected.keys,
        )
    }
    val references = mutableSetOf<String>()
    nodes.forEach { (id, node) ->
        require(node.type == expected[id]) {
            resolveDuskUiError(null, "dusk_ui_error_design_has_wrong_type", id)
        }
        when (node) {
            is Rgba -> require(colorPattern.matches(node.hex)) {
                resolveDuskUiError(null, "dusk_ui_error_design_color_must_uppercase_8_digit_rgba", id)
            }
            is Dimension -> require(node.size.value.isFinite() && node.size.value >= 0f) {
                resolveDuskUiError(null, "dusk_ui_error_design_dimension_must_non_negative_finite", id)
            }
            is Duration -> require(node.millis >= 0) {
                resolveDuskUiError(null, "dusk_ui_error_design_duration_must_not_negative", id)
            }
            is Ratio -> require(node.amount.isFinite() &&
                (if (id.endsWith("pressScale")) node.amount >= 1f else node.amount in 0f..1f)) {
                resolveDuskUiError(null, "dusk_ui_error_design_ratio_out_range", id)
            }
            is Font -> require(id == "dusk.font.${node.family.designId}") {
                resolveDuskUiError(null, "dusk_ui_error_design_font_declaration_invalid", id)
            }
            is Typography -> with(node.text) {
                val reference = "dusk.font.${fontFamily.designId}"
                require(nodes[reference] == Font(fontFamily)) {
                    resolveDuskUiError(
                        null,
                        "dusk_ui_error_design_font_reference_missing_inconsistent",
                        id,
                        reference,
                    )
                }
                references += reference
                require(inheritedFields.distinct().size == inheritedFields.size && inheritedFields.all { it in typographyFields }) {
                    resolveDuskUiError(null, "dusk_ui_error_design_inherited_fields_are_invalid", id)
                }
                require(inheritedFields.isEmpty() || sourceRole == id.removePrefix("dusk.typography.")) {
                    resolveDuskUiError(null, "dusk_ui_error_design_inherited_source_role_invalid", id)
                }
            }
            // 布尔值和基础色组由类型限定，动效参数在构造时已校验。
            is Policy, is Base, is Spring, is Bezier -> Unit
        }
    }
    require(references == fonts) {
        resolveDuskUiError(null, "dusk_ui_error_design_unreferenced_font_declarations_exist")
    }
    return nodes
}
