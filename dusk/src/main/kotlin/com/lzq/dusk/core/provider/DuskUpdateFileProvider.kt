/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 应用内更新 FileProvider
 *
 * 把缓存目录中的安装包以 `content://` 形式交给系统安装器。
 * 必须与媒体共享使用不同的组件类，否则同名组件会被合并，更新 authority 落到媒体路径表，
 * 导致 `FileProvider.getUriForFile` 报路径不在共享范围内。
 */
package com.lzq.dusk.core.provider

import androidx.core.content.FileProvider

/**
 * 应用内更新专用的 FileProvider。
 *
 * authority 固定为 `${applicationId}.dusk.update`，路径表为 `res/xml/dusk_update_paths.xml`，
 * 只暴露缓存目录下的 `dusk-update/`。
 */
class DuskUpdateFileProvider : FileProvider()
