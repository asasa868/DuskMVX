/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 完整排版角色与显式字体声明
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.token

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import java.util.Collections

internal fun requireDuskId(id: String) {
    require(Regex("[a-z][a-z0-9]*(?:-[a-z0-9]+)*").matches(id)) {
        resolveDuskUiError(null, "dusk_ui_error_token_id_format_invalid", id)
    }
}

/** 字体必须使用系统默认或显式登记的设计族，禁止从运行时对象字符串猜测。 */
@Immutable
sealed interface DuskFontToken {
    /** 跟随系统字体，设计工具使用明确的系统代理。 */
    data object SystemDefault : DuskFontToken

    /**
     * 显式字体登记，同一标识在一套排版中必须复用同一个登记对象。
     * @param id 稳定字体标识。
     * @param designFamily 设计工具中的字体族名称。
     * @param runtime 实际渲染的字体族。
     * @throws IllegalArgumentException 标识或设计族为空、非法时抛出。
     */
    @Immutable
    class Named(val id: String, val designFamily: String, val runtime: FontFamily) : DuskFontToken {
        init {
            requireDuskId(id)
            require(id != "system-default" && designFamily.isNotBlank()) {
                resolveDuskUiError(null, "dusk_ui_error_token_font_declaration_required")
            }
        }
    }
}

/**
 * 可导出的文字结构，公开构造参数必须使用具体字号单位，保留负字距。
 *
 * 默认排版另保留继承来源和原始样式，使默认绘制与既有版本一致。
 * @throws IllegalArgumentException 字号、行高、字重或字距非法时抛出。
 */
@Immutable
class DuskTextToken private constructor(
    val fontSize: TextUnit,
    val lineHeight: TextUnit,
    val fontWeight: Int,
    val letterSpacing: TextUnit,
    val fontFamily: DuskFontToken,
    val sourceRole: String?,
    val inheritedFields: List<String>,
    private val originalStyle: TextStyle?,
) {
    /**
     * 登记显式文字样式。
     * @param fontSize 非负有限字号。
     * @param lineHeight 非负有限行高。
     * @param fontWeight 一至一千的字重。
     * @param letterSpacing 有限字距，允许负值。
     * @param fontFamily 已登记的字体声明。
     * @throws IllegalArgumentException 样式参数非法时抛出。
     */
    constructor(fontSize: TextUnit, lineHeight: TextUnit, fontWeight: Int = 400, letterSpacing: TextUnit = 0.sp, fontFamily: DuskFontToken = DuskFontToken.SystemDefault) :
        this(fontSize, lineHeight, fontWeight, letterSpacing, fontFamily, null, emptyList(), null)

    init {
        require(fontSize.isSp && fontSize.value.isFinite() && fontSize.value >= 0f) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_font_size_must_non_negative_finite_sp")
        }
        require(lineHeight.isSp && lineHeight.value.isFinite() && lineHeight.value >= 0f) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_line_height_must_non_negative_finite_sp")
        }
        require(letterSpacing.isSp && letterSpacing.value.isFinite()) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_letter_spacing_must_finite_sp")
        }
        require(fontWeight in 1..1000) {
            resolveDuskUiError(null, "dusk_ui_error_tokens_font_weight_must_between_1_1000")
        }
    }

    internal fun style(): TextStyle = originalStyle ?: TextStyle(
        fontSize = fontSize, lineHeight = lineHeight, fontWeight = FontWeight(fontWeight), letterSpacing = letterSpacing,
        fontFamily = when (val font = fontFamily) { DuskFontToken.SystemDefault -> null; is DuskFontToken.Named -> font.runtime },
    )

    internal companion object {
        fun inherited(role: String, style: TextStyle, baseline: TextStyle): DuskTextToken {
            require(style.fontFamily == null || style.fontFamily == FontFamily.Default || style.fontFamily == baseline.fontFamily) {
                resolveDuskUiError(
                    null,
                    "dusk_ui_error_tokens_font_dusk_typography_not_registered",
                    role,
                )
            }
            val inherited = mutableListOf<String>()
            fun dimension(name: String, value: TextUnit, fallback: TextUnit): TextUnit = if (value.isSpecified) value else {
                inherited += name
                require(fallback.isSp) {
                    resolveDuskUiError(
                        null,
                        "dusk_ui_error_token_typography_inheritance_unresolved",
                        role,
                        name,
                    )
                }
                fallback
            }
            val size = dimension("fontSize", style.fontSize, baseline.fontSize)
            val height = dimension("lineHeight", style.lineHeight, baseline.lineHeight)
            val spacing = dimension("letterSpacing", style.letterSpacing, baseline.letterSpacing)
            val weight = style.fontWeight?.weight ?: run { inherited += "fontWeight"; requireNotNull(baseline.fontWeight).weight }
            if (style.fontFamily == null) inherited += "fontFamily"
            return DuskTextToken(size, height, weight, spacing, DuskFontToken.SystemDefault, role,
                Collections.unmodifiableList(inherited.toList()), style)
        }
    }
}

