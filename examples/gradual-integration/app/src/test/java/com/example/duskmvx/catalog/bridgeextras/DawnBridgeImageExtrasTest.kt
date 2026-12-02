package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.lzq.dawn.DawnBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 验证 DawnBridge 图像格式转换保留尺寸与像素内容。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DawnBridgeImageExtrasTest {
    @Before
    fun initializePublishedBridge() {
        DawnBridge.init(RuntimeEnvironment.getApplication(), false)
    }

    @Test
    fun bitmap2BytesOverloadsEncodeDefaultPngAndRequestedJpeg() {
        val source = colorBitmap()
        try {
            val defaultBytes = DawnBridge.bitmap2Bytes(source)!!
            val jpegBytes = DawnBridge.bitmap2Bytes(source, CompressFormat.JPEG, 100)!!
            val defaultDecoded = DawnBridge.bytes2Bitmap(defaultBytes)!!
            val jpegDecoded = DawnBridge.bytes2Bitmap(jpegBytes)!!
            try {
                assertEquals(2, defaultDecoded.width)
                assertEquals(3, defaultDecoded.height)
                assertEquals(Color.RED, defaultDecoded.getPixel(0, 0))
                assertEquals(2, jpegDecoded.width)
                assertEquals(3, jpegDecoded.height)
                assertTrue(jpegBytes.isNotEmpty())
            } finally {
                defaultDecoded.recycle()
                jpegDecoded.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    @Test
    fun bitmap2DrawablePreservesSourceBitmapPixels() {
        val source = colorBitmap()
        try {
            val drawable = DawnBridge.bitmap2Drawable(source)!!
            val decoded = DawnBridge.drawable2Bitmap(drawable)!!
            try {
                assertEquals(2, decoded.width)
                assertEquals(3, decoded.height)
                assertEquals(Color.RED, decoded.getPixel(0, 0))
            } finally {
                decoded.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    @Test
    fun bytes2BitmapDecodesFixedPngAndReturnsNullForEmptyInput() {
        val source = colorBitmap()
        try {
            val bytes = DawnBridge.bitmap2Bytes(source, CompressFormat.PNG, 100)!!
            val decoded = DawnBridge.bytes2Bitmap(bytes)!!
            try {
                assertEquals(2, decoded.width)
                assertEquals(3, decoded.height)
                assertEquals(Color.RED, decoded.getPixel(0, 0))
            } finally {
                decoded.recycle()
            }
        } finally {
            source.recycle()
        }
        assertNull(DawnBridge.bytes2Bitmap(byteArrayOf()))
    }

    @Test
    fun bytes2DrawableDecodesDimensionsAndVisibleColor() {
        val source = colorBitmap()
        try {
            val bytes = DawnBridge.bitmap2Bytes(source, CompressFormat.PNG, 100)!!
            val drawable = DawnBridge.bytes2Drawable(bytes)!!
            val decoded = DawnBridge.drawable2Bitmap(drawable)!!
            try {
                assertEquals(2, decoded.width)
                assertEquals(3, decoded.height)
                assertEquals(Color.RED, decoded.getPixel(0, 0))
            } finally {
                decoded.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    @Test
    fun drawable2BitmapRendersColorDrawableIntoOnePixelBitmap() {
        val drawable = ColorDrawable(Color.MAGENTA)

        val bitmap = DawnBridge.drawable2Bitmap(drawable)!!

        try {
            assertEquals(1, bitmap.width)
            assertEquals(1, bitmap.height)
            assertEquals(Color.MAGENTA, bitmap.getPixel(0, 0))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun drawable2BytesOverloadsEncodeDefaultPngAndRequestedJpeg() {
        val source = colorBitmap()
        val drawable = DawnBridge.bitmap2Drawable(source)!!
        val defaultBytes = DawnBridge.drawable2Bytes(drawable)!!
        val jpegBytes = DawnBridge.drawable2Bytes(drawable, CompressFormat.JPEG, 100)!!
        val defaultDecoded = DawnBridge.bytes2Bitmap(defaultBytes)!!
        val jpegDecoded = DawnBridge.bytes2Bitmap(jpegBytes)!!
        try {
            assertEquals(2, defaultDecoded.width)
            assertEquals(3, defaultDecoded.height)
            assertEquals(Color.RED, defaultDecoded.getPixel(0, 0))
            assertEquals(2, jpegDecoded.width)
            assertEquals(3, jpegDecoded.height)
            assertTrue(jpegBytes.isNotEmpty())
        } finally {
            defaultDecoded.recycle()
            jpegDecoded.recycle()
            source.recycle()
        }
    }

    private fun colorBitmap(): Bitmap = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888).apply {
        setPixel(0, 0, Color.RED)
        setPixel(1, 0, Color.GREEN)
        setPixel(0, 1, Color.BLUE)
        setPixel(1, 1, Color.YELLOW)
        setPixel(0, 2, Color.CYAN)
        setPixel(1, 2, Color.MAGENTA)
    }
}
