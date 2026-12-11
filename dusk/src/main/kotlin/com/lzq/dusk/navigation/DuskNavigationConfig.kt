/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航插件配置与运行时
 *
 * 本里程碑只冻结深链、守卫与事件回调；路由配置源、payload 解析与 H5 目的地属于后续里程碑。
 * 安装动作只保存不可变快照，不创建返回栈、不读磁盘、不发起网络请求。
 */
package com.lzq.dusk.navigation

/** 导航插件配置，宿主在 `install(NavigationPlugin)` 中微调。 */
class DuskNavigationConfig {
    /** 深链规则，按声明顺序匹配。 */
    var deepLinks: List<DuskDeepLink> = emptyList()

    /** 导航守卫链，按声明顺序执行。 */
    var guards: List<DuskNavGuard> = emptyList()

    /** 可观测事件回调，只上报守卫异常、重定向超限与深链无控制器三类事件。 */
    var onEvent: ((DuskNavEvent) -> Unit)? = null

    /** 冻结为不可变快照，后续宿主修改不会影响运行时。 */
    internal fun snapshot(): DuskNavigationOptions = DuskNavigationOptions(
        deepLinks = deepLinks.toList(),
        guards = guards.toList(),
        onEvent = onEvent,
    )
}

/** 安装后冻结的导航配置。 */
internal class DuskNavigationOptions(
    val deepLinks: List<DuskDeepLink> = emptyList(),
    val guards: List<DuskNavGuard> = emptyList(),
    val onEvent: ((DuskNavEvent) -> Unit)? = null,
)

/**
 * 导航运行时状态。
 *
 * 只保存已安装配置与当前挂载的控制器引用，不持有任何页面或返回栈实例。
 */
internal object DuskNavigationRuntime {
    private val lock = Any()
    private var installedOptions = DuskNavigationOptions()

    @Volatile
    private var controller: DuskNavController? = null

    /** 是否已安装导航插件。 */
    var isInstalled: Boolean = false
        private set

    /** 当前挂载的控制器，用于深链分发。 */
    val activeController: DuskNavController?
        get() = controller

    /** 读取已安装配置，未安装时返回空配置。 */
    fun options(): DuskNavigationOptions = synchronized(lock) { installedOptions }

    /** 安装插件配置；覆盖旧配置但不触碰已有控制器。 */
    fun install(options: DuskNavigationOptions) {
        synchronized(lock) {
            installedOptions = options
            isInstalled = true
        }
    }

    /** 绑定当前控制器，重复绑定以最后一次为准。 */
    fun attach(target: DuskNavController) {
        controller = target
    }

    /** 解绑控制器；只有仍是同一个实例时才清空。 */
    fun detach(target: DuskNavController) {
        if (controller === target) controller = null
    }

    /** 回滚安装状态，供事务回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            installedOptions = DuskNavigationOptions()
            isInstalled = false
        }
        controller = null
    }
}
