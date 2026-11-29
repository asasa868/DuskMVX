package com.lzq.dawn.util.image

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** 采样解码必须支持不能复位的流，且不夺取调用方的关闭责任。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageStreamCompatibilityTest {
    @Test fun sampledForwardOnlyInputProducesTheExpectedPixelsWithoutClosingTheInput() {
        val source = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.CYAN)
        val bytes = ByteArrayOutputStream().also { source.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val input = object : ByteArrayInputStream(bytes) {
            var closed = false
            override fun markSupported() = false
            override fun reset(): Unit = throw IOException("输入流不能复位")
            override fun close() { closed = true; super.close() }
        }
        var result: Bitmap? = null
        try {
            result = ImageUtils.getBitmap(input, 4, 2)

            assertNotNull(result)
            assertEquals(4, result!!.width)
            assertEquals(2, result.height)
            assertEquals(Color.CYAN, result.getPixel(0, 0))
            assertFalse(input.closed)
        } finally {
            result?.recycle()
            source.recycle()
            input.close()
        }
    }

    @Test fun invalidAndUnreadableInputsReturnNull() {
        val failure = object : InputStream() {
            override fun read(): Int = throw IOException("受控图像读取失败")
        }

        assertNull(ImageUtils.getBitmap(failure, 4, 2))
        assertNull(ImageUtils.getBitmap(ByteArrayInputStream(byteArrayOf(1, 2, 3)), 4, 2))
        assertNull(ImageUtils.getBitmap(null as InputStream?, 4, 2))
    }
}
