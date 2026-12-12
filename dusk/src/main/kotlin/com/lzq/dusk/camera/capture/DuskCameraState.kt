/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:22
 * @version 2.3.0
 * @description: 相机状态机契约
 *
 * 状态由 [DuskCamera] 统一维护，CameraX 的异常与生命周期细节不会出现在公开签名中。
 */
package com.lzq.dusk.camera.capture

import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens

/** 相机的高层状态。 */
sealed interface DuskCameraState {
    /** 尚未启动，或已停止。 */
    data object Idle : DuskCameraState

    /** 正在绑定相机与用例。 */
    data object Starting : DuskCameraState

    /**
     * 相机就绪，可拍照或开始录像。
     *
     * @param lens 当前镜头方向。
     * @param zoomRatio 当前缩放倍率，已夹取到设备能力范围。
     * @param flash 当前闪光灯模式。
     */
    data class Ready(val lens: DuskLens, val zoomRatio: Float, val flash: DuskFlashMode) : DuskCameraState

    /**
     * 相机失败。
     *
     * @param error 统一分类后的错误原因。
     * @param cause 原始异常，仅供诊断，不应直接展示给用户。
     */
    data class Error(val error: DuskCameraError, val cause: Throwable? = null) : DuskCameraState

    /**
     * 正在录像。
     *
     * @param elapsedMs 已录制时长，单位毫秒。
     */
    data class Recording(val elapsedMs: Long) : DuskCameraState
}
