/**
 * @projectName com.example.duskmvx.wanandroid.ui.visual
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.10.0
 * @description: 桌面预览截图
 *
 * 将真实桌面布局放入宿主视图，验证文本可读与跳转入口。
 */
package com.example.duskmvx.wanandroid.ui.visual

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.descendants
import androidx.glance.appwidget.composeForPreview
import com.lzq.dusk.ui.widget.*
import kotlinx.coroutines.runBlocking

private class PreviewCard : DuskLinkWidget() {
    override fun preview(context: Context) = DuskWidgetLink(
        title = "山谷日出",
        description = "轻触打开画廊",
        target = Intent(context, Activity::class.java),
        backgroundColor = Color(0xFF14564D),
        contentColor = Color.White,
    )
    override suspend fun load(context: Context) = preview(context)
}

@Composable
internal fun WidgetScene() {
    val scale = LocalDensity.current.fontScale
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.padding(24.dp)) {
        AndroidView(modifier = Modifier.fillMaxWidth().height(156.dp), factory = { context ->
            val config = Configuration(context.resources.configuration).apply { fontScale = scale }
            val host = context.createConfigurationContext(config)
            val views = runBlocking { PreviewCard().composeForPreview(host, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) }
            val frame = FrameLayout(host)
            frame.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            frame.addView(views.apply(host, frame))
            check(frame.descendants.filterIsInstance<TextView>().any { it.text.toString() == "轻触打开画廊" })
            frame
        })
    }
}
