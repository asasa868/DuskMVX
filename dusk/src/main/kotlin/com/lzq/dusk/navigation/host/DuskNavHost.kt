/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: Compose 导航承载
 *
 * 把 [DuskNavController] 接到 Navigation 3 的 `NavDisplay`：默认附加列表-详情自适应策略，
 * 同时挂载可保存状态与逐条目 ViewModel 装饰器，使每个目的地都能拿到自己的 SavedStateHandle。
 */
package com.lzq.dusk.navigation.host

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.ui.NavDisplay
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavResultStore
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.route.DuskRoute

/** 当前组合树内的导航控制器，供目的地读取宿主提供的控制器。 */
val LocalDuskNavController = staticCompositionLocalOf<DuskNavController?> { null }

/**
 * Compose 导航承载。
 *
 * @param controller 宿主持有的控制器，通常来自 [rememberDuskNavController]。
 * @param modifier 应用到 `NavDisplay` 的修饰符。
 * @param sceneStrategies 宿主追加的场景策略，按声明顺序优先于默认的列表-详情策略。
 * @param entryProvider 目的地注册块，按路由类型或实例提供内容。
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun DuskNavHost(
    controller: DuskNavController,
    modifier: Modifier = Modifier,
    sceneStrategies: List<SceneStrategy<DuskRoute>> = emptyList(),
    entryProvider: EntryProviderScope<DuskRoute>.() -> Unit,
) {
    val listDetail = rememberListDetailSceneStrategy<DuskRoute>()
    val strategies = remember(sceneStrategies, listDetail) { sceneStrategies + listDetail }
    // 参数名与顶层 entryProvider 函数同名，先取别名再显式调用，避免解析歧义。
    val buildEntries = entryProvider
    val provider = androidx.navigation3.runtime.entryProvider<DuskRoute> { buildEntries(this) }

    DisposableEffect(controller) {
        DuskNavigationRuntime.attach(controller)
        onDispose {
            // 宿主离场后取消在途守卫，防止迟到结果修改返回栈。
            controller.cancelPendingNavigations()
            DuskNavigationRuntime.detach(controller)
        }
    }

    CompositionLocalProvider(LocalDuskNavController provides controller) {
        NavDisplay(
            backStack = controller.displayStack,
            modifier = modifier,
            onBack = { controller.pop() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            sceneStrategies = strategies,
            entryProvider = provider,
        )
    }
}

/**
 * 创建并记住一个返回栈控制器。
 *
 * 返回栈由 `rememberNavBackStack` 负责跨配置变更与进程重建恢复；结果邮箱通过
 * `rememberSaveable` 随 SavedState 保存，重建后未消费的结果仍可读取。
 *
 * @param initial 初始返回栈，至少需要一个根目的地。
 */
@Composable
fun rememberDuskNavController(vararg initial: DuskRoute): DuskNavController {
    val rawStack = rememberNavBackStack(*initial)
    val backStack = remember(rawStack) { rawStack.asDuskBackStack() }
    val resultStore = rememberSaveable(saver = DuskNavResultStore.Saver) { DuskNavResultStore() }
    val options = DuskNavigationRuntime.options()
    val controller = remember(backStack, resultStore, options) {
        DuskNavController(
            backStack = backStack,
            resultStore = resultStore,
            guardChain = DuskNavGuardChain(options.guards, onEvent = options.onEvent),
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.close() }
    }
    return controller
}

/**
 * 把 Navigation 3 的开放多态返回栈收敛为路由类型。
 *
 * 运行时是同一个对象（泛型擦除），元素只可能由本包的控制器写入，均已通过 [DuskRoute] 校验。
 */
@Suppress("UNCHECKED_CAST")
private fun NavBackStack<NavKey>.asDuskBackStack(): NavBackStack<DuskRoute> = this as NavBackStack<DuskRoute>
