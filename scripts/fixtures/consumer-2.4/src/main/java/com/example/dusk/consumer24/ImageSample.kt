/**
 * @projectName com.example.dusk.consumer24
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 2.4 图片压缩与 EXIF 的外部消费示例
 *
 * 输出统一写入 `cache/dusk-images` 下的新文件，原图只读不改写；
 * 方向、拍摄时间与定位都来自 AndroidX ExifInterface。
 */
package com.example.dusk.consumer24

import android.content.Context
import android.net.Uri
import com.lzq.dusk.media.image.DuskExif
import com.lzq.dusk.media.image.DuskImageCompressOptions
import com.lzq.dusk.media.image.DuskImages

/** 图片压缩与 EXIF 的消费示例。 */
object ImageSample {
    // region snippet:image.compress-exif
    /** 压缩到长边 1280、质量 85，并在输出前按 EXIF 方向校正。 */
    suspend fun compress(context: Context, source: Uri): Uri =
        DuskImages.compress(context, source, DuskImageCompressOptions(maxDimension = 1280, quality = 85))

    /** 读取 EXIF 摘要；不是图片或无法解码时返回空值。 */
    fun readExif(context: Context, source: Uri): DuskExif? = DuskImages.readExif(context, source)

    /** 只需要方向校正、不改压缩参数时使用 rotateByExif。 */
    suspend fun rotate(context: Context, source: Uri): Uri = DuskImages.rotateByExif(context, source)
    // endregion
}
