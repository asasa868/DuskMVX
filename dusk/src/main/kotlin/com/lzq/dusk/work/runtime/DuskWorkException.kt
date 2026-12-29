/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:18
 * @version 2.1.0
 * @description: 后台能力异常
 *
 * 统一表达「插件未安装」「参数非法」「下载失败」「处理器缺失」等可恢复错误，
 * 继承 [IllegalStateException] 以便宿主按状态错误统一兜底。
 */
package com.lzq.dusk.work.runtime

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException

/**
 * 后台能力相关错误。
 *
 * @param message 构造时的文案快照；公共构造保留宿主传入的自定义说明。
 * @param cause 底层原因，可能为空。
 */
class DuskWorkException(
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
        private val DEFAULT_ERROR_KEY = DuskErrorKey("dusk_error_work_failed")
        private val EMPTY_ARGS = emptyArray<Any?>()

        /**
         * 供框架调用点使用精确资源键创建异常，保留动态参数。
         */
        internal fun fromKey(
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskWorkException = DuskWorkException(
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
            cause = cause,
        ).also {
            it.keyOverride = errorKey
            it.formatArgs = args.copyOf()
        }
    }
}
