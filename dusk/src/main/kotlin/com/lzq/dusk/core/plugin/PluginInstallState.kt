/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:20
 * @version 2.0.0
 * @description: 插件安装状态
 *
 * 状态只描述引擎视角的可观测结果，不携带异常消息等敏感信息，可直接进入脱敏快照。
 */
package com.lzq.dusk.core.plugin

/** 描述单个插件在一次初始化流程中的最终状态。 */
enum class PluginInstallState {
    /** 已成功执行安装逻辑。 */
    INSTALLED,

    /** 属于延迟阶段且尚未被宿主激活。 */
    PENDING_DEFERRED,

    /** 因进程策略限制在本进程内被跳过。 */
    SKIPPED_PROCESS,

    /** 安装失败并已执行事务回滚。 */
    ROLLED_BACK,

    /** 被宿主显式禁装，不参与本次装配。 */
    DISABLED,
}
