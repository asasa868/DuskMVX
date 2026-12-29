/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 图片压缩与 EXIF 数据模型
 */
package com.lzq.dusk.media.image

import com.lzq.dusk.core.i18n.DuskErrorText

/** 压缩输出格式。 */
enum class DuskImageFormat { JPEG, WEBP }

/**
 * 图片压缩参数。
 *
 * @param maxDimension 输出长边上限，必须大于零。
 * @param quality 重编码质量，取值 1..100。
 * @param format 输出格式。
 */
data class DuskImageCompressOptions(
    val maxDimension: Int = 2048,
    val quality: Int = 85,
    val format: DuskImageFormat = DuskImageFormat.JPEG,
) {
    init {
        require(maxDimension > 0) {
            DuskErrorText.resolveKey("dusk_error_image_max_dimension_positive", maxDimension)
        }
        require(quality in 1..100) {
            DuskErrorText.resolveKey("dusk_error_image_quality_range", quality)
        }
    }
}

/**
 * 图片的 EXIF 摘要。
 *
 * @param orientation EXIF 方向值，缺失时为 [android.media.ExifInterface.ORIENTATION_NORMAL]。
 * @param width 解码后的原始宽度（未按方向旋转）。
 * @param height 解码后的原始高度（未按方向旋转）。
 * @param dateTime 拍摄时间原文，缺失时为空。
 * @param latitude GPS 纬度，缺失时为空。
 * @param longitude GPS 经度，缺失时为空。
 */
data class DuskExif(
    val orientation: Int,
    val width: Int,
    val height: Int,
    val dateTime: String?,
    val latitude: Double?,
    val longitude: Double?,
)
