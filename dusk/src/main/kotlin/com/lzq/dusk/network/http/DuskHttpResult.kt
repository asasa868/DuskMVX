/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:05
 * @version 2.0.0
 * @description: 网络请求结果的密封分类
 *
 * 成功、业务失败、网络异常与序列化异常各自独立成支，调用方必须显式处理；
 * 保留 M2 阶段的通用失败分支以兼容既有调用点，新增分支只补充更精确的失败语义。
 */
package com.lzq.dusk.network.http

import java.io.IOException

/** 通过互斥分支表达请求结果，失败不伪装为成功空值。 */
sealed interface DuskHttpResult<out T> {
    /** 保存请求成功时的业务值，业务值是否可空由类型参数决定。 */
    data class Success<T>(val value: T) : DuskHttpResult<T>

    /**
     * 通用失败，保留给 M2 阶段已经编写的调用点。
     *
     * 新代码应优先匹配 [NetworkFailure]、[SerializationFailure] 与 [ApiFailure] 以获得更精确的分类。
     */
    data class Failure(val cause: Throwable, val statusCode: Int? = null) : DuskHttpResult<Nothing>

    /**
     * 业务失败：HTTP 或信封明确表达了失败，而不是传输或解码问题。
     *
     * @param code 业务码，HTTP 状态不可解析时退化为状态码。
     * @param message 服务端消息，缺失时为空。
     * @param statusCode 实际 HTTP 状态码。
     */
    data class ApiFailure(
        val code: Int,
        val message: String?,
        val statusCode: Int,
    ) : DuskHttpResult<Nothing>

    /** 网络异常：连接、读写、超时或取消之外的传输层失败。 */
    data class NetworkFailure(val cause: IOException) : DuskHttpResult<Nothing>

    /** 序列化异常：响应体无法按约定的信封与数据类型解码。 */
    data class SerializationFailure(
        val cause: Throwable,
        val rawBody: String? = null,
    ) : DuskHttpResult<Nothing>
}
