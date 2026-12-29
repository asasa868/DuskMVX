/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:35
 * @version 2.0.0
 * @description: 全局快捷门面
 *
 * 所有能力都委托给当前 `DuskContainer`，因此测试可整体替换容器获得 100% 隔离；
 * 门面本身不持有任何 `Activity`、`View` 或客户端实例。
 */
package com.lzq.dusk

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.auth.DuskAuth
import com.lzq.dusk.auth.biometric.DuskBiometric
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.camera.DuskCameraProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.notification.DuskNotificationChannels
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.core.system.DuskActivityContract
import com.lzq.dusk.core.ui.DuskSnackbarDuration
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.core.ui.DuskToast
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.media.DuskMedia
import com.lzq.dusk.push.DuskPush
import com.lzq.dusk.telemetry.DuskTelemetry
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import com.lzq.dusk.navigation.DuskNavigation
import kotlin.reflect.KClass
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 一行式全局门面。 */
object Dusk {
    /** 返回当前运行时容器，供高级场景直接使用。 */
    @AnyThread
    fun container(): DuskContainer = DuskContainer.current()

    /** 返回当前依赖容器。 */
    @AnyThread
    fun di(): DuskDI = DuskContainer.current().di

    /** 注册一个已经创建好的实例。 */
    @AnyThread
    fun <T : Any> put(type: KClass<T>, instance: T, tag: String? = null) =
        DuskContainer.current().di.put(type, instance, tag)

    /** 注册懒单例。 */
    @AnyThread
    fun <T : Any> lazyPut(type: KClass<T>, tag: String? = null, factory: () -> T) =
        DuskContainer.current().di.lazyPut(type, tag, factory)

    /** 注册工厂绑定。 */
    @AnyThread
    fun <T : Any> factory(type: KClass<T>, tag: String? = null, factory: () -> T) =
        DuskContainer.current().di.factory(type, tag, factory)

    /** 读取依赖，缺失时抛出明确异常。 */
    @AnyThread
    fun <T : Any> find(type: KClass<T>, tag: String? = null): T = DuskContainer.current().di.find(type, tag)

    /** 读取依赖，缺失时返回空值。 */
    @AnyThread
    fun <T : Any> findOrNull(type: KClass<T>, tag: String? = null): T? = DuskContainer.current().di.findOrNull(type, tag)

    /** 移除依赖绑定。 */
    @AnyThread
    fun <T : Any> remove(type: KClass<T>, tag: String? = null): Boolean = DuskContainer.current().di.remove(type, tag)

    /** 激活延迟阶段插件。 */
    @AnyThread
    fun activateDeferred(): DuskInitializationSnapshot = DuskMVX.activateDeferred()

    /** 返回当前初始化快照。 */
    @AnyThread
    fun snapshot(): DuskInitializationSnapshot = DuskMVX.snapshot()

    /**
     * 投递一条全局提示条。
     *
     * 有订阅者时按原行为投递事件；没有订阅者且 `toastEnabled = true` 时退化为系统 Toast，
     * 避免宿主未挂载浮层时提示丢失。
     */
    @MainThread
    @OptIn(ExperimentalCoroutinesApi::class)
    fun snackbar(
        message: String,
        actionLabel: String? = null,
        duration: DuskSnackbarDuration = DuskSnackbarDuration.SHORT,
    ) {
        val container = DuskContainer.current()
        val controller = container.overlayController
        if (controller.snackbarSubscriberCount.value == 0 && container.toastEnabled) {
            DuskToast.show(container.application, message, long = duration != DuskSnackbarDuration.SHORT)
            return
        }
        controller.showSnackbar(message, actionLabel, duration)
    }

    /**
     * 显示一条系统 Toast。
     *
     * 尚未完成装配或 `toastEnabled = false` 时静默跳过；只使用应用上下文，不持有页面或视图。
     *
     * @param message 提示文案。
     * @param long 是否使用长时长。
     */
    @MainThread
    fun toast(message: String, long: Boolean = false) {
        val container = DuskContainer.current()
        if (!container.toastEnabled) return
        DuskToast.show(container.application, message, long)
    }

    /** 投递一条全局对话框。 */
    @MainThread
    fun dialog(
        message: String,
        title: String? = null,
        confirmLabel: String? = null,
        dismissLabel: String? = null,
        cancellable: Boolean = true,
    ) = DuskContainer.current().overlayController.showDialog(message, title, confirmLabel, dismissLabel, cancellable)

    /** 显示全局加载遮罩。 */
    @MainThread
    fun showLoading(message: String? = null) = DuskContainer.current().overlayController.showLoading(message)

    /** 隐藏全局加载遮罩。 */
    @MainThread
    fun dismissLoading() = DuskContainer.current().overlayController.dismissLoading()

