/**
 * @projectName com.lzq.dusk.runtimefixture
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:50
 * @version 2.11.0
 * @description 独立运行观测验收入口
 *
 * 仅消费主库，发布包故意开启开发配置以验证编译期隔离。
 */
package com.lzq.dusk.runtimefixture

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.lifecycleScope
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.panel.DuskRuntimePanel
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.storage.plugin.StoragePlugin
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import kotlinx.coroutines.launch

/** 启动一个只包含主库运行观测入口的验收页面。 */
class RuntimeObserveActivity : ComponentActivity() {
    /** 初始化合成验收环境并显式挂载面板。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin) { debug = true }
            install(NetworkPlugin)
            install(StoragePlugin)
            install(DebugPlugin) { enabled = true }
            install(TelemetryPlugin) { consent = true; slowFrameMillis = 32; mainStallMillis = 200 }
        }
        DuskMVX.activateDeferred()
        if (BuildConfig.DEBUG) lifecycleScope.launch {
            DuskStorageRuntime.dataStore(application, "synthetic-runtime").edit { preferences ->
                repeat(100) { index -> preferences[stringPreferencesKey("fixture-key-$index")] = "synthetic-private-value-$index" }
            }
        }
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides if (intent.getBooleanExtra("rtl", false)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(density.density, intent.getFloatExtra("fontScale", 1f)),
            ) {
                MaterialTheme(colorScheme = if (intent.getBooleanExtra("dark", false)) darkColorScheme() else lightColorScheme()) {
                    Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        if (BuildConfig.DEBUG) DuskRuntimePanel() else {
                            DuskRuntimePanel()
                            Text("发布隔离 enabled=${DuskDebug.enabled} captureActive=${DuskDebug.captureActive} records=${DuskDebug.records().value.size}")
                        }
                    }
                }
            }
        }
    }
}
