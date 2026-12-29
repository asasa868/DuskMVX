/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 纯设计快照与通用令牌导出
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.theme.export

import androidx.annotation.AnyThread
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.lzq.dusk.ui.theme.export.DuskDesignToken.*
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*
import java.util.Collections

internal enum class DesignType(val wireName: String) {
    COLOR("color"), DIMENSION("dimension"), DURATION("duration"), NUMBER("number"), BOOLEAN("boolean"),
    STRING("string"), SPRING("spring"), BEZIER("cubicBezier"), FONT("font"), TYPOGRAPHY("typography"),
}

/** 保留已校验的主题值，只在各自的导出边界展开字段与单位。 */
internal sealed class DuskDesignToken(val type: DesignType) {
    data class Rgba(val hex: String) : DuskDesignToken(DesignType.COLOR)
    data class Dimension(val size: Dp) : DuskDesignToken(DesignType.DIMENSION)
    data class Duration(val millis: Int) : DuskDesignToken(DesignType.DURATION)
    data class Ratio(val amount: Float) : DuskDesignToken(DesignType.NUMBER)
    data class Policy(val enabled: Boolean) : DuskDesignToken(DesignType.BOOLEAN)
    data class Base(val color: DuskGlassBase) : DuskDesignToken(DesignType.STRING)
    data class Spring(val spring: DuskSpringToken) : DuskDesignToken(DesignType.SPRING)
    data class Bezier(val curve: DuskBezierToken) : DuskDesignToken(DesignType.BEZIER)
    data class Font(val family: DuskFontToken) : DuskDesignToken(DesignType.FONT)
    data class Typography(val text: DuskTextToken) : DuskDesignToken(DesignType.TYPOGRAPHY)
}

internal val DuskFontToken.designId: String
    get() = when (this) {
        DuskFontToken.SystemDefault -> "system-default"
        is DuskFontToken.Named -> id
    }

internal val DuskFontToken.designName: String
    get() = when (this) {
        DuskFontToken.SystemDefault -> "Roboto"
        is DuskFontToken.Named -> designFamily
    }

/**
 * 无系统依赖的不可变主题设计快照，只读元数据说明本次解析输入和实际应用状态。
 *
 * 快照由导出入口创建，不提供任意节点或可变映射的公开构造器。
 */
@Immutable
@AnyThread
class DuskThemeSnapshot internal constructor(
    internal val resolved: DuskResolvedTheme,
    val glassEnabled: Boolean,
    entries: List<Pair<String, DuskDesignToken>>,
) {
    /** 静态格式版本。 */
    val schemaVersion: Int = 1
    /** 当前皮肤稳定标识。 */
    val skinId: String get() = resolved.skinId
    /** 是否选择暗色。 */
    val dark: Boolean get() = resolved.dark
    /** 是否采用高对比。 */
    val highContrast: Boolean get() = resolved.highContrast
    /** 是否减少动效。 */
    val reducedMotion: Boolean get() = resolved.reducedMotion
    /** 是否请求动态色。 */
    val dynamicColorRequested: Boolean get() = resolved.dynamicColorRequested
    /** 是否实际应用显式提供的动态色。 */
    val dynamicColorApplied: Boolean get() = resolved.dynamicColorApplied
    internal val nodes: Map<String, DuskDesignToken> = Collections.unmodifiableMap(validateDesignNodes(entries).toSortedMap())
}

