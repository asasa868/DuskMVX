/**
 * @projectName com.lzq.dusk.media.image
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 验证无图片框架时替换加载器与缓存
 *
 * 失败不写缓存，尺寸变化必须重新加载。
 */
package com.lzq.dusk.media.image

import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskImageLoaderTest {
    @Test fun replaceableCacheAndLoader() = runBlocking {
        assertThrows(ClassNotFoundException::class.java) { Class.forName("coil3.ImageLoader") }
        val entries = mutableMapOf<DuskImageRequest, Bitmap>()
        val cache = object : DuskImageCache {
            override suspend fun get(request: DuskImageRequest) = entries[request]
            override suspend fun put(request: DuskImageRequest, bitmap: Bitmap) { entries[request] = bitmap }
            override suspend fun clear() = entries.clear()
        }
        val request = DuskImageRequest("封面", 20, 30)
        val loader = DuskImageLoader { Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888) }.cached(cache)
        val first = loader.load(request)
        assertSame(first, loader.load(request))
        assertEquals(32, loader.load(request.copy(width = 32)).width)
        cache.clear()
        val failure = runCatching { DuskImageLoader { error("解码失败") }.cached(cache).load(request) }
        assertEquals("解码失败", failure.exceptionOrNull()?.message)
        assertTrue(entries.isEmpty())
        assertNotSame(first, loader.load(request))
        assertThrows(IllegalArgumentException::class.java) { request.copy(height = 0) }
        Unit
    }
}
