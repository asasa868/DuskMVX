/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 宿主图片加载配方
 *
 * 复用进程加载器，以软件位图支持相册导出。
 */
package com.example.duskmvx.wanandroid

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lzq.dusk.media.image.DuskImageLoader

// region snippet:media-coil
internal fun coilGalleryLoader(context: Context): DuskImageLoader {
    val app = context.applicationContext
    val loader = SingletonImageLoader.get(app)
    return DuskImageLoader { image ->
        val request = ImageRequest.Builder(app)
            .data(image.source)
            .size(image.width, image.height)
            .allowHardware(false)
            .memoryCacheKey("dusk:" + image.width + "x" + image.height + ":" + image.cacheKey)
            .diskCacheKey(image.cacheKey)
            .build()
        when (val result = loader.execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }
    }
}
// endregion snippet:media-coil
