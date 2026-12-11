/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:40
 * @version 2.0.0
 * @description: 内核插件与核心配置
 *
 * 内核插件负责把调度器、时钟、活动追踪、外观控制与网络监视接入运行时容器，
 * 它是进程策略与调试开关的唯一来源，其余插件默认继承这里的进程策略。
 */
package com.lzq.dusk.core.plugin.builtin

import android.app.Application
import android.content.pm.ApplicationInfo
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.ProcessPolicy
import com.lzq.dusk.core.system.AndroidNetworkMonitor
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.core.util.DuskDispatchers

/**
 * 内核插件配置。
 *
 * [debug] 未显式赋值时由安装阶段根据 `ApplicationInfo.FLAG_DEBUGGABLE` 推导，
 * 因此宿主只需在需要强制覆盖时写一行 `debug = BuildConfig.DEBUG`。
 */
class CoreConfig {
    internal var debugExplicit: Boolean = false

    /** 是否处于调试构建。 */
    var debug: Boolean = true
        set(value) {
            field = value
            debugExplicit = true
        }

    /** 插件的默认进程策略，默认只在主进程装配。 */
    var processPolicy: ProcessPolicy = ProcessPolicy.MAIN_ONLY

    /** 是否自动追踪活动生命周期与前后台状态。 */
    var activityLifecycleTracking: Boolean = true

    /** 是否允许框架使用系统 Toast 兜底提示。 */
    var toastEnabled: Boolean = true

    /** 自定义调度器集合，空值表示使用框架默认实现。 */
    var dispatchers: DuskDispatchers? = null

    /** 自定义时钟，空值表示使用系统墙上时钟。 */
    var clock: DuskClock? = null

    /** 自定义进程名读取方式，便于单元测试隔离多进程判定。 */
    var processNameProvider: ((Application) -> String)? = null
}

/**
 * 内核内置插件。
 *
 * 安装顺序由依赖排序保证最先执行，因此后续插件可以直接使用已经接好的容器基础设施。
 */
object CorePlugin : DuskPlugin<CoreConfig> {
    override val id: String = BuiltInPluginIds.CORE

    override val stage: InitStage = InitStage.STARTUP

    override fun createConfig(): CoreConfig = CoreConfig()

    override fun install(context: DuskPluginContext, config: CoreConfig) {
        val container = context.container
        container.isDebug = resolveDebug(context.application, config)
        container.toastEnabled = config.toastEnabled
        container.application = context.application
        config.dispatchers?.let { container.dispatchers = it }
        config.clock?.let { container.clock = it }
        container.appearanceController.attach(context.application)
        if (config.activityLifecycleTracking) {
            container.activityTracker.attach(context.application)
        }
        val monitor = AndroidNetworkMonitor(context.application)
        container.networkMonitor = monitor
        monitor.start()
        context.onRollback {
            container.application = null
            monitor.stop()
            if (config.activityLifecycleTracking) {
                container.activityTracker.detach(context.application)
            }
            container.appearanceController.detach()
        }
    }

    /** 解析最终的调试开关：显式赋值优先，否则读取应用清单的可调试标记。 */
    internal fun resolveDebug(application: Application, config: CoreConfig): Boolean =
        if (config.debugExplicit) config.debug else isDebuggable(application)

    /** 读取应用清单的可调试标记。 */
    internal fun isDebuggable(application: Application): Boolean =
        (application.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /**
     * 读取当前进程名。
     *
     * 优先使用宿主注入的读取方式；否则读取 `/proc/self/cmdline`，并且只有读到的值
     * 确实属于本应用进程时才采信，否则退化为应用包名（即主进程）。
     *
     * 之所以要给 `/proc` 的结果加归属校验：JVM 单元测试与非 Android 宿主环境里
     * `/proc/self/cmdline` 依然存在，但内容是宿主进程（如 Gradle 测试 JVM 的启动路径），
     * 它既不是应用包名也不是应用子进程名，直接采信会把主进程误判为子进程，
     * 导致所有 `MAIN_ONLY` 插件被跳过。Android 上本应用进程名必为包名或
     * 「包名:后缀」，因此这两条判断足以区分。
     */
    internal fun resolveProcessName(application: Application, config: CoreConfig?): String {
        config?.processNameProvider?.let { return it(application) }
        val packageName = application.packageName
        val candidate = readProcessNameFromCmdline()
        return if (candidate != null && isOwnProcessName(packageName, candidate)) candidate else packageName
    }

    /** 判断进程名是否属于本应用：等于包名，或符合「包名:后缀」的私有子进程命名。 */
    internal fun isOwnProcessName(packageName: String, candidate: String): Boolean =
        candidate == packageName || candidate.startsWith("$packageName:")

    /** 通过 `/proc/self/cmdline` 读取进程名，读取失败时返回空值。 */
    internal fun readProcessNameFromCmdline(): String? = runCatching {
        java.io.File("/proc/self/cmdline").readText().substringBefore('\u0000').trim().ifBlank { null }
    }.getOrNull()
}
