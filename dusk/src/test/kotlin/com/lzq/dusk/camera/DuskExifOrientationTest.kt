/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:24
 * @version 2.3.0
 * @description: EXIF 方向计算测试
 *
 * 覆盖前后摄在 0/90/180/270 目标旋转下的角度推导，以及角度到 EXIF 常量的映射。
 */
package com.lzq.dusk.camera

import android.view.Surface
import androidx.exifinterface.media.ExifInterface
import com.lzq.dusk.camera.capture.DuskExifOrientation
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskExifOrientationTest {
    @Test
    fun backCameraSubtractsTargetRotationFromSensorOrientation() {
        assertEquals(90, DuskExifOrientation.rotationDegrees(90, Surface.ROTATION_0, isFrontFacing = false))
        assertEquals(0, DuskExifOrientation.rotationDegrees(90, Surface.ROTATION_90, isFrontFacing = false))
        assertEquals(270, DuskExifOrientation.rotationDegrees(90, Surface.ROTATION_180, isFrontFacing = false))
        assertEquals(180, DuskExifOrientation.rotationDegrees(90, Surface.ROTATION_270, isFrontFacing = false))
    }

    @Test
    fun frontCameraAddsTargetRotationToSensorOrientation() {
        assertEquals(270, DuskExifOrientation.rotationDegrees(270, Surface.ROTATION_0, isFrontFacing = true))
        assertEquals(0, DuskExifOrientation.rotationDegrees(270, Surface.ROTATION_90, isFrontFacing = true))
        assertEquals(90, DuskExifOrientation.rotationDegrees(270, Surface.ROTATION_180, isFrontFacing = true))
        assertEquals(180, DuskExifOrientation.rotationDegrees(270, Surface.ROTATION_270, isFrontFacing = true))
    }

    @Test
    fun angleAlwaysFallsIntoSupportedQuadrants() {
        listOf(0, 90, 180, 270).forEach { sensor ->
            listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270).forEach { rotation ->
                listOf(true, false).forEach { front ->
                    val degrees = DuskExifOrientation.rotationDegrees(sensor, rotation, front)
                    assertEquals("角度必须为 0/90/180/270，实际 $degrees", 0, degrees % 90)
                }
            }
        }
    }

    @Test
    fun angleIsMappedToExifConstant() {
        assertEquals(ExifInterface.ORIENTATION_NORMAL, DuskExifOrientation.exifValue(0))
        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, DuskExifOrientation.exifValue(90))
        assertEquals(ExifInterface.ORIENTATION_ROTATE_180, DuskExifOrientation.exifValue(180))
        assertEquals(ExifInterface.ORIENTATION_ROTATE_270, DuskExifOrientation.exifValue(270))
        assertEquals(ExifInterface.ORIENTATION_NORMAL, DuskExifOrientation.exifValue(360))
        assertEquals(ExifInterface.ORIENTATION_ROTATE_270, DuskExifOrientation.exifValue(-90))
    }
}
