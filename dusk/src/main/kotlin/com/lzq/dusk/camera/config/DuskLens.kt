/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:20
 * @version 2.3.0
 * @description: 相机镜头方向
 *
 * 只表达前后摄语义，不暴露 CameraX 的 CameraSelector。
 */
package com.lzq.dusk.camera.config

/** 可用的镜头方向。 */
enum class DuskLens {
    /** 后置摄像头。 */
    BACK,

    /** 前置摄像头。 */
    FRONT,
}
