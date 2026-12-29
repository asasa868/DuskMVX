/**
 * @projectName com.lzq.dusk.ui.widget
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.10.0
 * @description: 桌面快捷卡片
 *
 * 宿主提供标题、说明、目标和可选颜色；未传颜色时沿用 Glance 主题，桌面和预览共用布局。
 */
package com.lzq.dusk.ui.widget

import androidx.annotation.UiThread
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceTheme
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lzq.dusk.ui.token.resolveDuskUiError

/** 每次刷新重新读取内容。使用显式跳转，避免隐式匹配其他应用。 */
abstract class DuskLinkWidget : GlanceAppWidget() {
    abstract suspend fun load(context: Context): DuskWidgetLink
    abstract fun preview(context: Context): DuskWidgetLink

    final override suspend fun provideGlance(context: Context, id: GlanceId) {
        val link = load(context)
        provideContent { LinkCard(link) }
    }

    final override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val link = preview(context)
        provideContent { LinkCard(link) }
    }
}

/**
 * 桌面快捷入口数据。
 *
 * @param title 标题文案。
 * @param description 说明文案。
 * @param target 明确指向应用内页面的跳转意图。
 * @param backgroundColor 宿主指定的背景色，为空时沿用 Glance 主题表面色。
 * @param contentColor 宿主指定的内容色，为空时沿用 Glance 主题内容色。
 */
class DuskWidgetLink @JvmOverloads constructor(
    val title: String,
    val description: String,
    val target: Intent,
    val backgroundColor: Color? = null,
    val contentColor: Color? = null,
) {
    init {
        require(title.isNotBlank() && description.isNotBlank()) {
            resolveDuskUiError(null, "dusk_ui_error_link_widget_title_description_must_not_empty")
        }
        require(target.component != null) {
            resolveDuskUiError(null, "dusk_ui_error_link_widget_select_explicit_target_destination")
        }
    }
}

@UiThread
@Composable
private fun LinkCard(link: DuskWidgetLink) {
    val background = link.backgroundColor?.let { ColorProvider(it) } ?: GlanceTheme.colors.surface
    val foreground = link.contentColor?.let { ColorProvider(it) } ?: GlanceTheme.colors.onSurface
    Column(GlanceModifier.fillMaxSize().background(background)
        .clickable(actionStartActivity(link.target)).padding(14.dp)) {
        Text(link.title, style = TextStyle(color = foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(link.description, style = TextStyle(color = foreground, fontSize = 14.sp), maxLines = 2)
    }
}
