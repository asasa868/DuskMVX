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

/**
 * 相机能力的显式异常。
 *
 * @param error 统一分类后的错误原因。
 * @param message 面向开发者的中文说明。
 * @param cause 原始异常，可为空。
 */
class DuskCameraException(
    val error: DuskCameraError,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
