/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 图片压缩与 EXIF 行为测试
 *
 * 使用真实位图与文件验证缩放、格式、原图不变、方向校正与异常输入。
 */
package com.lzq.dusk.media.image

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskImagesTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun compressScalesWithinMaxDimensionAndLeavesSourceUntouched() {
        val source = writeImage("source-large.jpg", 400, 200)
        val before = sha256(source)

        val output = runBlocking {
            DuskImages.compress(context, Uri.fromFile(source), DuskImageCompressOptions(maxDimension = 100))
        }
        val file = File(requireNotNull(output.path))

        assertTrue("输出必须存在", file.isFile)
        assertEquals("输出目录必须为 cache/dusk-images", DuskImages.outputDirectory(context), file.parentFile)
        assertEquals("输出扩展名必须为 jpg", "jpg", file.extension)
        assertEquals(100 to 50, bounds(file))
        assertEquals("原图字节不得改变", before, sha256(source))
    }

    @Test
    fun compressSupportsWebpAndUniqueNames() {
        val source = writeImage("source-webp.jpg", 320, 240)

        val first = runBlocking {
            DuskImages.compress(
                context,
                Uri.fromFile(source),
                DuskImageCompressOptions(maxDimension = 160, format = DuskImageFormat.WEBP),
            )
        }
        val second = runBlocking {
            DuskImages.compress(
                context,
                Uri.fromFile(source),
                DuskImageCompressOptions(maxDimension = 160, format = DuskImageFormat.WEBP),
            )
        }

        val firstFile = File(requireNotNull(first.path))
        val secondFile = File(requireNotNull(second.path))
        assertEquals("webp", firstFile.extension)
        assertTrue(firstFile.length() > 0L)
        assertNotEquals("每次输出必须使用唯一文件名", firstFile.absolutePath, secondFile.absolutePath)
        val (width, height) = bounds(firstFile)
        assertTrue("长边必须落在上限内", maxOf(width, height) <= 160)
    }

    @Test
    fun readExifReturnsOrientationDateTimeAndDimensions() {
        val source = writeImage("exif-source.jpg", 40, 20)
        ExifInterface(source.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:13 10:00:00")
            saveAttributes()
        }

        val exif = requireNotNull(DuskImages.readExif(context, Uri.fromFile(source)))

        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, exif.orientation)
        assertEquals(40, exif.width)
        assertEquals(20, exif.height)
        assertEquals("2026:12:13 10:00:00", exif.dateTime)
        assertNull(exif.latitude)
        assertNull(exif.longitude)
    }

    @Test
    fun rotateByExifSwapsDimensionsForRotate90() {
        val source = writeImage("rotate-source.jpg", 60, 30)
        ExifInterface(source.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val before = sha256(source)

        val output = runBlocking {
            DuskImages.rotateByExif(context, Uri.fromFile(source), DuskImageCompressOptions(maxDimension = 100))
        }
        val file = File(requireNotNull(output.path))

        assertEquals("旋转 90 度后宽高必须互换", 30 to 60, bounds(file))
        assertEquals("原图字节不得改变", before, sha256(source))
    }

    @Test
    fun smallImageIsNeitherUpscaledNorRotatedWithoutExif() {
        val source = writeImage("small.jpg", 40, 20)

        val output = runBlocking {
            DuskImages.compress(context, Uri.fromFile(source), DuskImageCompressOptions(maxDimension = 100))
        }

        assertEquals(40 to 20, bounds(File(requireNotNull(output.path))))
        val exif = requireNotNull(DuskImages.readExif(context, Uri.fromFile(source)))
        assertEquals(ExifInterface.ORIENTATION_NORMAL, exif.orientation)
    }

    @Test
    fun nonImageAndMissingSourcesAreRejected() {
        val text = File(context.cacheDir, "not-image.txt").apply { writeText("不是图片") }

        assertNull("非图片不得返回 EXIF", DuskImages.readExif(context, Uri.fromFile(text)))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { DuskImages.compress(context, Uri.fromFile(text)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { DuskImages.compress(context, Uri.fromFile(File(context.cacheDir, "missing.jpg"))) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { DuskImages.rotateByExif(context, Uri.fromFile(text)) }
        }
    }

    @Test
    fun invalidOptionsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { DuskImageCompressOptions(maxDimension = 0) }
        assertThrows(IllegalArgumentException::class.java) { DuskImageCompressOptions(quality = 0) }
        assertThrows(IllegalArgumentException::class.java) { DuskImageCompressOptions(quality = 101) }
    }

    private fun writeImage(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.RED)
        val file = File(context.cacheDir, name)
        FileOutputStream(file).use { output -> bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output) }
        bitmap.recycle()
        return file
    }

    private fun bounds(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        assertTrue("输出必须是可解码图片：${file.name}", options.outWidth > 0 && options.outHeight > 0)
        return options.outWidth to options.outHeight
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
