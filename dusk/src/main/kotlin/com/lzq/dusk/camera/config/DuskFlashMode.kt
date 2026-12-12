/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:20
 * @version 2.3.0
 * @description: 闪光灯模式
 *
 * 与 CameraX 的闪光灯常量一一对应，宿主只按语义选择。
 */
package com.lzq.dusk.camera.config

/** 拍照闪光灯模式。 */
enum class DuskFlashMode {
    /** 关闭闪光灯。 */
    OFF,

    /** 始终闪光。 */
    ON,

    /** 由系统根据环境亮度决定。 */
    AUTO,
}
