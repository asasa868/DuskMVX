/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 图片压缩与 EXIF 校正
 *
 * 所有输出都写入 `cache/dusk-images` 下的新文件，原图只读不改写。
 * EXIF 读取使用 AndroidX ExifInterface：格式覆盖比平台实现更完整，且可在 JVM 测试中验证。
 */
package com.lzq.dusk.media.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.annotation.WorkerThread
import androidx.exifinterface.media.ExifInterface
import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 图片处理入口。 */
object DuskImages {
    private val sequence = AtomicLong()

    /**
     * 压缩图片并校正 EXIF 方向，输出到 `cache/dusk-images`。
     * 协程入口可在任意线程调用，实际编解码与写盘会自动切到 IO 调度器。
     *
     * @return 新文件的 `file://` Uri。
     * @throws IllegalArgumentException 源地址无法解码或不是图片。
     * @throws IOException 输出编码或写盘失败。
     */
    suspend fun compress(
        context: Context,
        source: Uri,
        options: DuskImageCompressOptions = DuskImageCompressOptions(),
    ): Uri = withContext(Dispatchers.IO) { process(context, source, options) }

    /**
     * 读取图片 EXIF 摘要；不是图片或无法解码时返回空值。
     *
     * 方向与拍摄时间来自 EXIF，宽高来自实际解码边界，因此没有 EXIF 的有效图片也会返回结果。
     */
    @WorkerThread
    fun readExif(context: Context, source: Uri): DuskExif? {
        val bounds = readBounds(context, source) ?: return null
        val exif = openExif(context, source)
        val orientation = normalizeOrientation(
            exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ?: ExifInterface.ORIENTATION_NORMAL,
        )
        val dateTime = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.takeIf { it.isNotBlank() }
            ?: exif?.getAttribute(ExifInterface.TAG_DATETIME)?.takeIf { it.isNotBlank() }
        val latLong = exif?.getLatLong()
        return DuskExif(
            orientation = orientation,
            width = bounds.first,
            height = bounds.second,
            dateTime = dateTime,
            latitude = latLong?.getOrNull(0),
            longitude = latLong?.getOrNull(1),
        )
    }

    /**
     * 按 EXIF 方向校正并输出新文件，缩放与编码参数同 [compress]。
     * 协程入口可在任意线程调用，实际编解码与写盘会自动切到 IO 调度器。
     *
     * @throws IllegalArgumentException 源地址无法解码或不是图片。
     * @throws IOException 输出编码或写盘失败。
     */
    suspend fun rotateByExif(
        context: Context,
        source: Uri,
        options: DuskImageCompressOptions = DuskImageCompressOptions(),
    ): Uri = withContext(Dispatchers.IO) { process(context, source, options) }

    /** 返回默认输出目录：`context.cacheDir/dusk-images`。 */
    internal fun outputDirectory(context: Context): File = File(context.cacheDir, OUTPUT_DIRECTORY)

    private fun process(context: Context, source: Uri, options: DuskImageCompressOptions): Uri {
        val bounds = readBounds(context, source)
            ?: throw IllegalArgumentException(
                DuskErrorText.resolveKey(context, "dusk_error_image_not_decodable", source),
            )
        val sampleSize = calculateInSampleSize(bounds.first, bounds.second, options.maxDimension)
        val decoded = decode(context, source, sampleSize)
            ?: throw IllegalArgumentException(
                DuskErrorText.resolveKey(context, "dusk_error_image_decode_failed", source),
            )
        var current: Bitmap = decoded
        try {
            val oriented = applyOrientation(current, readOrientation(context, source))
            if (oriented !== current) {
                current.recycle()
                current = oriented
            }
            val scaled = scaleWithin(current, options.maxDimension)
            if (scaled !== current) {
                current.recycle()
                current = scaled
            }
            val directory = outputDirectory(context).apply { mkdirs() }
            val extension = if (options.format == DuskImageFormat.WEBP) "webp" else "jpg"
            val file = File(directory, "dusk-${System.currentTimeMillis()}-${sequence.incrementAndGet()}.$extension")
            FileOutputStream(file).use { output ->
                if (!current.compress(options.format.toCompressFormat(), options.quality, output)) {
                    throw IOException(
                        DuskErrorText.resolveKey(context, "dusk_error_image_encode_failed", source),
                    )
                }
            }
            return Uri.fromFile(file)
        } finally {
            current.recycle()
        }
    }

    private fun readBounds(context: Context, source: Uri): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            openStream(context, source).use { BitmapFactory.decodeStream(it, null, options) }
            if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
        } catch (error: IOException) {
            null
        } catch (error: SecurityException) {
            null
        }
    }

    private fun decode(context: Context, source: Uri, sampleSize: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return try {
            openStream(context, source).use { BitmapFactory.decodeStream(it, null, options) }
        } catch (error: IOException) {
            null
        } catch (error: SecurityException) {
            null
        }
    }

    private fun readOrientation(context: Context, source: Uri): Int = normalizeOrientation(
        openExif(context, source)?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            ?: ExifInterface.ORIENTATION_NORMAL,
    )

    /** 把平台约定的 0（UNDEFINED）统一成 NORMAL，调用方无需区分「缺失」与「未定义」。 */
    private fun normalizeOrientation(value: Int): Int =
        if (value == ExifInterface.ORIENTATION_UNDEFINED) ExifInterface.ORIENTATION_NORMAL else value

    private fun openExif(context: Context, source: Uri): ExifInterface? = try {
        openStream(context, source).use { ExifInterface(it) }
    } catch (error: IOException) {
        null
    } catch (error: SecurityException) {
        null
    }

    private fun openStream(context: Context, source: Uri): InputStream {
        if (source.scheme == "file") {
            val path = source.path ?: throw FileNotFoundException(
                DuskErrorText.resolveKey(
                    context,
                    "dusk_error_image_file_uri_missing_path",
                    source,
                ),
            )
            return File(path).inputStream()
        }
        return context.contentResolver.openInputStream(source)
            ?: throw FileNotFoundException(
                DuskErrorText.resolveKey(
                    context,
                    "dusk_error_image_input_stream_open_failed",
                    source,
                ),
            )
    }

    /** 采样到不小于目标长边的最大 2 的幂，随后再精确缩放，兼顾内存与画质。 */
    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        var currentWidth = width
        var currentHeight = height
        while (currentWidth / 2 >= maxDimension || currentHeight / 2 >= maxDimension) {
            currentWidth /= 2
            currentHeight /= 2
            sample *= 2
        }
        return sample
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleWithin(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun DuskImageFormat.toCompressFormat(): Bitmap.CompressFormat = when (this) {
        DuskImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
        DuskImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }

    private const val OUTPUT_DIRECTORY = "dusk-images"
}
