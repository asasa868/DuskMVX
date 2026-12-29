/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:51
 * @version 2.8.0
 * @description 窗口令牌和内容栅格
 *
 * 窗口和折痕随应用可用空间变化，宿主无需判断设备型号。
 */
package com.lzq.dusk.compose.adaptive

import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lzq.dusk.compose.activity.DuskWindowWidthClass
import com.lzq.dusk.compose.activity.EXPANDED_BREAKPOINT_DP
import com.lzq.dusk.compose.activity.MEDIUM_BREAKPOINT_DP
import com.lzq.dusk.compose.activity.resolveDuskWindowWidthClass

/** 高度断点为 480 和 900，单位为密度无关像素。 */
enum class DuskWindowHeightClass { COMPACT, MEDIUM, EXPANDED }

/** 窗口坐标系的物理像素范围，零厚度折痕也能分隔两栏。 */
data class DuskHinge(val bounds: Rect, val vertical: Boolean)

/** 仅保留会分隔、遮挡或折起的铰链。可注入形态用于预览和测试。 */
data class DuskWindow(
    val width: DuskWindowWidthClass,
    val height: DuskWindowHeightClass,
    val tabletop: Boolean = false,
    val hinges: List<DuskHinge> = emptyList(),
)

/** 从当前应用窗口读取断点，桌面窗口缩放和分屏会触发重新计算。 */
@UiThread
@Composable
fun currentDuskWindow(): DuskWindow {
    val info = currentWindowAdaptiveInfoV2()
    val size = info.windowSizeClass
    val posture = info.windowPosture
    return DuskWindow(
        when {
            size.isWidthAtLeastBreakpoint(EXPANDED_BREAKPOINT_DP) -> DuskWindowWidthClass.EXPANDED
            size.isWidthAtLeastBreakpoint(MEDIUM_BREAKPOINT_DP) -> DuskWindowWidthClass.MEDIUM
            else -> DuskWindowWidthClass.COMPACT
        },
        when {
            size.isHeightAtLeastBreakpoint(900) -> DuskWindowHeightClass.EXPANDED
            size.isHeightAtLeastBreakpoint(480) -> DuskWindowHeightClass.MEDIUM
            else -> DuskWindowHeightClass.COMPACT
        },
        posture.isTabletop,
        posture.hingeList.filter { it.isSeparating || it.isOccluding || !it.isFlat }
            .map { DuskHinge(it.bounds, it.isVertical) },
    )
}

/** 按实际内容宽度提供四、八、十二列令牌。 */
@AnyThread
fun duskGridColumns(width: Dp): Int {
    require(width.value.isFinite() && width >= 0.dp)
    return when (resolveDuskWindowWidthClass(width.value.toInt())) {
        DuskWindowWidthClass.COMPACT -> 4
        DuskWindowWidthClass.MEDIUM -> 8
        DuskWindowWidthClass.EXPANDED -> 12
    }
}

/** 在父布局中水平居中并限制行宽，内容按局部宽度选择跨列数。 */
@UiThread
@Composable
fun DuskBoundedContent(
    modifier: Modifier = Modifier,
    limit: Dp = 1200.dp,
    content: @Composable (columns: Int) -> Unit,
) {
    require(limit.value.isFinite() && limit > 0.dp)
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = limit).fillMaxWidth()) {
            content(duskGridColumns(maxWidth))
        }
    }
}
