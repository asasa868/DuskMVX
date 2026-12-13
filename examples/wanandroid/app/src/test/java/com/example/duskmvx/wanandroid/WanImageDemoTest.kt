/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 图片 EXIF 文案格式化测试
 *
 * 覆盖空结果、完整元数据与缺失拍摄时间/定位三种输出，保证设置页展示稳定。
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.media.image.DuskExif
import org.junit.Assert.assertEquals
import org.junit.Test

class WanImageDemoTest {
    @Test
    fun nullExifReportsUndecodable() {
        assertEquals("不是可解码的图片", WanImageDemo.formatExif(null))
    }

    @Test
    fun fullExifIncludesOrientationSizeTimeAndLocation() {
        val exif = DuskExif(
            orientation = 6,
            width = 800,
            height = 600,
            dateTime = "2026:12:13 10:00:00",
            latitude = 31.2304,
            longitude = 121.4737,
        )

        assertEquals(
            "方向 6 · 800x600 · 时间 2026:12:13 10:00:00 · 位置 31.2304,121.4737",
            WanImageDemo.formatExif(exif),
        )
    }

    @Test
    fun missingDateTimeAndLocationUsePlaceholder() {
        val exif = DuskExif(orientation = 1, width = 10, height = 20, dateTime = null, latitude = null, longitude = null)

        assertEquals("方向 1 · 10x20 · 时间 无 · 位置 无", WanImageDemo.formatExif(exif))
    }
}
