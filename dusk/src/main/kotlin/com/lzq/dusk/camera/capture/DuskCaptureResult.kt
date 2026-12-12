/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:23
 * @version 2.3.0
 * @description: 拍照与录像结果
 *
 * 结果统一以 `content://` URI 返回，宿主可直接交给图片加载库或播放器。
 */
package com.lzq.dusk.camera.capture

import android.net.Uri

/**
 * 一张已保存的照片。
 *
 * @param uri 可读的 `content://` 地址。
 */
data class DuskCapturedPhoto(val uri: Uri)

/**
 * 一段已保存的录像。
 *
 * @param uri 可读的 `content://` 地址。
 */
data class DuskCapturedVideo(val uri: Uri)
