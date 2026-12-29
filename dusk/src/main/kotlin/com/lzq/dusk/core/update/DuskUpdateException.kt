/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:47
 * @version 2.1.0
 * @description: 应用内更新统一异常
 *
 * 更新链路上的失败都以本异常抛出，宿主按 [DuskUpdateError] 区分提示文案与重试策略，
 * 不需要解析异常消息文本。
 */
package com.lzq.dusk.core.update

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException

/** 更新流程的失败原因。 */
enum class DuskUpdateError {
    /** SHA-256 不匹配、安装包大小不符、安装包无法解析或更新信息不合法。 */
    VERIFICATION_FAILED,

    /** 安装包包名与当前应用不一致。 */
    PACKAGE_MISMATCH,

    /** 安装包版本号低于更新信息声明的版本号。 */
    VERSION_TOO_LOW,

    /** 系统没有可处理 APK 安装的应用。 */
    INSTALLER_MISSING,

    /** 下载、连接或落盘失败。 */
    DOWNLOAD_FAILED,
}

/**
 * 更新流程的统一异常。
 *
 * @property reason 失败原因分类，宿主可据此决定提示文案与是否重试。
 * @property errorKey 稳定资源键；公共构造按 [reason] 选择通用文案键。
 * @param message 构造时的文案快照；公共构造保留宿主传入的自定义说明。
 * @param cause 原始异常，便于诊断。
 */
class DuskUpdateException(
    val reason: DuskUpdateError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = EMPTY_ARGS

    /** 稳定资源键；公共构造按 [reason] 选择通用文案键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey
        get() = keyOverride ?: when (reason) {
            DuskUpdateError.VERIFICATION_FAILED -> DuskErrorKey("dusk_error_update_verification_failed")
            DuskUpdateError.PACKAGE_MISMATCH -> DuskErrorKey("dusk_error_update_package_mismatch")
            DuskUpdateError.VERSION_TOO_LOW -> DuskErrorKey("dusk_error_update_version_too_low")
            DuskUpdateError.INSTALLER_MISSING -> DuskErrorKey("dusk_error_update_installer_missing")
            DuskUpdateError.DOWNLOAD_FAILED -> DuskErrorKey("dusk_error_update_download_failed")
        }

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal companion object {
        private val EMPTY_ARGS = emptyArray<Any?>()

        /**
         * 供框架调用点使用精确资源键创建异常，保留分类与动态参数。
         */
        internal fun fromKey(
            reason: DuskUpdateError,
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskUpdateException = DuskUpdateException(
            reason = reason,
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
            cause = cause,
        ).also {
            it.keyOverride = errorKey
            it.formatArgs = args.copyOf()
        }
    }
}
