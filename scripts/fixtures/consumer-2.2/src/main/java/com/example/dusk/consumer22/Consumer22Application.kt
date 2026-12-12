/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 23:30
 * @version 2.2.0
 * @description: 外部消费夹具应用入口
 *
 * 默认全装内置插件，只增量覆盖系统 Toast、后台任务、导航与认证；
 * 同时演示宿主自定义 `Configuration.Provider` 的 WorkManager 初始化配方。
 */
package com.example.dusk.consumer22

import android.util.Log
import androidx.work.Configuration
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.auth.credential.DuskAuthenticator
import com.lzq.dusk.auth.plugin.AuthPlugin
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.navigation.config.DuskRouteConfigSource
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.plugin.WorkPlugin

/** 2.2 消费夹具入口：单层 `DuskApplication` + 宿主自定义 WorkManager 配置。 */
class Consumer22Application : DuskApplication(), Configuration.Provider {
    /** 演示用登录态；真实项目替换为会话仓库。 */
    private var signedIn = false

    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.apply {
            // region snippet:upgrade.toast-config
            install(CorePlugin) {
                // 关闭系统 Toast 兜底：没有浮层订阅者时 `Dusk.snackbar` 直接丢弃，不再弹 Toast。
                toastEnabled = false
            }
            // endregion
            // region snippet:work.plugin
            install(WorkPlugin) {
                notificationChannelId = "consumer22_work"
                notificationChannelName = "离线同步"
                maxDownloadRetries = 2
            }
            // endregion
            // region snippet:navigation.plugin-config
            install(NavigationPlugin) {
                // 深链、守卫、H5 白名单、远端配置与页面注册表都在安装期冻结，之后修改配置对象不再生效。
                deepLinks = listOf(articleDeepLink)
                guards = listOf(LoginGuard { signedIn })
                fallbackRoute = HomeRoute
                h5Whitelist = setOf("help.example.com")
                registry = DuskRouteRegistry().apply {
                    register("article", ArticleRoute.serializer())
                    register("settings", SettingsRoute.serializer())
                }
                onUnknownPage = { page, _ -> if (page == "search") HomeRoute else null }
                routeConfigSource = DuskRouteConfigSource { null }
            }
            // endregion
            // region snippet:auth.plugin-config
            install(AuthPlugin) {
                preferImmediatelyAvailableCredentials = true
                allowedAuthenticators = setOf(
                    DuskAuthenticator.BIOMETRIC_STRONG,
                    DuskAuthenticator.DEVICE_CREDENTIAL,
                )
                biometricTitle = "验证身份以继续"
            }
            // endregion
        }
    }

    // region snippet:work.provider
    /**
     * 宿主自定义 WorkManager 配置。
     *
     * 实现 [Configuration.Provider] 后，框架的按需初始化会自动让位：
     * `DuskWork` 首次使用时直接取用这里返回的配置，不会重复初始化。
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder(DuskWork.configuration)
            // 在这里换掉日志级别、线程池或 WorkerFactory（接入依赖注入时必需）。
            .setMinimumLoggingLevel(Log.INFO)
            .build()
    // endregion

    override fun onCreate() {
        super.onCreate()
        // region snippet:work.register-handler
        // 处理器必须在插件安装完成后注册，否则框架无法把队列记录分发给业务。
        DuskWork.registerHandler(FavoriteHandler.ID, FavoriteHandler)
        // endregion
    }
}