/** 无上下文、无输入输出副作用的设计快照及双格式转换入口。 */
@AnyThread
object DuskThemeExport {
    /**
     * 生成与运行时使用同一解析链的设计快照，不读取系统动态色或设备设置。
     * @param skin 完整皮肤。
     * @param dark 是否使用暗色。
     * @param highContrast 是否提高对比度。
     * @param reducedMotion 是否减少动效。
     * @param glassEnabled 是否启用玻璃外观。
     * @param dynamicColor 是否请求显式动态色。
     * @param dynamicColorScheme 已取得的动态色；为空时回退皮肤。
     * @return 完整且已校验的不可变快照。
     * @throws IllegalArgumentException 颜色、令牌、字体引用或必需集合非法时抛出。
     */
    fun snapshot(
        skin: DuskSkin,
        dark: Boolean,
        highContrast: Boolean = false,
        reducedMotion: Boolean = false,
        glassEnabled: Boolean = false,
        dynamicColor: Boolean = false,
        dynamicColorScheme: ColorScheme? = null,
    ): DuskThemeSnapshot {
        if (dynamicColor && dynamicColorScheme != null) duskColorRoles(dynamicColorScheme).forEach { (id, color) ->
            require(runCatching { designColor(color) }.isSuccess) {
                resolveDuskUiError(
                    null,
                    "dusk_ui_error_design_dusk_color_dynamic_color_missing_invalid",
                    id,
                )
            }
        }
        val resolved = resolveDuskTheme(skin, dark, DuskThemeOptions(dynamicColor, highContrast),
            explicitReducedMotion = reducedMotion, dynamicScheme = dynamicColorScheme)
        return DuskThemeSnapshot(resolved, glassEnabled, designEntries(resolved, glassEnabled))
    }

    /**
     * 转换为保留原始单位及继承来源的通用设计格式。
     * @param snapshot 已解析快照。
     * @return 键排序、两空格缩进、末尾单换行的文本。
     * @throws IllegalArgumentException 快照存在不可结构化值时抛出。
     */
    fun toJson(snapshot: DuskThemeSnapshot): String = canonicalDesignJson(mapOf(
        "schema" to "dusk.design-tokens", "schemaVersion" to snapshot.schemaVersion,
        "skinId" to snapshot.skinId, "mode" to if (snapshot.dark) "dark" else "light",
        "profile" to mapOf("dynamicColorRequested" to snapshot.dynamicColorRequested, "dynamicColorApplied" to snapshot.dynamicColorApplied,
            "highContrast" to snapshot.highContrast, "reducedMotion" to snapshot.reducedMotion, "glassEnabled" to snapshot.glassEnabled),
        "tokens" to snapshot.nodes.mapValues { (_, node) -> designLeaf(node) },
    ))

    /**
     * 转换为设计密度与字号缩放均为一的原生设计工具格式。
     * @param snapshot 已解析快照。
     * @return 单个令牌集合；运行策略与动效使用明确的文本扩展。
     * @throws IllegalArgumentException 节点无法按冻结映射投影时抛出。
     */
    fun toTokensStudioJson(snapshot: DuskThemeSnapshot): String = tokensStudioJson(snapshot)
}

private fun designLeaf(node: DuskDesignToken): Map<String, Any> = buildMap {
    put("type", node.type.wireName)
    put("value", when (node) {
        is Rgba -> node.hex
        is Dimension -> mapOf("amount" to node.size.value, "unit" to "dp")
        is Duration -> mapOf("amount" to node.millis, "unit" to "ms")
        is Ratio -> node.amount
        is Policy -> node.enabled
        is Base -> node.color.name
        is Spring -> with(node.spring) { mapOf("dampingRatio" to dampingRatio, "stiffness" to stiffness) }
        is Bezier -> with(node.curve) { mapOf("x1" to x1, "y1" to y1, "x2" to x2, "y2" to y2) }
        is Font -> with(node.family) { mapOf(
            "id" to designId, "designFamily" to designName,
            "kind" to if (this is DuskFontToken.Named) "named" else "system-default",
        ) }
        is Typography -> with(node.text) { mapOf(
            "fontSize" to fontSize.dimension(), "lineHeight" to lineHeight.dimension(),
            "fontWeight" to fontWeight, "letterSpacing" to letterSpacing.dimension(), "fontFamily" to fontFamily.designId,
        ) }
    })
    if (node is Typography && node.text.inheritedFields.isNotEmpty()) {
        put("extensions", mapOf("dusk" to mapOf("source" to mapOf(
            "kind" to "inherited", "role" to requireNotNull(node.text.sourceRole), "fields" to node.text.inheritedFields.sorted(),
        ))))
    }
}

