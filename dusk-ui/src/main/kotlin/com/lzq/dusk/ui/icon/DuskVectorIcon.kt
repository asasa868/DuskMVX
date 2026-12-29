/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:30
 * @version 2.5.0
 * @description: 方向性图标在 RTL 下的镜像绘制
 *
 * Compose 的 `Icon` 不读取 `ImageVector.autoMirror`，外层 `graphicsLayer` 也不改变它的成图，
 * 所以这里在 RTL 下改用「按视口中心水平翻转后的矢量副本」绘制：几何本身被镜像，
 * 搜索、更多这类无方向图标不受影响。
 */
package com.lzq.dusk.ui.icon

import androidx.annotation.UiThread
import androidx.compose.foundation.Image
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** 按图标自身的 autoMirror 声明在 RTL 下镜像。 */
@UiThread
@Composable
internal fun DuskVectorIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val direction = LocalLayoutDirection.current
    val rendered = remember(imageVector, direction) { resolveIcon(imageVector, direction) }
    Image(
        painter = rememberVectorPainter(rendered),
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = if (tint.isSpecified) ColorFilter.tint(tint) else null,
    )
}

/** 按布局方向选择原图或镜像副本；只有声明了 autoMirror 的图标会在 RTL 下翻转。 */
internal fun resolveIcon(imageVector: ImageVector, direction: LayoutDirection): ImageVector =
    if (direction == LayoutDirection.Rtl && imageVector.autoMirror) imageVector.mirroredCopy() else imageVector

/**
 * 生成水平翻转后的矢量副本。
 *
 * 内置图标都是根级路径，按视口中心做 x 轴翻转即可；遇到嵌套分组时保持原图，
 * 避免在库里猜一个不完整的变换。
 */
private fun ImageVector.mirroredCopy(): ImageVector {
    val paths = root.filterIsInstance<VectorPath>()
    if (paths.size != root.size) return this
    val builder = ImageVector.Builder(
        name = name + "Rtl",
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    builder.addGroup(
        scaleX = -1f,
        scaleY = 1f,
        pivotX = viewportWidth / 2f,
        pivotY = viewportHeight / 2f,
    )
    paths.forEach { path ->
        builder.addPath(
            pathData = path.pathData,
            pathFillType = path.pathFillType,
            name = path.name + "Rtl",
            fill = path.fill ?: SolidColor(Color.Black),
            fillAlpha = path.fillAlpha,
            stroke = path.stroke,
            strokeAlpha = path.strokeAlpha,
            strokeLineWidth = path.strokeLineWidth,
            strokeLineCap = path.strokeLineCap,
            strokeLineJoin = path.strokeLineJoin,
            strokeLineMiter = path.strokeLineMiter,
            trimPathStart = path.trimPathStart,
            trimPathEnd = path.trimPathEnd,
            trimPathOffset = path.trimPathOffset,
        )
    }
    builder.clearGroup()
    return builder.build()
}
