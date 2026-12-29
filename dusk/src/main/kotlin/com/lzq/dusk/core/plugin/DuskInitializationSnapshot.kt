/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:20
 * @version 2.0.0
 * @description: 脱敏初始化快照
 *
 * 快照只包含插件标识、阶段、来源、状态与耗时，绝不携带应用实例、磁盘路径、
 * 客户端对象或异常消息，可安全用于线上诊断与宿主自检。
 */
package com.lzq.dusk.core.plugin

import androidx.annotation.AnyThread

/** 单个插件的安装结果。 */
@AnyThread
data class DuskPluginSnapshot(
    /** 插件标识。 */
    val id: String,
    /** 插件所属阶段。 */
    val stage: InitStage,
    /** 插件配置来源。 */
    val source: PluginSource,
    /** 插件最终状态。 */
    val state: PluginInstallState,
    /** 安装耗时（毫秒），恒为非负值。 */
    val durationMs: Long,
)

/** 一次初始化流程的脱敏结果。 */
@AnyThread
data class DuskInitializationSnapshot(
    /** 启动阶段是否已完成。 */
    val isInitialized: Boolean = false,
    /** 延迟阶段是否已激活。 */
    val isDeferredActivated: Boolean = false,
    /** 以插件标识为键的安装结果。 */
    val plugins: Map<String, DuskPluginSnapshot> = emptyMap(),
) {
    companion object {
        /** 未初始化时的空快照。 */
        val EMPTY: DuskInitializationSnapshot = DuskInitializationSnapshot()
    }
}
