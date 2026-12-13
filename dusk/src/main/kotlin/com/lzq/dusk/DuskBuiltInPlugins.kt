/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 03:26
 * @version 2.0.0
 * @description: 根包内置插件装配
 *
 * 内核包不能反向导入上层能力包，因此由根包在初始化前把 `Network`、`Storage`、
 * `WebView`、`Work`、`Navigation`、`Auth`、`Media`、`Camera`、`Telemetry`、`Push`、`Debug` 十一个插件登记进内核默认注册表；
 * 登记只追加实例，不执行安装动作。
 */
package com.lzq.dusk

import com.lzq.dusk.auth.plugin.AuthPlugin
import com.lzq.dusk.camera.plugin.CameraPlugin
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.media.plugin.MediaPlugin
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.storage.plugin.StoragePlugin
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.webview.core.WebViewPlugin
import com.lzq.dusk.work.plugin.WorkPlugin

/** 根包内置插件登记器。 */
internal object DuskBuiltInPlugins {
    private val capabilityPlugins: List<DuskPlugin<*>> =
        listOf(
            NetworkPlugin,
            StoragePlugin,
            WebViewPlugin,
            WorkPlugin,
            NavigationPlugin,
            AuthPlugin,
            MediaPlugin,
            CameraPlugin,
            TelemetryPlugin,
            PushPlugin,
            DebugPlugin,
        )

    /** 幂等登记上层能力包插件；已存在的同 id 插件不会被重复追加。 */
    fun ensureRegistered() {
        capabilityPlugins.forEach { plugin ->
            if (DuskDefaultPlugins.find(plugin.id) == null) {
                DuskDefaultPlugins.register(plugin)
            }
        }
    }
}
