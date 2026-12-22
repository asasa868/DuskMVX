/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: 形状令牌
 *
 * 统一圆角刻度，并提供既有 `Shapes` 互操作映射，主题层无需重复定义。
 */
package com.lzq.dusk.ui.token

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** 全局形状刻度。 */
object DuskShapes {
    /** 小控件圆角。 */
    val extraSmall: RoundedCornerShape = RoundedCornerShape(8.dp)

    /** 标签与小按钮圆角。 */
    val small: RoundedCornerShape = RoundedCornerShape(12.dp)

    /** 常规卡片圆角。 */
    val medium: RoundedCornerShape = RoundedCornerShape(20.dp)

    /** 容器与弹层圆角。 */
    val large: RoundedCornerShape = RoundedCornerShape(24.dp)

    /** 底部弹层与大面板圆角。 */
    val extraLarge: RoundedCornerShape = RoundedCornerShape(32.dp)

    /** 与既有 `Shapes` 公开签名互操作的形状映射。 */
    val material: Shapes
        get() = Shapes(
            extraSmall = extraSmall,
            small = small,
            medium = medium,
            large = large,
            extraLarge = extraLarge,
        )
}
