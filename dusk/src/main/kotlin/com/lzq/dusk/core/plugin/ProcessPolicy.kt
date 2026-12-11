/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:20
 * @version 2.0.0
 * @description: 插件生效的进程策略
 *
 * 多进程应用默认只在主进程装配框架能力，子进程如需完整能力可显式改为 [ALL]。
 */
package com.lzq.dusk.core.plugin

/** 声明插件允许生效的进程范围。 */
enum class ProcessPolicy {
    /** 仅在主进程装配，子进程直接跳过且不产生任何副作用。 */
    MAIN_ONLY,

    /** 所有进程都装配，子进程必须自行承担重复初始化的成本。 */
    ALL,
}
