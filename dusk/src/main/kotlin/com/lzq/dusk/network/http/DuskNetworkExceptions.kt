/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:08
 * @version 2.0.0
 * @description: 网络层异常类型
 *
 * 异常只表达可直接分类的失败，不包装取消异常；调用方可以按类型决定重试或提示。
 */
package com.lzq.dusk.network.http

import java.io.IOException

/** 网络超时，底层为 OkHttp 的读写或调用超时。 */
class DuskNetworkTimeoutException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** HTTP 状态码不符合预期。 */
class DuskHttpStatusException(
    /** 实际 HTTP 状态码。 */
    val statusCode: Int,
    message: String = "HTTP 状态码 $statusCode",
) : IOException(message)
