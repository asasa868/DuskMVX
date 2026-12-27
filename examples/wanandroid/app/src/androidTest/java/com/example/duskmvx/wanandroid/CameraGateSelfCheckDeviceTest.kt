/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/28
 * @version 2.11.3
 * @description: 相机设备门禁的跨系统按钮与镜头能力自检
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.camera.config.DuskLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test

/** 在同一台设备上复验不同系统的资源命名、授权文案和镜头组合。 */
class CameraGateSelfCheckDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()

    @Test
    fun permissionIdsTakePrecedenceOverLabelsAcrossPackages() {
        for (owner in listOf("com.android.permissioncontroller", "com.google.android.permissioncontroller")) {
            for (button in CameraPermissionButton.entries) {
                val id = "$owner:id/${button.id}"
                assertEquals(button, CameraPermissionButton.identify(id, "Allow", "拒绝"))
            }
        }
        assertNull(CameraPermissionButton.identify("com.android.permissioncontroller:id/permission_allow_button_extra", null, null))
    }

    @Test
    fun permissionLabelsRequireAnExactAction() {
        val labels = mapOf(
            CameraPermissionButton.ALLOW to listOf("Allow", "允许"),
            CameraPermissionButton.FOREGROUND to listOf("While using the app", "仅在使用该应用时允许"),
            CameraPermissionButton.ONCE to listOf("Only this time", "仅本次"),
            CameraPermissionButton.DENY to listOf("Deny", "Don't allow", "DON’T ALLOW", "拒绝", "不允许"),
        )
        for ((button, names) in labels) {
            for (name in names) {
                assertEquals(button, CameraPermissionButton.identify(null, name, null))
                assertEquals(button, CameraPermissionButton.identify("android:id/button1", null, " $name "))
            }
        }
        assertNull(CameraPermissionButton.identify(null, "允许访问相机吗？", "Don't allow notifications"))
        assertNull(CameraPermissionButton.identify(null, null, null))
    }

    @Test
    fun onlyDualFacingCamerasSwitchAfterRecording() {
        val back = DuskLens.BACK
        val front = DuskLens.FRONT
        assertEquals(back to front, recordingLenses(setOf(front, back)))
        assertEquals(back to back, recordingLenses(setOf(back)))
        assertEquals(front to front, recordingLenses(setOf(front)))
        assertThrows(AssertionError::class.java) { recordingLenses(emptySet()) }
    }
}
