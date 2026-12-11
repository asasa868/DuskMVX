/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 单层 Compose 首页活动
 *
 * 直接继承 `DuskComposeActivity`：沉浸式、全局主题、启动画面门闩与全局弹层宿主全部由框架托管；
 * 页面模型从 `DuskDI` 取得依赖，界面重建时继续持有页面状态。
 */
package com.example.duskmvx.wanandroid

import android.os.Bundle
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.WanCookieJar
import com.example.duskmvx.wanandroid.core.WanClient
import com.example.duskmvx.wanandroid.core.WanViewModel
import com.example.duskmvx.wanandroid.core.ui.WanTheme
import com.lzq.dusk.Dusk
import com.lzq.dusk.compose.activity.DuskComposeActivity
import com.lzq.dusk.find

/** 暮光阅读首页。 */
class MainActivity : DuskComposeActivity() {
    lateinit var model: WanViewModel
        private set

    override fun beforeSetContent(savedInstanceState: Bundle?) {
        (application as WanApplication).configureBaseUrl(intent.getStringExtra("wan_base_url"))
        val app = application as WanApplication
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return WanViewModel(Dusk.find<WanClient>(), Dusk.find<WanCookieJar>(), app.favoriteGateway, app.featureFlags) as T
            }
        }
        model = ViewModelProvider(this, factory)[WanViewModel::class.java]
        // 收藏队列完成事件需要在页面存活期间持续接收，重复调用只注册一次。
        model.watchFavoriteSync()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Composable
    override fun content() {
        val app = application as WanApplication
        val settings by app.storage.settings.collectAsStateWithLifecycle()
        WanTheme(settings) { WanApp(model, calculateWindowSizeClass(this).widthSizeClass) }
    }
}
