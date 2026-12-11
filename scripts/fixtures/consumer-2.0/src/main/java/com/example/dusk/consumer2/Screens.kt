/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:20
 * @version 2.0.0
 * @description: 全局弹层与安全 WebView 迁移示例
 *
 * 1.x 的 XML 弹窗与手写 WebView 封装迁移为 `DuskOverlayHost` 与 `DuskSafeWebView`：
 * 弹窗不持有视图句柄，WebView 默认拒绝混合内容与本地文件访问。
 */
package com.example.dusk.consumer2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.Dusk
import com.lzq.dusk.compose.overlay.DuskOverlayHost
import com.lzq.dusk.webview.core.DuskSafeWebView

// region snippet:migration.overlay-host
/** 非 `DuskComposeActivity` 的页面显式挂载浮层宿主，弹窗与提示条同样不持有视图句柄。 */
@Composable
fun OverlayScreen() {
    DuskOverlayHost {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Button(onClick = { Dusk.showLoading("加载中") }) { Text("显示加载") }
        }
    }
}
// endregion

// region snippet:migration.webview
/** 安全 WebView：安全策略、崩溃自愈与加载回调由框架统一托管。 */
@Composable
fun ArticleReader(url: String) {
    DuskSafeWebView(
        url = url,
        modifier = Modifier.fillMaxSize(),
        onPageError = { reason -> Dusk.snackbar(reason) },
    )
}
// endregion
