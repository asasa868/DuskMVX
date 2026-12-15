/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:41
 * @version 2.8.0
 * @description: 离线山景画廊示例
 *
 * 用本地绘制的日出、暮色和月夜三幅插画演示从文件加载图片，无需外网或存储权限。
 */
package com.example.duskmvx.wanandroid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.lzq.dusk.media.image.DuskImageLoader
import com.lzq.dusk.ui.component.media.DuskGallery
import com.lzq.dusk.ui.component.media.DuskGalleryImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 三张图片均经示例工程的真实加载器解码，缓存被系统回收时可重新绘制。 */
@Composable
internal fun GalleryDemo() {
    val context = LocalContext.current
    val scenes = remember(context) {
        listOf(
            Landscape("dawn", "日出时的青山", 0xFF80C9CE, 0xFFFFE1AF, 0xFF155B60),
            Landscape("dusk", "晚霞中的山谷", 0xFF946AA0, 0xFFFFAF78, 0xFF452D55),
            Landscape("night", "月光下的群峰", 0xFF14284C, 0xFF679EBB, 0xFF102840),
        ).associateBy { Uri.fromFile(File(context.cacheDir, "gallery-${it.name}.png")).toString() }
    }
    val loader = remember(context, scenes) {
        val delegate = coilGalleryLoader(context)
        DuskImageLoader { request ->
            withContext(Dispatchers.IO) {
                val file = File(checkNotNull(Uri.parse(request.source).path))
                scenes.getValue(request.source).prepare(file)
            }
            delegate.load(request)
        }
    }
    DuskGallery(scenes.map { (source, scene) -> DuskGalleryImage(source, scene.description) }, loader)
}

private class Landscape(
    val name: String,
    val description: String,
    private val sky: Long,
    private val horizon: Long,
    private val ridge: Long,
) {
    fun prepare(file: File) {
        if (file.length() > 0) return
        val image = Bitmap.createBitmap(960, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, 500f, sky.toInt(), horizon.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = 0xFFFFF1CA.toInt()
        canvas.drawCircle(if (name == "dusk") 300f else 656f, 243f, 82f, paint)
        paint.color = ridge.toInt()
        repeat(4) { layer ->
            paint.alpha = 64 + layer * 63
            val y = 320f + layer * 100f
            val path = Path().apply {
                moveTo(0f, y)
                quadTo(200f, y - 180f, 465f, y + 18f)
                quadTo(690f, y + 144f, 960f, y - 84f)
                lineTo(960f, 720f)
                lineTo(0f, 720f)
                close()
            }
            canvas.drawPath(path, paint)
        }
        val temporary = File.createTempFile("landscape", ".png", file.parentFile)
        try {
            temporary.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            check(temporary.renameTo(file))
        } finally {
            image.recycle()
            if (temporary.exists()) temporary.delete()
        }
    }
}
