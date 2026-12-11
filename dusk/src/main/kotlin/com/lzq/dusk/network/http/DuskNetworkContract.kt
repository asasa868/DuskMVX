/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 最小网络执行契约
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.network.http

/** 表达一次异步请求，不指定传输实现或全局客户端。 */
interface DuskNetworkContract {
    /** 执行传入请求并保留成功或失败的明确分支。 */
    suspend fun <T> execute(request: suspend () -> DuskHttpResult<T>): DuskHttpResult<T>
}
