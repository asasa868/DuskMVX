/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:28
 * @version 2.3.0
 * @description: 照片 EXIF 方向计算
 *
 * 用传感器方向、目标旋转与镜头朝向推导照片应有的顺时针旋转角；
 * 仅在文件缺少 EXIF 方向时用它补齐，避免对已正确的文件重复旋转。
 */
package com.lzq.dusk.camera.capture

import android.view.Surface
import androidx.exifinterface.media.ExifInterface

/** 照片方向计算器。 */
internal object DuskExifOrientation {
    /**
     * 计算照片相对于传感器原始像素需要顺时针旋转的角度。
     *
     * 后置：`(传感器方向 - 目标旋转 + 360) % 360`；
     * 前置：`(传感器方向 + 目标旋转) % 360`，与系统相机写入的 EXIF 约定一致。
     *
     * @param sensorOrientation 相机传感器的安装方向，取值 0/90/180/270。
     * @param targetRotation `Surface.ROTATION_*` 常量。
     * @param isFrontFacing 是否前置镜头。
     * @return 0/90/180/270 的顺时针角度。
     */
    fun rotationDegrees(sensorOrientation: Int, targetRotation: Int, isFrontFacing: Boolean): Int {
        val target = targetRotationDegrees(targetRotation)
        val raw = if (isFrontFacing) sensorOrientation + target else sensorOrientation - target
        return ((raw % 360) + 360) % 360
    }

    /** 把顺时针角度映射为 EXIF 方向常量。 */
    fun exifValue(rotationDegrees: Int): Int = when (((rotationDegrees % 360) + 360) % 360) {
        90 -> ExifInterface.ORIENTATION_ROTATE_90
        180 -> ExifInterface.ORIENTATION_ROTATE_180
        270 -> ExifInterface.ORIENTATION_ROTATE_270
        else -> ExifInterface.ORIENTATION_NORMAL
    }

    /** 把 `Surface.ROTATION_*` 常量换算为角度。 */
    private fun targetRotationDegrees(rotation: Int): Int = when (rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }
}
