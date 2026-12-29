/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:23
 * @version 2.3.0
 * @description: 媒体能力异常
 *
 * 只在能力不可用（插件未安装）或用法错误时抛出，播放失败一律走状态机，
 * 不通过异常打断调用方。
 */
package com.lzq.dusk.media.player

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException

/**
 * 媒体能力的显式异常。
 *
 * @param message 构造时的文案快照；公共构造保留宿主传入的自定义说明。
 * @param cause 原始异常，可为空。
 */
class DuskMediaException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = EMPTY_ARGS

    /** 稳定资源键；公共构造使用通用文案键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey
        get() = keyOverride ?: DEFAULT_ERROR_KEY

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal companion object {
        private val DEFAULT_ERROR_KEY = DuskErrorKey("dusk_error_media_failed")
        private val EMPTY_ARGS = emptyArray<Any?>()

        /**
         * 供框架调用点使用精确资源键创建异常，保留动态参数。
         */
        internal fun fromKey(
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskMediaException = DuskMediaException(
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
            cause = cause,
        ).also {
            it.keyOverride = errorKey
            it.formatArgs = args.copyOf()
        }
    }
}
