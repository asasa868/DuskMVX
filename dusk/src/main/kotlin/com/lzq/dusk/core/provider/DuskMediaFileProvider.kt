/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 媒体共享 FileProvider
 *
 * 低版本系统拍照与录像写入应用专属外部目录后，经该 Provider 暴露 `content://`。
 * 必须与更新用途使用不同的组件类：PackageManager 以组件类名为键登记 Provider，
 * 同一类名声明两个 authority 会被合并成一个组件，另一个 authority 只能读到错误的路径表。
 */
package com.lzq.dusk.core.provider

import androidx.core.content.FileProvider

/**
 * 媒体共享专用的 FileProvider。
 *
 * authority 固定为 `${applicationId}.dusk.media`，路径表为 `res/xml/dusk_camera_paths.xml`。
 * 宿主如需覆写共享目录，覆盖该 authority 对应的 meta-data，并保持组件类不变。
 */
class DuskMediaFileProvider : FileProvider()
