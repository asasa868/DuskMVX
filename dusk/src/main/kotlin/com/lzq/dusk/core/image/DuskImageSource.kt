/**
 * @projectName com.lzq.dusk.core.image
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 界面与宿主共用的图片来源
 *
 * 用目标像素和缓存键读取图片，界面不依赖媒体内核。
 */
package com.lzq.dusk.core.image

import android.graphics.Bitmap

/** 实现负责后台解码、取消传播与位图生命周期。 */
fun interface DuskImageSource {
    suspend fun read(source: String, width: Int, height: Int, cacheKey: String): Bitmap
}
