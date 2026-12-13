/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 通用文件分享 FileProvider
 *
 * 把宿主暂存到 `cache/share` 或 `files/share` 的文件以 `content://` 形式交给其他应用。
 * 必须与媒体、更新用途使用不同的组件类：PackageManager 以组件类名为键登记 Provider，
 * 同一类名声明多个 authority 会被合并成一个组件，其余 authority 只能读到错误的路径表。
 */
package com.lzq.dusk.core.provider

import androidx.core.content.FileProvider

/**
 * 通用文件分享专用的 FileProvider。
 *
 * authority 固定为 `${applicationId}.dusk.share`，路径表为 `res/xml/dusk_share_paths.xml`，
 * 只暴露 `cache/share` 与 `files/share` 两个目录。
 */
class DuskShareFileProvider : FileProvider()
