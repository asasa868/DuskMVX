/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 结构化玻璃材质参数
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.token

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 玻璃基础色及首选内容色所依赖的颜色组。 */
enum class DuskGlassBase {
    /** 表面及其内容色。 */
    SURFACE,
    /** 主色及其内容色。 */
    PRIMARY,
}

/**
 * 单一玻璃材质，参数依次为基础色组、亮暗透明度与抬升高度。
 *
 * @throws IllegalArgumentException 透明度越界或高度非法时抛出。
 */
@Immutable
data class DuskGlassMaterialTokens(val base: DuskGlassBase, val lightAlpha: Float, val darkAlpha: Float, val elevation: Dp) {
    init {
        requireDuskAlpha("lightAlpha", lightAlpha)
        requireDuskAlpha("darkAlpha", darkAlpha)
        requireDuskDimension("elevation", elevation)
    }
}

internal fun requireDuskAlpha(id: String, value: Float) {
    require(value.isFinite() && value in 0f..1f) {
        resolveDuskUiError(null, "dusk_ui_error_tokens_must_between_0_1", id)
    }
}

/**
 * 四种玻璃材质与绘制配置，参数对应材质、边缘、阴影、高光、模糊及按压比例。
 *
 * 可读性与平台降级由框架强制执行，不能通过参数降低。
 * @throws IllegalArgumentException 透明度、尺寸或按压比例非法时抛出。
 */
@Immutable
data class DuskGlassTokens(
    val clear: DuskGlassMaterialTokens = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 0.72f, 0.76f, 2.dp),
    val frosted: DuskGlassMaterialTokens = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 0.88f, 0.90f, 2.dp),
    val tinted: DuskGlassMaterialTokens = DuskGlassMaterialTokens(DuskGlassBase.PRIMARY, 0.94f, 0.94f, 2.dp),
    val thick: DuskGlassMaterialTokens = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 0.97f, 0.97f, 8.dp),
    val rimLightAlpha: Float = 0.66f,
    val rimDarkAlpha: Float = 0.22f,
    val rimHighContrastAlpha: Float = 0.5f,
    val shadeLightAlpha: Float = 0.08f,
    val shadeDarkAlpha: Float = 0.20f,
    val highlightWhiteAlpha: Float = 0.10f,
    val highlightBlackAlpha: Float = 0.025f,
    val blurRadius: Dp = 16.dp,
    val edgeWidth: Dp = 1.dp,
    val pressScale: Float = 1.035f,
) {
    init {
        listOf("rimLightAlpha" to rimLightAlpha, "rimDarkAlpha" to rimDarkAlpha, "rimHighContrastAlpha" to rimHighContrastAlpha, "shadeLightAlpha" to shadeLightAlpha, "shadeDarkAlpha" to shadeDarkAlpha, "highlightWhiteAlpha" to highlightWhiteAlpha, "highlightBlackAlpha" to highlightBlackAlpha).forEach { (id, value) -> requireDuskAlpha("dusk.glass.config.$id", value) }
        requireDuskDimension("dusk.glass.config.blurRadius", blurRadius)
        requireDuskDimension("dusk.glass.config.edgeWidth", edgeWidth)
        require(pressScale.isFinite() && pressScale >= 1f) {
            resolveDuskUiError(
                null,
                "dusk_ui_error_tokens_dusk_glass_config_pressscale_must_not_less",
            )
        }
    }
    internal fun material(material: DuskGlassMaterial): DuskGlassMaterialTokens = when (material) {
        DuskGlassMaterial.CLEAR -> clear
        DuskGlassMaterial.FROSTED -> frosted
        DuskGlassMaterial.TINTED -> tinted
        DuskGlassMaterial.THICK -> thick
    }
    companion object {
        /** 既有材质和绘制参数的唯一结构来源。 */
        val Default = DuskGlassTokens()
    }
}

