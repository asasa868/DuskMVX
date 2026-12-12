/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:21
 * @version 2.3.0
 * @description: 相机错误统一分类
 *
 * 相机内核的异常在包内收敛为固定分类，宿主只按分类决定提示与重试。
 */
package com.lzq.dusk.camera.capture

/** 相机失败的原因分类。 */
enum class DuskCameraError {
    /** 缺少相机或录音权限。 */
    PERMISSION_DENIED,

    /** 设备没有可用相机，或相机被其他进程占用。 */
    UNAVAILABLE,

    /** 拍照失败，如写入存储失败或保存回调报错。 */
    CAPTURE_FAILED,

    /** 录像开始、进行或结束失败。 */
    RECORDING_FAILED,

    /** 其余未归类错误。 */
    UNKNOWN,
}
