/**
 * @projectName com.lzq.dusk.media.image
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 图片加载与缓存契约
 *
 * 尺寸为目标像素，调用方持有只读位图，缓存淘汰时不能回收仍在展示的图片。
 */
package com.lzq.dusk.media.image

import android.graphics.Bitmap
import com.lzq.dusk.core.image.DuskImageSource
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 缓存按完整请求区分尺寸与来源，内容更新时宿主更换缓存键。 */
data class DuskImageRequest(
    val source: String,
    val width: Int,
    val height: Int,
    val cacheKey: String = source,
) {
    init {
        require(source.isNotBlank() && cacheKey.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_image_source_cache_key_required")
        }
        require(width > 0 && height > 0) {
            DuskErrorText.resolveKey("dusk_error_image_target_dimensions_positive")
        }
    }
}

/** 支持在主线程调用，具体实现负责切换解码线程并透传取消和加载失败。 */
fun interface DuskImageLoader : DuskImageSource {
    override suspend fun read(source: String, width: Int, height: Int, cacheKey: String): Bitmap =
        load(DuskImageRequest(source, width, height, cacheKey))

    suspend fun load(request: DuskImageRequest): Bitmap
}

/** 宿主自行选择内存或磁盘策略，未命中时返回空值。 */
interface DuskImageCache {
    suspend fun get(request: DuskImageRequest): Bitmap?
    suspend fun put(request: DuskImageRequest, bitmap: Bitmap)
    suspend fun clear()
}

/** 在任意加载器外组合缓存，只写入有效结果。 */
fun DuskImageLoader.cached(cache: DuskImageCache): DuskImageLoader = DuskImageLoader { request ->
    currentCoroutineContext().ensureActive()
    cache.get(request)?.takeUnless { it.isRecycled } ?: load(request).also { bitmap ->
        currentCoroutineContext().ensureActive()
        check(!bitmap.isRecycled) {
            DuskErrorText.resolveKey("dusk_error_image_loader_recycled_bitmap")
        }
        cache.put(request, bitmap)
    }
}
