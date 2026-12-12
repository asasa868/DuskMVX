/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:27
 * @version 2.3.0
 * @description: 权限状态读取
 *
 * 相机能力只读取当前授权状态，绝不自行弹出权限对话框；请求时机由宿主
 * 通过 `PermissionRequester` 决定，测试用假实现即可覆盖拒绝路径。
 */
package com.lzq.dusk.camera.capture

/** 判断单个权限是否已授权。 */
internal fun interface DuskCameraPermissionChecker {
    /** 返回给定权限当前是否已授予。 */
    fun isGranted(permission: String): Boolean
}
