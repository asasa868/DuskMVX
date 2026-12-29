/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:22
 * @version 2.1.0
 * @description: 离线操作处理器契约
 *
 * 宿主按业务注册处理器，Worker 只负责从队列取出载荷并分发，
 * 业务失败通过 [Result] 表达；参数类 [IllegalArgumentException] 不重试，其他失败按配置重试。
 */
package com.lzq.dusk.work.operation

import androidx.annotation.WorkerThread

/**
 * 离线操作处理器。
 *
 * 实现必须是幂等的：同一幂等键的操作可能因进程死亡、退避重试而被执行多次。
 *
 * @see DuskWork.registerHandler
 */
fun interface DuskOperationHandler {
    /**
     * 执行一次离线操作。
     *
     * @param payload 入队时携带的字符串载荷，通常为小体积 JSON。
     * @return 成功返回 [Result.success]；参数类失败立即终结；其他失败由框架按退避策略重试。
     */
    @WorkerThread
    suspend fun execute(payload: String): Result<Unit>
}
