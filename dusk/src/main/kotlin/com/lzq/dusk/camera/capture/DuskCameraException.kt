/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:25
 * @version 2.3.0
 * @description: 相机能力异常
 *
 * 仅在需要返回结果的调用失败（拍照、结束录像）或能力不可用时抛出；
 * 启动失败与权限缺失优先通过状态机表达。
 */
package com.lzq.dusk.camera.capture

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException

/**
 * 相机能力的显式异常。
 *
 * @param error 统一分类后的错误原因。
 * @param message 构造时的文案快照；公共构造保留宿主传入的自定义说明。
 * @param cause 原始异常，可为空。
 */
class DuskCameraException(
    val error: DuskCameraError,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = EMPTY_ARGS

    /** 稳定资源键；公共构造按 [error] 选择通用文案键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey
        get() = keyOverride ?: when (error) {
            DuskCameraError.PERMISSION_DENIED -> DuskErrorKey("dusk_error_camera_permission_denied")
            DuskCameraError.UNAVAILABLE -> DuskErrorKey("dusk_error_camera_unavailable")
            DuskCameraError.CAPTURE_FAILED -> DuskErrorKey("dusk_error_camera_capture_failed")
            DuskCameraError.RECORDING_FAILED -> DuskErrorKey("dusk_error_camera_recording_failed")
            DuskCameraError.UNKNOWN -> DuskErrorKey("dusk_error_camera_unknown")
        }

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal companion object {
        private val EMPTY_ARGS = emptyArray<Any?>()

        /**
         * 供框架调用点使用精确资源键创建异常，保留分类与动态参数。
         */
        internal fun fromKey(
            error: DuskCameraError,
            errorKey: DuskErrorKey,
            vararg args: Any?,
            cause: Throwable? = null,
            context: Context? = null,
        ): DuskCameraException = DuskCameraException(
            error = error,
            message = DuskErrorText.resolveMessage(context, errorKey, *args),
            cause = cause,
        ).also {
            it.keyOverride = errorKey
            it.formatArgs = args.copyOf()
        }
    }
}
