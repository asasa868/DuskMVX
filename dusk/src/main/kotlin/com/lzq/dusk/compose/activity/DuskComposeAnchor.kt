/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 声明式界面最小锚点
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.compose.activity

import com.lzq.dusk.core.ui.DuskThemeMode

/** 声明界面宿主采用的主题模式，当前阶段不持有界面或活动实例。 */
interface DuskComposeAnchor {
    /** 默认跟随系统主题。 */
    val themeMode: DuskThemeMode get() = DuskThemeMode.SYSTEM
}
