/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:24
 * @version 2.1.0
 * @description: 离线队列的可见快照
 *
 * 把 `WorkInfo` 收敛为框架自有类型，宿主不必依赖 `androidx.work` 的具体枚举；
 * 状态与尝试次数直接来自 `WorkManager` 的持久化记录。
 */
package com.lzq.dusk.work.operation

import java.util.UUID

/** 离线队列中一条操作的可见状态。 */
data class DuskPendingOperation(
    /** `WorkRequest` 标识，可直接传给 [DuskWork.cancel]。 */
    val id: UUID,
    /** 入队时的幂等键。 */
    val idempotencyKey: String,
    /** 当前生命周期状态。 */
    val state: DuskWorkState,
    /** 已经执行过的尝试次数，首次执行前为零。 */
    val attemptCount: Int,
)

/** 离线操作的生命周期状态，与 `WorkInfo.State` 一一对应。 */
enum class DuskWorkState {
    /** 已入队，等待约束满足。 */
    ENQUEUED,

    /** 正在执行。 */
    RUNNING,

    /** 执行成功。 */
    SUCCEEDED,

    /** 执行永久失败、参数无效或暂态失败已达到重试上限。 */
    FAILED,

    /** 被前置任务阻塞。 */
    BLOCKED,

    /** 已被取消。 */
    CANCELLED,
}