private val baselineTypography = Typography()
private fun defaultText(role: String): DuskTextToken = DuskTextToken.inherited(role, typographyRoles(DuskTypography.material).getValue(role), typographyRoles(baselineTypography).getValue(role))

internal fun typographyRoles(value: Typography): Map<String, TextStyle> = mapOf(
    "displayLarge" to value.displayLarge,
    "displayMedium" to value.displayMedium,
    "displaySmall" to value.displaySmall,
    "headlineLarge" to value.headlineLarge,
    "headlineMedium" to value.headlineMedium,
    "headlineSmall" to value.headlineSmall,
    "titleLarge" to value.titleLarge,
    "titleMedium" to value.titleMedium,
    "titleSmall" to value.titleSmall,
    "bodyLarge" to value.bodyLarge,
    "bodyMedium" to value.bodyMedium,
    "bodySmall" to value.bodySmall,
    "labelLarge" to value.labelLarge,
    "labelMedium" to value.labelMedium,
    "labelSmall" to value.labelSmall,
    "displayLargeEmphasized" to value.displayLargeEmphasized,
    "displayMediumEmphasized" to value.displayMediumEmphasized,
    "displaySmallEmphasized" to value.displaySmallEmphasized,
    "headlineLargeEmphasized" to value.headlineLargeEmphasized,
    "headlineMediumEmphasized" to value.headlineMediumEmphasized,
    "headlineSmallEmphasized" to value.headlineSmallEmphasized,
    "titleLargeEmphasized" to value.titleLargeEmphasized,
    "titleMediumEmphasized" to value.titleMediumEmphasized,
    "titleSmallEmphasized" to value.titleSmallEmphasized,
    "bodyLargeEmphasized" to value.bodyLargeEmphasized,
    "bodyMediumEmphasized" to value.bodyMediumEmphasized,
    "bodySmallEmphasized" to value.bodySmallEmphasized,
    "labelLargeEmphasized" to value.labelLargeEmphasized,
    "labelMediumEmphasized" to value.labelMediumEmphasized,
    "labelSmallEmphasized" to value.labelSmallEmphasized,
)

/**
 * 完整三十个排版角色，参数按基础十五角色和对应强调十五角色排列。
 *
 * 每个参数均为显式字体声明和结构化文字值。
 * @throws IllegalArgumentException 同一字体标识使用冲突登记时抛出。
 */
