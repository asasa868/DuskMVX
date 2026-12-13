/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试抓包记录
 *
 * 只保存诊断所需的最小字段；请求与响应头保持原值供面板展示，
 * 导出诊断时统一脱敏，不落盘、不上报。
 */
package com.lzq.dusk.debug.network

/** 一条网络抓包记录。 */
data class DuskNetworkRecord(
    /** 自增序号，进程内唯一。 */
    val id: Long,
    /** HTTP 方法。 */
    val method: String,
    /** 完整请求地址。 */
    val url: String,
    /** 响应状态码；传输层失败时为空。 */
    val statusCode: Int?,
    /** 请求耗时，单位毫秒。 */
    val durationMillis: Long,
    /** 请求头，同名多值以逗号合并。 */
    val requestHeaders: Map<String, String>,
    /** 响应头，同名多值以逗号合并。 */
    val responseHeaders: Map<String, String>,
    /** 响应体预览；二进制、流式或超限内容为空。 */
    val bodyPreview: String?,
    /** 请求开始时间，Unix 毫秒。 */
    val atMillis: Long,
)
