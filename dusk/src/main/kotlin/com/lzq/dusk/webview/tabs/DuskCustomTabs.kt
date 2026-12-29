/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:14
 * @version 2.0.0
 * @description: Custom Tabs 安全兜底打开
 *
 * 只在地址通过策略白名单后交给 `androidx.browser` 打开，
 * 避免把任意 `Intent` 或本地协议透传给外部应用。
 */
package com.lzq.dusk.webview.tabs

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.MainThread
import androidx.browser.customtabs.CustomTabsIntent
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import com.lzq.dusk.webview.core.DuskWebViewRuntime

/** Custom Tabs 打开入口。 */
object DuskCustomTabs {
    /**
     * 使用 Custom Tabs 打开地址。
     *
     * @return 是否成功发起打开；地址被策略拒绝或没有可用浏览器时返回 `false`。
     */
    @MainThread
    fun open(
        context: Context,
        uri: Uri,
        policy: DuskWebViewPolicy = DuskWebViewRuntime.policy(),
    ): Boolean {
        if (!policy.isUrlAllowed(uri.toString())) return false
        return try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            // 非 Activity 上下文必须携带 NEW_TASK，否则系统直接拒绝启动。
            if (context !is Activity) {
                customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            customTabsIntent.launchUrl(context, uri)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
