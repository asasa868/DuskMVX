/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:45
 * @version 2.0.0
 * @description: 系统栏内边距快照
 *
 * 以不可变数据类承载状态栏与导航栏占位，界面层不再直接处理 `WindowInsetsCompat` 的平台差异。
 */
package com.lzq.dusk.core.ui

import androidx.core.view.WindowInsetsCompat

/** 系统栏内边距，单位与 `WindowInsetsCompat` 一致（像素）。 */
data class SystemBarInsets(
    val statusBarTop: Int = 0,
    val navigationBarBottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0,
) {
    companion object {
        /** 从系统栏与显示切口合并后的内边距生成快照。 */
        fun from(insets: WindowInsetsCompat): SystemBarInsets {
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            return SystemBarInsets(
                statusBarTop = bars.top,
                navigationBarBottom = bars.bottom,
                left = bars.left,
                right = bars.right,
            )
        }
    }
}
