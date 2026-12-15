/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 候选版媒体体验入口
 *
 * 所有系统操作均由用户触发，返回菜单时释放媒体资源。
 */
package com.example.duskmvx.wanandroid

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import com.lzq.dusk.core.notification.DuskNotifications
import com.lzq.dusk.core.shortcut.DuskShortcuts
import kotlinx.coroutines.launch

// region snippet:media-notice
internal fun readingNotice(context: Context): Notification {
    val open = PendingIntent.getActivity(context, 28, mediaIntent(context, "gallery"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return DuskNotifications.text("画廊已就绪", "从日出到月夜，浏览三幅山景。", android.R.drawable.ic_menu_gallery)
        .setContentIntent(open).setAutoCancel(true)
        .addAction(Notification.Action.Builder(null, "查看画廊", open).build()).build()
}
// endregion snippet:media-notice

class MediaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var page by rememberSaveable { mutableStateOf(intent.getStringExtra("page")) }
            BackHandler(page != null) { page = null }
            MaterialTheme {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    when (page) {
                        "gallery" -> GalleryDemo()
                        "player" -> PlayerDemo()
                        "scan" -> ScanDemo()
                        else -> Menu { page = it }
                    }
                }
            }
        }
    }

    @Composable
    private fun Menu(open: (String) -> Unit) {
        val shortcuts = remember { DuskShortcuts(this) }
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf("") }
        fun send() {
            status = if (DuskNotifications.post(28, readingNotice(this))) "通知已提交" else "请检查通知权限和渠道"
        }
        val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) send() else status = "未允许通知"
        }
        fun shortcut(label: String) = shortcuts.create("reading_gallery", label, android.R.drawable.ic_menu_gallery,
            mediaIntent(this, "gallery"))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("媒体体验", style = MaterialTheme.typography.headlineMedium)
            Button({ open("gallery") }) { Text("山景画廊") }
            Button({ open("player") }) { Text("播放本机音视频") }
            Button({ open("scan") }) { Text("识别二维码") }
            Button({ if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS) else send() }) { Text("发送画廊通知") }
            Button({ scope.launch {
                getSharedPreferences("reading", MODE_PRIVATE).edit().putString("scene", "月光下的群峰").apply()
                ReadingWidget().updateAll(this@MediaActivity)
                status = "已请求刷新，长按桌面可添加小组件"
            } }) { Text("刷新桌面画廊") }
            Button({ status = if (shortcuts.add(shortcut("画廊"))) "已添加" else "系统暂时限制更新" }) { Text("添加画廊快捷方式") }
            Button({ status = when {
                shortcuts.dynamic.none { it.id == "reading_gallery" } -> "请先添加快捷方式"
                shortcuts.update(shortcut("山景画廊")) -> "已更名"
                else -> "系统暂时限制更新"
            } }) { Text("更新快捷方式") }
            Button({ shortcuts.remove("reading_gallery"); status = "已移除动态入口" }) { Text("移除快捷方式") }
            Text(status)
        }
    }
}
