/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 形状、间距与语义尺寸令牌
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.token

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun requireDuskDimension(id: String, value: Dp) {
    require(value.value.isFinite() && value.value >= 0f) {
        resolveDuskUiError(
            null,
            "dusk_ui_error_tokens_must_non_negative_finite_dimension",
            id,
        )
    }
}

private fun corner(shape: RoundedCornerShape): Dp = shape.topStart.toPx(Size.Zero, Density(1f)).dp

/**
 * 固定均匀圆角集合，参数依次为五个由小到大的圆角。
 *
 * @throws IllegalArgumentException 任一圆角为负数或非有限值时抛出。
 */
@Immutable
data class DuskShapeTokens(
    val extraSmall: Dp = corner(DuskShapes.extraSmall),
    val small: Dp = corner(DuskShapes.small),
    val medium: Dp = corner(DuskShapes.medium),
    val large: Dp = corner(DuskShapes.large),
    val extraLarge: Dp = corner(DuskShapes.extraLarge),
) {
    init { listOf("extraSmall" to extraSmall, "small" to small, "medium" to medium, "large" to large, "extraLarge" to extraLarge).forEach { (id, value) -> requireDuskDimension("dusk.shape.$id", value) } }

    /** 返回与当前五项圆角对应的材质形状。 */
    val material: Shapes = Shapes(extraSmall = RoundedCornerShape(extraSmall), small = RoundedCornerShape(small), medium = RoundedCornerShape(medium), large = RoundedCornerShape(large), extraLarge = RoundedCornerShape(extraLarge))

    companion object {
        /** 来自既有形状对象的只读默认集合。 */
        val Default = DuskShapeTokens()
    }
}

/**
 * 间距集合，各参数对应同名语义刻度。
 *
 * @throws IllegalArgumentException 任一尺寸为负数或非有限值时抛出。
 */
@Immutable
data class DuskSpacingTokens(
    val none: Dp = DuskSpacing.none,
    val xs: Dp = DuskSpacing.xs,
    val sm: Dp = DuskSpacing.sm,
    val md: Dp = DuskSpacing.md,
    val lg: Dp = DuskSpacing.lg,
    val xl: Dp = DuskSpacing.xl,
    val xxl: Dp = DuskSpacing.xxl,
    val xxxl: Dp = DuskSpacing.xxxl,
) {
    init {
        listOf("none" to none, "xs" to xs, "sm" to sm, "md" to md, "lg" to lg, "xl" to xl, "xxl" to xxl, "xxxl" to xxxl).forEach { (id, value) ->
            requireDuskDimension(resolveDuskUiError(null, "dusk_ui_error_tokens_spacing", id), value)
        }
    }

    companion object {
        /** 来自既有间距对象的只读默认集合。 */
        val Default = DuskSpacingTokens()
    }
}

/**
 * 语义尺寸集合，各参数对应同名语义刻度。
 *
 * @throws IllegalArgumentException 任一尺寸为负数或非有限值时抛出。
 */
@Immutable
data class DuskDensityTokens(
    val compact: Dp = DuskDensity.compact,
    val regular: Dp = DuskDensity.regular,
    val touch: Dp = DuskDensity.touch,
    val row: Dp = DuskDensity.row,
    val page: Dp = DuskDensity.page,
    val panel: Dp = DuskDensity.panel,
) {
    init {
        listOf("compact" to compact, "regular" to regular, "touch" to touch, "row" to row, "page" to page, "panel" to panel).forEach { (id, value) ->
            requireDuskDimension(
                resolveDuskUiError(null, "dusk_ui_error_tokens_semantic_dimension", id),
                value,
            )
        }
    }

    /** 皮肤尺寸不得降低交互区域的四十八逻辑像素底线。 */
    internal val minimumTouch: Dp get() = maxOf(48.dp, touch)

    companion object {
        /** 来自既有语义尺寸对象的只读默认集合。 */
        val Default = DuskDensityTokens()
    }
}

