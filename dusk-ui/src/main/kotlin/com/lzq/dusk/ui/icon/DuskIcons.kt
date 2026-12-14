/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 16:00
 * @version 2.5.0
 * @description: 内置图标集
 *
 * 只提供骨架必须的少量常用图标，全部用 2dp 圆头描边绘制，颜色由 `Icon` 的 tint 决定；
 * 不引入 material-icons-extended，其余图标由宿主传入 `ImageVector`。
 */
package com.lzq.dusk.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 内置图标，24dp 视口，描边随 tint 变化。 */
object DuskIcons {
    /** 返回。 */
    val ArrowBack: ImageVector by lazy {
        icon("DuskArrowBack", autoMirror = true) {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        }
    }

    /** 向右（进入下一级）。 */
    val ArrowForward: ImageVector by lazy {
        icon("DuskArrowForward", autoMirror = true) {
            moveTo(9f, 5f)
            lineTo(16f, 12f)
            lineTo(9f, 19f)
        }
    }

    /** 关闭。 */
    val Close: ImageVector by lazy {
        icon("DuskClose") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }

    /** 搜索。 */
    val Search: ImageVector by lazy {
        icon("DuskSearch") {
            moveTo(10f, 4f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 10f, y1 = 16f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 10f, y1 = 4f)
            moveTo(14.6f, 14.6f)
            lineTo(20f, 20f)
        }
    }

    /** 更多（竖排三点）。 */
    val MoreVert: ImageVector by lazy {
        icon("DuskMoreVert") {
            moveTo(12f, 5.2f)
            lineTo(12f, 5.3f)
            moveTo(12f, 11.95f)
            lineTo(12f, 12.05f)
            moveTo(12f, 18.7f)
            lineTo(12f, 18.8f)
        }
    }

    /** 勾选。 */
    val Check: ImageVector by lazy {
        icon("DuskCheck") {
            moveTo(5f, 12.5f)
            lineTo(9.5f, 17f)
            lineTo(19f, 7f)
        }
    }

    /** 显示密码（眼睛）。 */
    val Visibility: ImageVector by lazy {
        icon("DuskVisibility") {
            moveTo(2f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 22f, y1 = 12f)
            moveTo(2f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = false, x1 = 22f, y1 = 12f)
            moveTo(9.5f, 12f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 14.5f, y1 = 12f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 9.5f, y1 = 12f)
        }
    }

    /** 隐藏密码（带斜线的眼睛）。 */
    val VisibilityOff: ImageVector by lazy {
        icon("DuskVisibilityOff") {
            moveTo(2f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 22f, y1 = 12f)
            moveTo(2f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = false, x1 = 22f, y1 = 12f)
            moveTo(9.5f, 12f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 14.5f, y1 = 12f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 9.5f, y1 = 12f)
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }

    /** 向下箭头。 */
    val ArrowDown: ImageVector by lazy {
        icon("DuskArrowDown") {
            moveTo(6f, 9.5f)
            lineTo(12f, 15.5f)
            lineTo(18f, 9.5f)
        }
    }

    private fun icon(name: String, autoMirror: Boolean = false, pathBuilder: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror,
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathBuilder,
        ).build()
}
