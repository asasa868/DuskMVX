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

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.Window
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.WanClient
import com.example.duskmvx.wanandroid.core.WanViewModel
import com.example.duskmvx.wanandroid.core.ui.WanTheme
import com.example.duskmvx.wanandroid.core.ui.WanTwilightBrandTheme
import com.example.duskmvx.wanandroid.core.ui.WanTwilightTheme
import com.lzq.dusk.Dusk
import com.lzq.dusk.compose.activity.DuskComposeActivity
import com.lzq.dusk.find
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.ui.theme.DuskUiTheme
import com.lzq.dusk.ui.theme.DuskThemeOptions
import com.lzq.dusk.ui.theme.LocalDuskThemeOptions
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember

private const val PENDING_DEEP_LINK = "wan.pending-deep-link"
internal const val WAN_STARTUP_LOADING_TAG = "wan-startup-loading"
internal const val WAN_STARTUP_FAILED_TAG = "wan-startup-failed"
internal const val WAN_STARTUP_RETRY_TAG = "wan-startup-retry"

/** 暮光阅读首页。 */
class MainActivity : DuskComposeActivity() {
    lateinit var model: WanViewModel
        private set

    /** 待处理的深链，由当前活动的导航控制器消费。 */
    var pendingDeepLink by mutableStateOf<Uri?>(null)
        private set

    internal var readerPageKeyHandler: ((KeyEvent) -> Boolean)? = null

    override fun beforeSetContent(savedInstanceState: Bundle?) {
        // 保留当前回调，未处理的事件直接交回它，避免绕回窗口重复分发。
        window.callback = ReaderPageKeyCallback(checkNotNull(window.callback)) { event ->
            readerPageKeyHandler?.invoke(event) == true
        }
        pendingDeepLink = if (savedInstanceState == null) intent.readerDeepLink()
            else savedInstanceState.getString(PENDING_DEEP_LINK)?.let(Uri::parse)
        acceptDebugOptions(intent)
        (application as WanApplication).configureBaseUrl(intent.getStringExtra("wan_base_url"))
        val app = application as WanApplication
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return WanViewModel(Dusk.find<WanClient>(), Dusk.find<DuskCookieJar>(), app.favoriteGateway, app.featureFlags) as T
            }
        }
        model = ViewModelProvider(this, factory)[WanViewModel::class.java]
        // 收藏队列完成事件需要在页面存活期间持续接收，重复调用只注册一次。
        model.watchFavoriteSync()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = intent.readerDeepLink()
        acceptDebugOptions(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_DEEP_LINK, pendingDeepLink?.toString())
    }

    private fun Intent.readerDeepLink(): Uri? = data?.takeIf { it.scheme.equals("dusk", ignoreCase = true) }

    /** 发布构建忽略帮助页参数。 */
    private fun acceptDebugOptions(intent: Intent) {
        if (BuildConfig.DEBUG) WanLinks.helpUrl = intent.getStringExtra("wan_h5_url")?.takeIf { it.isNotBlank() }
    }

    /** 深链已交给导航宿主，清空避免配置变更后重复跳转。 */
    fun consumeDeepLink() {
        pendingDeepLink = null
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Composable
    override fun content() {
        val app = application as WanApplication
        val startup by app.startupCoordinator.state.collectAsStateWithLifecycle()
        val settings by app.storage.settings.collectAsStateWithLifecycle()
        WanTheme(settings) {
            WanStartupGate(startup, app::retryStartup) {
                val ready = requireNotNull(startup as? WanStartupState.Ready)
                var restoredGeneration by remember(ready.sessionGeneration) { mutableStateOf<Long?>(null) }
                LaunchedEffect(ready.sessionGeneration) {
                    model.applyRestoredSession(ready.sessionGeneration)
                    restoredGeneration = ready.sessionGeneration
                }
                if (restoredGeneration != ready.sessionGeneration) {
                    WanStartupLoading()
                } else {
            // 旧主题继续计算自动时段与动态配色，页面排版和默认品牌交给共享主题。
            val preferenceScheme=MaterialTheme.colorScheme
            val dark=preferenceScheme.background.luminance()<0.5f
            CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(dynamicColor = settings.dynamic)) {
            DuskUiTheme(themeMode=if(dark) DuskThemeMode.DARK else DuskThemeMode.LIGHT) {
                // 主题分支切换时页面必须留在同一个可移动内容里：否则整棵页面组合会被丢弃重建，导航退回首页。
                val page = remember { movableContentOf {
                    val scheme=MaterialTheme.colorScheme
                    SideEffect {
                        @Suppress("DEPRECATION")
                        window.statusBarColor=scheme.background.toArgb()
                        @Suppress("DEPRECATION")
                        window.navigationBarColor=scheme.background.toArgb()
                    }
                    WanApp(model, calculateWindowSizeClass(this).widthSizeClass, pendingDeepLink, ::consumeDeepLink)
                } }
                when {
                    settings.dynamic && android.os.Build.VERSION.SDK_INT>=31 -> page()
                    settings.style=="coral" -> WanTwilightBrandTheme(preferenceScheme.primary,dark,content=page)
                    else -> WanTwilightTheme(dark, content=page)
                }
            }
            }
            }
            }
        }
    }
}

/** 启动门控只依赖应用作用域状态，Activity 重建后继续观察并完成同一轮恢复。 */
@Composable
internal fun WanStartupGate(
    state: WanStartupState,
    onRetry: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (state) {
        WanStartupState.Restoring -> WanStartupLoading()
        is WanStartupState.Failed -> Surface(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag(WAN_STARTUP_FAILED_TAG),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("启动恢复失败", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        startupFailureReason(state.error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.testTag(WAN_STARTUP_RETRY_TAG),
                    ) {
                        Text("重试")
                    }
                }
            }
        }
        is WanStartupState.Ready -> content()
    }
}

/** 首屏恢复期间只展示最小加载态，避免默认设置或空会话先被当成真实状态。 */
@Composable
internal fun WanStartupLoading() {
    Surface(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp).testTag(WAN_STARTUP_LOADING_TAG),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text("正在恢复本地状态", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** 失败页展示可定位原因，空消息回退异常类型名。 */
internal fun startupFailureReason(error: Throwable): String =
    error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName

/** 在正文收到按键前尝试翻页，其余窗口事件原样交回原回调。 */
internal class ReaderPageKeyCallback(
    private val original: Window.Callback,
    private val handlePageKey: (KeyEvent) -> Boolean,
) : Window.Callback by original {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = when (event.keyCode) {
        KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN ->
            handlePageKey(event) || original.dispatchKeyEvent(event)
        else -> original.dispatchKeyEvent(event)
    }
}
