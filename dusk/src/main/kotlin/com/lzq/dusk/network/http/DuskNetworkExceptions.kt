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

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException
import java.io.IOException

/**
 * 网络超时，底层为 OkHttp 的读写或调用超时。
 *
 * 公共构造的 `message` 原样保留；[DuskLocalizedException.localizedMessage] 按通用超时资源键重新解析。
 */
class DuskNetworkTimeoutException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = EMPTY_ARGS

    /** 稳定资源键；公共构造使用通用超时文案键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey
        get() = keyOverride ?: DEFAULT_ERROR_KEY

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal companion object {
        private val DEFAULT_ERROR_KEY = DuskErrorKey("dusk_error_network_timeout")
        private val EMPTY_ARGS = emptyArray<Any?>()

        /**
         * 供框架调用点使用精确资源键创建超时异常，保留动态参数。
         */
        internal fun fromKey(
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskNetworkTimeoutException = DuskNetworkTimeoutException(
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
            cause = cause,
        ).also {
            it.keyOverride = errorKey
            it.formatArgs = args.copyOf()
        }
    }
}

/**
 * HTTP 状态码不符合预期。
 *
 * 显式传入的 `message` 原样保留；[DuskLocalizedException.localizedMessage] 按状态码资源键重新解析。
 */
class DuskHttpStatusException(
    /** 实际 HTTP 状态码。 */
    val statusCode: Int,
    message: String = DuskErrorText.resolveMessage(HTTP_STATUS_ERROR_KEY, statusCode),
) : IOException(message), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = arrayOf(statusCode)

    /** 稳定资源键；公共构造使用 HTTP 状态码通用文案键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey
        get() = keyOverride ?: HTTP_STATUS_ERROR_KEY

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal companion object {
        private val HTTP_STATUS_ERROR_KEY = DuskErrorKey("dusk_error_http_result_http_status_code")

        /**
         * 供框架调用点使用精确资源键创建状态码异常。
         */
        internal fun fromKey(
            statusCode: Int,
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskHttpStatusException = DuskHttpStatusException(
            statusCode = statusCode,
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
        ).apply {
            keyOverride = errorKey
            formatArgs = args.copyOf()
            if (cause != null) initCause(cause)
        }
    }
}
