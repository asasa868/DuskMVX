/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.7.0
 * @description: 外部消费夹具应用入口
 *
 * 默认全装内置插件，只增量覆盖系统 Toast、后台任务、导航、认证、媒体、相机，
 * 以及 2.4 的域名容灾、埋点、推送与调试（2.7 主机沿用 2.5 的界面库依赖写法）；同时演示宿主自定义
 * `Configuration.Provider` 的 WorkManager 初始化配方。
 */
package com.example.dusk.consumer27

import android.util.Log
import androidx.work.Configuration
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.auth.credential.DuskAuthenticator
import com.lzq.dusk.auth.plugin.AuthPlugin
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.camera.plugin.CameraPlugin
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.media.plugin.MediaPlugin
import com.lzq.dusk.navigation.config.DuskRouteConfigSource
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.plugin.WorkPlugin

/** 2.7 消费夹具入口：单层 `DuskApplication` + 宿主自定义 WorkManager 配置。 */
class Consumer27Application : DuskApplication(), Configuration.Provider {
    /** 演示用登录态；真实项目替换为会话仓库。 */
    private var signedIn = false

    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.apply {
            install(CorePlugin) {
                // 关闭系统 Toast 兜底：没有浮层订阅者时 `Dusk.snackbar` 直接丢弃，不再弹 Toast。
                toastEnabled = false
            }
            install(WorkPlugin) {
                notificationChannelId = "consumer27_work"
                notificationChannelName = "离线同步"
                maxDownloadRetries = 2
            }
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
            install(AuthPlugin) {
                preferImmediatelyAvailableCredentials = true
                allowedAuthenticators = setOf(
                    DuskAuthenticator.BIOMETRIC_STRONG,
                    DuskAuthenticator.DEVICE_CREDENTIAL,
                )
                biometricTitle = "验证身份以继续"
            }
            // region snippet:media.plugin-config
            install(MediaPlugin) {
                // 默认缓存目录为 cacheDir/dusk-media、256 MB、复用网络插件 OkHttpClient；此处按需收窄容量。
                cacheBytes = 128L * 1024L * 1024L
                handleAudioFocus = true
                pauseOnHeadsetUnplug = true
                pauseOnBackground = true
            }
            // endregion
            // region snippet:camera.plugin-config
            install(CameraPlugin) {
                photoQuality = 90
                videoQuality = DuskVideoQuality.HD
            }
            // endregion
            // region snippet:failover.plugin-config
            install(NetworkPlugin) {
                // 只对连接、超时与 DNS 三类传输层失败切域；5xx 与 TLS 错误不切。
                // 冷却结束后按探测间隔半开放行一次主地址，探测成功即恢复。
                failover = DuskFailoverPolicy(
                    backupBaseUrls = listOf("https://backup.example.com/"),
                    cooldownMillis = 60_000L,
                    probeIntervalMillis = 30_000L,
                    maxAttempts = 2,
                )
            }
            // endregion
            // region snippet:telemetry.plugin-config
            install(TelemetryPlugin) {
                // 默认不同意：用户确认隐私政策前不发送事件，也不挂载 JankStats。
                consent = false
                jankStatsEnabled = true
                exposureMinVisibleMillis = 500L
                sinks.add(DuskAnalyticsSink { event ->
                    Log.d("DuskConsumer27", "事件=" + event.name)
                })
            }
            // endregion
            // region snippet:push.plugin-config
            install(PushPlugin) {
                // 推送默认 DEFERRED：宿主确认隐私后再调用 Dusk.activateDeferred()。
                enabled = true
                autoRouteClicks = true
            }
            // endregion
            // region snippet:debug.plugin-config
            install(DebugPlugin) {
                // 空值表示跟随 Core.debug；Release 构建即使显式开启也会被强制关闭。
                enabled = null
                captureLimit = 200
                captureBodyPreviewBytes = 1024
            }
            // endregion
        }
    }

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

    override fun onCreate() {
        super.onCreate()
        // 处理器必须在插件安装完成后注册，否则框架无法把队列记录分发给业务。
        DuskWork.registerHandler(FavoriteHandler.ID, FavoriteHandler)
    }
}