private fun TextUnit.dimension() = mapOf("amount" to value, "unit" to "sp")

private fun designEntries(resolved: DuskResolvedTheme, enabled: Boolean): List<Pair<String, DuskDesignToken>> = buildList {
    fun put(id: String, node: DuskDesignToken) { add("dusk.$id" to node) }
    val tokens = resolved.tokens
    duskColorRoles(resolved.colors).forEach { (id, value) -> put("color.$id", Rgba(designColor(value))) }
    with(tokens.shapes) { mapOf("extraSmall" to extraSmall, "small" to small, "medium" to medium, "large" to large, "extraLarge" to extraLarge) }
        .forEach { (id, value) -> put("shape.$id", Dimension(value)) }
    with(tokens.spacing) { mapOf("none" to none, "xs" to xs, "sm" to sm, "md" to md, "lg" to lg, "xl" to xl, "xxl" to xxl, "xxxl" to xxxl) }
        .forEach { (id, value) -> put("spacing.$id", Dimension(value)) }
    with(tokens.density) { mapOf("compact" to compact, "regular" to regular, "touch" to touch, "row" to row, "page" to page, "panel" to panel) }
        .forEach { (id, value) -> put("density.$id", Dimension(value)) }
    val fonts = linkedMapOf<String, DuskFontToken>()
    tokens.typography.roles.forEach { (id, text) ->
        fonts[text.fontFamily.designId] = text.fontFamily
        put("typography.$id", Typography(text))
    }
    fonts.forEach { (id, font) -> put("font.$id", Font(font)) }
    with(tokens.motion) {
        mapOf("short" to shortMillis, "medium" to mediumMillis, "long" to longMillis)
            .forEach { (id, value) -> put("motion.$id", Duration(value)) }
        mapOf("press" to press, "travel" to travel, "grow" to grow, "settle" to settle)
            .forEach { (id, value) -> put("motion.$id", Spring(value)) }
        mapOf("standard" to standard, "emphasized" to emphasized)
            .forEach { (id, value) -> put("motion.$id", Bezier(value)) }
    }
    with(tokens.glass) {
        DuskGlassMaterial.entries.forEach { material ->
            val id = material.name.lowercase(java.util.Locale.ROOT)
            val base = material(material)
            put("glass.material.$id.base", Base(base.base))
            put("glass.material.$id.lightAlpha", Ratio(base.lightAlpha))
            put("glass.material.$id.darkAlpha", Ratio(base.darkAlpha))
            put("glass.material.$id.elevation", Dimension(base.elevation))
            val colors = resolveDuskGlassColors(material, resolved.colors, resolved.highContrast, this)
            mapOf("fill" to colors.fill, "content" to colors.content, "rim" to colors.rim, "shade" to colors.shade).forEach { (role, color) -> put("glass.resolved.$id.$role", Rgba(designColor(color))) }
            put("glass.resolved.$id.elevation", Dimension(colors.elevation))
        }
        mapOf("rimLightAlpha" to rimLightAlpha, "rimDarkAlpha" to rimDarkAlpha, "rimHighContrastAlpha" to rimHighContrastAlpha,
            "shadeLightAlpha" to shadeLightAlpha, "shadeDarkAlpha" to shadeDarkAlpha, "highlightWhiteAlpha" to highlightWhiteAlpha,
            "highlightBlackAlpha" to highlightBlackAlpha, "pressScale" to pressScale).forEach { (id, value) -> put("glass.config.$id", Ratio(value)) }
        put("glass.config.blurRadius", Dimension(blurRadius))
        put("glass.config.edgeWidth", Dimension(edgeWidth))
    }
    mapOf("effectsEnabled" to false, "scrolling" to false, "highContrast" to resolved.highContrast,
        "reducedMotion" to resolved.reducedMotion, "glassEnabled" to enabled).forEach { (id, value) -> put("policy.$id", Policy(value)) }
}