    /** 以强类型契约启动目标页面，返回是否成功发起跳转。 */
    @MainThread
    fun <I : Any, O : Any> to(contract: DuskActivityContract<I, O>, input: I): Boolean =
        DuskContainer.current().activityTracker.start(contract, input)

    /** 关闭全部页面后启动目标页面，返回是否成功发起跳转。 */
    @MainThread
    fun <I : Any, O : Any> offAll(contract: DuskActivityContract<I, O>, input: I): Boolean =
        DuskContainer.current().activityTracker.startAndClearStack(contract, input)

    /** 关闭栈顶页面，返回是否确实关闭了某个页面。 */
    @MainThread
    fun back(): Boolean = DuskContainer.current().activityTracker.finishTop()

    /** 宿主期望的主题模式。 */
    @get:AnyThread
    val themeMode: StateFlow<DuskThemeMode>
        get() = DuskContainer.current().appearanceController.themeMode

    /** 设置宿主期望的主题模式。 */
    @MainThread
    fun setThemeMode(mode: DuskThemeMode) = DuskContainer.current().appearanceController.setThemeMode(mode)

    /** 宿主期望的语言标签，空值表示跟随系统。 */
    @get:AnyThread
    val localeTag: StateFlow<String?>
        get() = DuskContainer.current().appearanceController.localeTag

    /** 设置逐应用语言，传空值恢复跟随系统。 */
    @MainThread
    fun setLocale(tag: String?) = DuskContainer.current().appearanceController.setLocale(tag)

    /** 宿主期望的语言列表，空列表表示跟随系统；第一个元素是界面主语言。 */
    @get:AnyThread
    val appLocales: StateFlow<List<String>>
        get() = DuskContainer.current().appearanceController.appLocales

    /** 设置逐应用语言列表，空列表恢复跟随系统。 */
    @MainThread
    fun setAppLocales(tags: List<String>) = DuskContainer.current().appearanceController.setAppLocales(tags)

    /** 应用当前是否处于前台。 */
    @get:AnyThread
    val isAppForeground: StateFlow<Boolean>
        get() = DuskContainer.current().activityTracker.isAppForeground

    /** 当前是否存在可用网络。 */
    @get:AnyThread
    val isConnected: StateFlow<Boolean>
        get() = DuskContainer.current().networkMonitor.isConnected

    /** 导航能力入口：控制器创建、深链解析与分发。 */
    @AnyThread
    fun navigation(): DuskNavigation = DuskNavigation

    /** 认证能力入口：凭据登录与登出。 */
    @AnyThread
    fun auth(): DuskAuth = DuskAuthRuntime.auth()

    /** 生物识别能力入口。 */
    @AnyThread
    fun biometric(): DuskBiometric = DuskAuthRuntime.biometric()

    /** 媒体能力入口：播放器创建与边播边缓。 */
    @AnyThread
    fun media(): DuskMedia = DuskMedia

    /** 通知能力入口：渠道与分组管理。 */
    @AnyThread
    fun notifications(): DuskNotificationChannels = DuskNotificationChannels

    /** 通用文件分享入口：只允许分享应用内部 `share` 目录中的文件。 */
    @AnyThread
    fun share(): DuskShare = DuskShare

    /** 埋点入口：默认随 DEFERRED 阶段激活，激活前所有发送调用静默丢弃。 */
    @AnyThread
    fun telemetry(): DuskTelemetry = TelemetryRuntime.current()

    /** 推送能力入口：客户端、通知权限与点击深链。 */
    @AnyThread
    fun push(): DuskPush = DuskPush

    /** 调试能力入口：抓包、插件/DI 内省、开关覆盖与诊断导出；Release 下恒为关闭。 */
    @AnyThread
    fun debug(): DuskDebug = DuskDebug

    /** 相机能力入口：取景、拍照与录像。 */
    @AnyThread
    fun camera(): DuskCameraProvider = DuskCameraProvider

    /** 内存压力事件流。 */
    @get:AnyThread
    val memoryTrimEvents: SharedFlow<Int>
        get() = DuskContainer.current().memoryTrimEvents
}

/** 以具体类型注册实例的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> Dusk.put(instance: T, tag: String? = null) = put(T::class, instance, tag)

/** 以具体类型注册懒单例的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> Dusk.lazyPut(tag: String? = null, noinline factory: () -> T) = lazyPut(T::class, tag, factory)

/** 以具体类型注册工厂绑定的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> Dusk.factory(tag: String? = null, noinline factory: () -> T) = factory(T::class, tag, factory)

/** 以具体类型读取依赖的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> Dusk.find(tag: String? = null): T = find(T::class, tag)

/** 以具体类型读取依赖、缺失返回空值的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> Dusk.findOrNull(tag: String? = null): T? = findOrNull(T::class, tag)
