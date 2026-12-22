/**
 * @projectName com.example.duskmvx.wanandroid.ui.visual
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:41
 * @version 2.10.0
 * @description: 画廊截图场景
 *
 * 使用固定几何图形与同步内存加载器，使不同语言方向、字号和主题的截图不受网络和时钟影响。
 */
package com.example.duskmvx.wanandroid.ui.visual

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.media.image.DuskImageLoader
import com.lzq.dusk.ui.component.media.DuskGallery
import com.lzq.dusk.ui.component.media.DuskGalleryImage

/** 选中中间页，同时展示两个可用的翻页入口。 */
@Composable
internal fun GalleryScene() {
    val images = listOf(
        DuskGalleryImage("morning", "Morning"),
        DuskGalleryImage("islands", "Sunset over the islands"),
        DuskGalleryImage("night", "Night"),
    )
    val loader = remember {
        val image = Bitmap.createBitmap(360, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, 300f, 0xFF66AFB2.toInt(), 0xFFFFDBA7.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = 0xFFFFFACF.toInt()
        canvas.drawCircle(234f, 170f, 52f, paint)
        paint.color = 0xFF377F85.toInt()
        canvas.drawPath(Path().apply {
            moveTo(0f, 192f)
            quadTo(102f, 291f, 360f, 324f)
            lineTo(0f, 324f)
            close()
        }, paint)
        paint.color = 0xFF113F54.toInt()
        canvas.drawPath(Path().apply {
            moveTo(360f, 218f)
            quadTo(225f, 345f, 0f, 318f)
            lineTo(0f, 480f)
            lineTo(360f, 480f)
            close()
        }, paint)
        DuskImageLoader { image }
    }
    Column(Modifier.padding(16.dp)) {
        Text("Coastal light", style = MaterialTheme.typography.headlineSmall)
        DuskGallery(images, loader, initialPage = 1)
    }
}
