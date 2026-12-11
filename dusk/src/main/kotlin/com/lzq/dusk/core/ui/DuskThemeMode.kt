/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:20
 * @version 2.0.0
 * @description: 主题模式声明
 *
 * 主题模式属于纯数据枚举，下沉到内核包后界面层与外观控制器共用同一份定义，
 * 避免核心能力反向依赖声明式界面包。
 */
package com.lzq.dusk.core.ui

/** 允许宿主跟随系统或明确指定明暗主题。 */
enum class DuskThemeMode { SYSTEM, LIGHT, DARK }
