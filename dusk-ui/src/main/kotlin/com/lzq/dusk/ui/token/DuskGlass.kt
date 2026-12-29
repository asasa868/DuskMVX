/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 15:00
 * @version 2.9.0
 * @description: 玻璃材质与降级策略
 *
 * 将视觉材质与渲染能力分开，确保低版本和滚动中的显示体验稳定。
 */
package com.lzq.dusk.ui.token

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import java.util.Locale

internal fun duskContrastRatio(a: Color, b: Color): Float {
    require(a.alpha == 1f && b.alpha == 1f)
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** 玻璃按职责分为清透控件、磨砂输入、着色操作与厚浮层。 */
enum class DuskGlassMaterial {
    /** 轻量控件的透亮玻璃。 */
    CLEAR,
    /** 输入与承载信息的磨砂玻璃。 */
    FROSTED,
    /** 主操作的强调着色玻璃。 */
    TINTED,
    /** 浮层与提示的厚玻璃。 */
    THICK,
}

/**
 * 宿主可以在滚动、节能或高对比场景显式关闭背景采样。
 *
 * @param effectsEnabled 是否允许实时背景效果，默认关闭。
 * @param scrolling 当前背景或列表是否滚动。
 * @param highContrast 是否提高文字对比度并关闭透明采样。
 */
@Immutable
data class DuskGlassPolicy(
    val effectsEnabled: Boolean = false,
    val scrolling: Boolean = false,
    val highContrast: Boolean = false,
)

/** 默认静态材质，实时背景由宿主在小范围明确启用。 */
val LocalDuskGlassPolicy = compositionLocalOf { DuskGlassPolicy() }

/** 所有条件满足时才允许硬件背景模糊，文字始终绘制在独立前景。 */
fun duskGlassUsesBackdrop(apiLevel: Int, hardwareAccelerated: Boolean, hasBackdrop: Boolean, reducedMotion: Boolean, policy: DuskGlassPolicy): Boolean =
    apiLevel >= 31 && hardwareAccelerated && hasBackdrop && policy.effectsEnabled &&
        !policy.scrolling && !policy.highContrast && !reducedMotion

/**
 * 已通过黑白两种极端背景对比度约束的材质颜色。
 *
 * @param fill 材质底色，绘制在背景与前景之间。
 * @param content 与最终底色匹配的前景色。
 * @param rim 边缘高光。
 * @param shade 内侧暗边与环境阴影颜色。
 * @param elevation 浮起材质的软阴影高度。
 */
@Immutable
data class DuskGlassColors(
    val fill: Color,
    val content: Color,
    val rim: Color,
    val shade: Color,
    val elevation: Dp,
)

/**
 * 生成四种材质，透明度不足以保障文字对比度时自动加厚填充。
 *
 * @param material 材质类型。
 * @param scheme 当前不透明主题配色。
 * @param highContrast 是否采用更高对比度及不透明填充。
 * @return 可用于材质与前景的成套颜色。
 * @throws IllegalArgumentException 主题底色或内容色透明时抛出。
 */
fun duskGlassColors(material: DuskGlassMaterial, scheme: ColorScheme, highContrast: Boolean = false): DuskGlassColors =
    resolveDuskGlassColors(material, scheme, highContrast, DuskGlassTokens.Default)

internal fun resolveDuskGlassColors(material: DuskGlassMaterial, scheme: ColorScheme, highContrast: Boolean, tokens: DuskGlassTokens): DuskGlassColors {
    val dark = scheme.surface.luminance() < 0.5f
    val definition = tokens.material(material)
    val base = if (definition.base == DuskGlassBase.PRIMARY) scheme.primary else scheme.surface
    val preferredInk = if (definition.base == DuskGlassBase.PRIMARY) scheme.onPrimary else scheme.onSurface
    require(base.alpha == 1f && preferredInk.alpha == 1f) {
        resolveDuskUiError(
            null,
            "dusk_ui_error_tokens_glass_theme_base_content_colors_must_opaque",
        )
    }
    val alpha = if (dark) definition.darkAlpha else definition.lightAlpha
    val minimum = if (highContrast) 7f else 4.5f
    var fill = base.copy(alpha = if (highContrast) 1f else alpha)
    var ink = preferredInk
    fun readable(candidate: Color, background: Color): Boolean {
        val extremes = listOf(background.compositeOver(Color.White), background.compositeOver(Color.Black))
        return extremes.all { color ->
            duskContrastRatio(candidate, color) >= minimum && (highContrast ||
                (duskContrastRatio(candidate, Color.White.copy(alpha = tokens.highlightWhiteAlpha).compositeOver(color)) >= minimum &&
                    duskContrastRatio(candidate, Color.Black.copy(alpha = tokens.highlightBlackAlpha).compositeOver(color)) >= minimum))
        }
    }
    var found = false
    for (step in 0..100) {
        fill = base.copy(alpha = if (highContrast) 1f else alpha + (1f - alpha) * step / 100f)
        ink = listOf(preferredInk, Color.Black, Color.White).firstOrNull {
            readable(it, fill)
        } ?: continue
        found = true
        break
    }
    if (!found) {
        ink = if (duskContrastRatio(base, Color.Black) >= duskContrastRatio(base, Color.White)) Color.Black else Color.White
        val target = if (ink == Color.Black) Color.White else Color.Black
        fill = (0..100).asSequence().map { lerp(base, target, it / 100f) }.firstOrNull { readable(ink, it) }
            ?: throw IllegalArgumentException(
                resolveDuskUiError(
                    null,
                    "dusk_ui_error_token_glass_contrast_unsatisfiable",
                    material.name.lowercase(Locale.ROOT),
                ),
            )
    }
    return DuskGlassColors(
        fill = fill, content = ink,
        rim = if (highContrast) ink.copy(alpha = tokens.rimHighContrastAlpha) else Color.White.copy(alpha = if (dark) tokens.rimDarkAlpha else tokens.rimLightAlpha),
        shade = Color.Black.copy(alpha = if (dark) tokens.shadeDarkAlpha else tokens.shadeLightAlpha),
        elevation = definition.elevation,
    )
}
