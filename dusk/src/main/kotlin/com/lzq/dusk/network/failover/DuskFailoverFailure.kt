/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 域名容灾的失败分类
 *
 * 只有网络传输层失败才允许切换地址；TLS、证书与 HTTP 5xx 都不属于地址不可达，
 * 切换过去既不能解决问题，还可能把请求发给不该接收的一方。
 */
package com.lzq.dusk.network.failover

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 允许触发备用地址切换的传输层失败类型。 */
enum class DuskFailoverFailure {
    /** 建立连接失败，如端口拒绝、路由不可达。 */
    CONNECT,

    /** 连接或读写超时。 */
    TIMEOUT,

    /** 域名解析失败。 */
    DNS,
}

/**
 * 把 OkHttp 抛出的 IO 异常归类为容灾失败类型。
 *
 * 未识别的异常（TLS/证书、协议错误、取消等）返回 `null`，调用方必须按「不切换」处理。
 */
internal fun classifyFailoverFailure(error: IOException): DuskFailoverFailure? = when (error) {
    is UnknownHostException -> DuskFailoverFailure.DNS
    is SocketTimeoutException -> DuskFailoverFailure.TIMEOUT
    is ConnectException -> DuskFailoverFailure.CONNECT
    else -> null
}