@Immutable
data class DuskTypographyTokens(
    val displayLarge: DuskTextToken = defaultText("displayLarge"),
    val displayMedium: DuskTextToken = defaultText("displayMedium"),
    val displaySmall: DuskTextToken = defaultText("displaySmall"),
    val headlineLarge: DuskTextToken = defaultText("headlineLarge"),
    val headlineMedium: DuskTextToken = defaultText("headlineMedium"),
    val headlineSmall: DuskTextToken = defaultText("headlineSmall"),
    val titleLarge: DuskTextToken = defaultText("titleLarge"),
    val titleMedium: DuskTextToken = defaultText("titleMedium"),
    val titleSmall: DuskTextToken = defaultText("titleSmall"),
    val bodyLarge: DuskTextToken = defaultText("bodyLarge"),
    val bodyMedium: DuskTextToken = defaultText("bodyMedium"),
    val bodySmall: DuskTextToken = defaultText("bodySmall"),
    val labelLarge: DuskTextToken = defaultText("labelLarge"),
    val labelMedium: DuskTextToken = defaultText("labelMedium"),
    val labelSmall: DuskTextToken = defaultText("labelSmall"),
    val displayLargeEmphasized: DuskTextToken = defaultText("displayLargeEmphasized"),
    val displayMediumEmphasized: DuskTextToken = defaultText("displayMediumEmphasized"),
    val displaySmallEmphasized: DuskTextToken = defaultText("displaySmallEmphasized"),
    val headlineLargeEmphasized: DuskTextToken = defaultText("headlineLargeEmphasized"),
    val headlineMediumEmphasized: DuskTextToken = defaultText("headlineMediumEmphasized"),
    val headlineSmallEmphasized: DuskTextToken = defaultText("headlineSmallEmphasized"),
    val titleLargeEmphasized: DuskTextToken = defaultText("titleLargeEmphasized"),
    val titleMediumEmphasized: DuskTextToken = defaultText("titleMediumEmphasized"),
    val titleSmallEmphasized: DuskTextToken = defaultText("titleSmallEmphasized"),
    val bodyLargeEmphasized: DuskTextToken = defaultText("bodyLargeEmphasized"),
    val bodyMediumEmphasized: DuskTextToken = defaultText("bodyMediumEmphasized"),
    val bodySmallEmphasized: DuskTextToken = defaultText("bodySmallEmphasized"),
    val labelLargeEmphasized: DuskTextToken = defaultText("labelLargeEmphasized"),
    val labelMediumEmphasized: DuskTextToken = defaultText("labelMediumEmphasized"),
    val labelSmallEmphasized: DuskTextToken = defaultText("labelSmallEmphasized"),
) {
    /** 不可修改的完整角色登记表，供快照逐项检查。 */
    val roles: Map<String, DuskTextToken> = Collections.unmodifiableMap(linkedMapOf(
        "displayLarge" to displayLarge,
        "displayMedium" to displayMedium,
        "displaySmall" to displaySmall,
        "headlineLarge" to headlineLarge,
        "headlineMedium" to headlineMedium,
        "headlineSmall" to headlineSmall,
        "titleLarge" to titleLarge,
        "titleMedium" to titleMedium,
        "titleSmall" to titleSmall,
        "bodyLarge" to bodyLarge,
        "bodyMedium" to bodyMedium,
        "bodySmall" to bodySmall,
        "labelLarge" to labelLarge,
        "labelMedium" to labelMedium,
        "labelSmall" to labelSmall,
        "displayLargeEmphasized" to displayLargeEmphasized,
        "displayMediumEmphasized" to displayMediumEmphasized,
        "displaySmallEmphasized" to displaySmallEmphasized,
        "headlineLargeEmphasized" to headlineLargeEmphasized,
        "headlineMediumEmphasized" to headlineMediumEmphasized,
        "headlineSmallEmphasized" to headlineSmallEmphasized,
        "titleLargeEmphasized" to titleLargeEmphasized,
        "titleMediumEmphasized" to titleMediumEmphasized,
        "titleSmallEmphasized" to titleSmallEmphasized,
        "bodyLargeEmphasized" to bodyLargeEmphasized,
        "bodyMediumEmphasized" to bodyMediumEmphasized,
        "bodySmallEmphasized" to bodySmallEmphasized,
        "labelLargeEmphasized" to labelLargeEmphasized,
        "labelMediumEmphasized" to labelMediumEmphasized,
        "labelSmallEmphasized" to labelSmallEmphasized,
    ))
    init {
        val fonts = mutableMapOf<String, DuskFontToken.Named>()
        roles.forEach { (role, text) ->
            val font = text.fontFamily
            if (font is DuskFontToken.Named) {
                val previous = fonts.putIfAbsent(font.id, font)
                require(previous == null || previous === font) {
                    resolveDuskUiError(
                        null,
                        "dusk_ui_error_token_font_id_conflict",
                        role,
                        font.id,
                    )
                }
            }
        }
    }
    /** 返回用于实际渲染的完整排版，默认继承态不被具体设计投影覆盖。 */
    val material: Typography = Typography(
        displayLarge = displayLarge.style(),
        displayMedium = displayMedium.style(),
        displaySmall = displaySmall.style(),
        headlineLarge = headlineLarge.style(),
        headlineMedium = headlineMedium.style(),
        headlineSmall = headlineSmall.style(),
        titleLarge = titleLarge.style(),
        titleMedium = titleMedium.style(),
        titleSmall = titleSmall.style(),
        bodyLarge = bodyLarge.style(),
        bodyMedium = bodyMedium.style(),
        bodySmall = bodySmall.style(),
        labelLarge = labelLarge.style(),
        labelMedium = labelMedium.style(),
        labelSmall = labelSmall.style(),
        displayLargeEmphasized = displayLargeEmphasized.style(),
        displayMediumEmphasized = displayMediumEmphasized.style(),
        displaySmallEmphasized = displaySmallEmphasized.style(),
        headlineLargeEmphasized = headlineLargeEmphasized.style(),
        headlineMediumEmphasized = headlineMediumEmphasized.style(),
        headlineSmallEmphasized = headlineSmallEmphasized.style(),
        titleLargeEmphasized = titleLargeEmphasized.style(),
        titleMediumEmphasized = titleMediumEmphasized.style(),
        titleSmallEmphasized = titleSmallEmphasized.style(),
        bodyLargeEmphasized = bodyLargeEmphasized.style(),
        bodyMediumEmphasized = bodyMediumEmphasized.style(),
        bodySmallEmphasized = bodySmallEmphasized.style(),
        labelLargeEmphasized = labelLargeEmphasized.style(),
        labelMediumEmphasized = labelMediumEmphasized.style(),
        labelSmallEmphasized = labelSmallEmphasized.style(),
    )
    companion object {
        /** 从锁定依赖与既有排版对象派生的只读集合。 */
        val Default = DuskTypographyTokens()
    }
}

