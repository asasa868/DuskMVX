/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航内置插件
 *
 * 默认随 `STARTUP` 阶段安装，安装动作只冻结配置与宿主上下文；
 * 远端路由配置刷新投递到后台协程，不创建返回栈、不构造控制器、不阻塞启动。
 */
package com.lzq.dusk.navigation.plugin

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.net.toUri
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.system.DuskUriRouter
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavEvent
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/** 内置导航插件。 */
object NavigationPlugin : DuskPlugin<DuskNavigationConfig> {
    override val id: String = BuiltInPluginIds.NAVIGATION

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskNavigationConfig = DuskNavigationConfig()

    override fun install(context: DuskPluginContext, config: DuskNavigationConfig) {
        DuskNavigationRuntime.install(config.snapshot(), context.application)
        val active = AtomicBoolean(true)
        val mainLooper = Looper.getMainLooper()
        val handler = Handler(mainLooper)
        val mainExecutor = Executor { command ->
            if (Looper.myLooper() == mainLooper) {
                command.run()
            } else if (!handler.post(command)) {
                throw RejectedExecutionException()
            }
        }
        val router = DuskUriRouter { raw ->
            runCatching {
                if (!active.get()) return@DuskUriRouter false
                val route = DuskNavigation.parseDeepLink(raw.toUri()) ?: return@DuskUriRouter false
                val controller = DuskNavigationRuntime.activeController
                val onEvent = if (controller == null) DuskNavigationRuntime.options().onEvent else null
                val onMainThread = Looper.myLooper() == mainLooper
                var handled = false
                mainExecutor.execute {
                    if (!active.get() || DuskNavigationRuntime.activeController !== controller) return@execute
                    runCatching {
                        if (controller == null) {
                            onEvent?.invoke(DuskNavEvent.DeepLinkUnattached(raw))
                        } else {
                            controller.navigate(route)
                            handled = true
                        }
                    }.onFailure { Log.w(TAG, "深链路由失败：$raw", it) }
                }
                // 主线程同步分发；后台调用的成功表示已把命中的路由交给主线程。
                if (onMainThread) handled else controller != null
            }.onFailure { Log.w(TAG, "深链路由失败：$raw", it) }.getOrDefault(false)
        }
        DuskUriRouters.register(router)
        context.onRollback {
            active.set(false)
            DuskUriRouters.unregister(router)
            DuskNavigationRuntime.reset()
        }
    }

    private const val TAG: String = "DuskNavigation"
}
