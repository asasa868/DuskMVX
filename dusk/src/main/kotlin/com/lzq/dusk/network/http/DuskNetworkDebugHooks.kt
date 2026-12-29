/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 网络调试钩子
 *
 * 仅模块内可见：debug 能力包在首次网络请求前登记观察者与预览上限，
 * 网络层据此挂载抓包拦截器并提供运行期 Base URL 覆盖。未登记时零开销。
 */
package com.lzq.dusk.network.http

import androidx.annotation.AnyThread

/** 一次抓包事件的阶段。 */
internal enum class DuskNetworkDebugPhase {
    /** 请求即将发出。 */
    STARTED,

    /** 收到响应。 */
    FINISHED,

    /** 请求在传输层失败。 */
    FAILED,
}

/** 一条网络调试事件，字段均为脱敏前的原始值，由 debug 包决定如何展示与导出。 */
internal data class DuskNetworkDebugEvent(
    val phase: DuskNetworkDebugPhase,
    val method: String,
    val url: String,
    val statusCode: Int?,
    val durationMillis: Long,
    val atMillis: Long,
    val requestHeaders: Map<String, String>,
    val responseHeaders: Map<String, String>,
    val bodyPreview: String?,
)

/** 抓包观察者；实现方不得抛出异常，网络层仍会额外隔离。 */
internal fun interface DuskNetworkDebugObserver {
    fun onEvent(event: DuskNetworkDebugEvent)
}

/** 网络调试钩子的进程级登记表。 */
@AnyThread
internal object DuskNetworkDebugHooks {
    /** 当前抓包观察者；为空表示不挂载拦截器。 */
    @Volatile
    var observer: DuskNetworkDebugObserver? = null

    /** 运行期 Base URL 覆盖值；为空表示不覆盖。 */
    @Volatile
    var baseUrlOverride: String? = null

    /** 响应体预览字节上限，默认 1 KiB。 */
    @Volatile
    var bodyPreviewBytes: Int = DEFAULT_PREVIEW_BYTES

    /** 允许抓取正文的响应体长度上限；超过时只记录头信息。 */
    @Volatile
    var bodyPreviewSourceLimitBytes: Long = DEFAULT_SOURCE_LIMIT_BYTES

    /** 清空全部钩子，供插件回滚与测试隔离使用。 */
    internal fun reset() {
        observer = null
        baseUrlOverride = null
        bodyPreviewBytes = DEFAULT_PREVIEW_BYTES
        bodyPreviewSourceLimitBytes = DEFAULT_SOURCE_LIMIT_BYTES
    }

    internal const val DEFAULT_PREVIEW_BYTES: Int = 1024

    internal const val DEFAULT_SOURCE_LIMIT_BYTES: Long = 64L * 1024L
}
