/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 桌面画廊入口
 *
 * 更新时读取收藏说明，点击后进入媒体页。
 */
package com.example.duskmvx.wanandroid

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.lzq.dusk.ui.widget.DuskLinkWidget
import com.lzq.dusk.ui.widget.DuskWidgetLink

// region snippet:media-widget
class ReadingWidget : DuskLinkWidget() {
    private fun link(context: Context, title: String) = DuskWidgetLink(
        title = title,
        description = "轻触打开画廊",
        target = mediaIntent(context, "gallery"),
        backgroundColor = Color(0xFF14564D),
        contentColor = Color.White,
    )
    override fun preview(context: Context) = link(context, "山谷日出")
    override suspend fun load(context: Context) = link(context,
        context.getSharedPreferences("reading", Context.MODE_PRIVATE).getString("scene", null) ?: "山谷日出")
}

class ReadingReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ReadingWidget()
}
// endregion snippet:media-widget

internal fun mediaIntent(context: Context, page: String) = Intent(context, MediaActivity::class.java)
    .setAction(Intent.ACTION_VIEW).putExtra("page", page)
