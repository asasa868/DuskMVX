/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 图片压缩与 EXIF 演示
 *
 * 生成一张纯色 JPEG 作为输入，压缩与 EXIF 读取都走 2.4 的 `DuskImages`；
 * 文案格式化独立成纯函数，便于 JVM 单测固定输出。
 */
package com.example.duskmvx.wanandroid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.lzq.dusk.media.image.DuskExif
import java.io.File
import java.io.FileOutputStream

/** 图片演示的输入生成与文案格式化。 */
object WanImageDemo {
    private const val DEMO_FILE = "image-demo.jpg"

    /** 生成演示输入图；文件已存在时直接复用。 */
    fun createDemoImage(context: Context): File {
        val file = File(context.cacheDir, DEMO_FILE)
        if (file.isFile && file.length() > 0L) return file
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(0xFF3366CC.toInt())
        FileOutputStream(file).use { output -> bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output) }
        bitmap.recycle()
        return file
    }

    /**
     * 把 EXIF 摘要格式化为一行文案。
     *
     * @param exif 读取结果；为空表示文件不是可解码图片。
     */
    fun formatExif(exif: DuskExif?): String {
        if (exif == null) return "不是可解码的图片"
        val location = if (exif.latitude != null && exif.longitude != null) {
            // 固定 Locale.ROOT，避免小数点随系统语言变化导致展示与断言不一致。
            "%.4f,%.4f".format(java.util.Locale.ROOT, exif.latitude, exif.longitude)
        } else {
            "无"
        }
        return "方向 ${exif.orientation} · ${exif.width}x${exif.height} · 时间 ${exif.dateTime ?: "无"} · 位置 $location"
    }
}
