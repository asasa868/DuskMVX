/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:12
 * @version 2.0.0
 * @description: 单层 Compose 页面基类
 *
 * 直接继承 `ComponentActivity`，统一开启沉浸式边到边、主题与语言跟随、
 * 启动画面钩子、权限请求器与受控 `ActivityResult` 启动器；
 * 不引入 `AppCompat`、`Fragment` 或 `ViewBinding`。
 */
package com.lzq.dusk.compose.activity

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.ActivityResultPermissionRequester
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.compose.overlay.DuskOverlayHost
import com.lzq.dusk.compose.overlay.DuskCrashRecoveryHost
import com.lzq.dusk.compose.theme.DuskAppTheme

/**
 * 崩溃恢复待处理时遵守宿主就绪门闩的最长等待（毫秒）。
 *
 * 恢复页会替换业务内容；宿主若把首屏初始化放在业务内容的组合副作用里，严格等待会让恢复页
 * 永远出不来。超过该时长宿主仍未就绪时放行首帧，保证崩溃恢复入口可达。
 */
internal const val CRASH_RECOVERY_HOLD_LIMIT_MILLIS: Long = 2_000L

/** 单层 Compose 页面基类。 */
@MainThread
abstract class DuskComposeActivity : ComponentActivity(), ActivityResultCaller {
    private lateinit var permissionRequesterImpl: ActivityResultPermissionRequester

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (::permissionRequesterImpl.isInitialized) permissionRequesterImpl.onPermissionResult(grants)
    }

    /** 预注册的多权限请求器，宿主可直接交给页面使用。 */
    protected val permissionRequester: PermissionRequester
        get() = permissionRequesterImpl

    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        holdFirstFrameUntilReady()
        permissionRequesterImpl = ActivityResultPermissionRequester(permissionLauncher) { permission ->
            shouldShowRequestPermissionRationale(permission)
        }
        beforeSetContent(savedInstanceState)
        setContent {
            DuskAppTheme {
                DuskCrashRecoveryHost {
                    DuskOverlayHost { content() }
                }
            }
        }
    }

    /** 宿主页面内容。 */
    @UiThread
    @Composable
    protected abstract fun content()

    /**
     * 内容装配前的宿主钩子。
     *
     * 在 `setContent` 之前调用，宿主可在此完成服务地址覆盖、页面模型创建等准备工作；
     * 默认空实现，子类覆写时无需也不应再调用 `setContent`。
     */
    @MainThread
    protected open fun beforeSetContent(savedInstanceState: Bundle?) = Unit

    /**
     * 内容是否已就绪；返回 `false` 时继续拦截首帧，启动画面保持停留。
     *
     * 存在崩溃恢复待处理项时同样遵守本门闩，但最多等待 [CRASH_RECOVERY_HOLD_LIMIT_MILLIS] 毫秒，
     * 超时后首帧照常放行并回调 [onSplashScreenDismissed]。
     */
    @MainThread
    protected open fun isReadyForContent(): Boolean = true

    /** 启动画面退场回调，宿主可在此开始首屏动画或埋点。 */
    @MainThread
    protected open fun onSplashScreenDismissed() = Unit

    /**
     * 用首帧预绘制门闩实现启动画面停留钩子。
     *
     * Android 12 及以上系统启动画面会在首帧绘制后自动退场，这里在内容就绪前持续拦截首帧，
     * 与官方行为一致且不引入 AppCompat 资源依赖。宿主返回 `false` 后，需要在数据就绪时
     * 触发一次重绘（例如修改 `mutableStateOf` 或调用 `window.decorView.invalidate()`）以重新询问。
     *
     * 存在崩溃恢复待处理项时同样遵守 [isReadyForContent]，宿主初始化时序（数据、埋点与首屏动画）
     * 不因崩溃恢复而被绕过；但等待有上限，见 [CRASH_RECOVERY_HOLD_LIMIT_MILLIS]。
     */
    private fun holdFirstFrameUntilReady() {
        val content = findViewById<View>(android.R.id.content) ?: return
        val heldSince = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!isReadyForContent()) {
                    // 只有崩溃恢复待处理才允许超时放行：普通启动下首帧停留完全由宿主决定。
                    val recoveryPending = DuskContainer.current().crashRecovery?.pending?.value != null
                    if (!recoveryPending || SystemClock.uptimeMillis() - heldSince < CRASH_RECOVERY_HOLD_LIMIT_MILLIS) {
                        return false
                    }
                }
                // 此处拿到的观察者才是存活的：`onCreate` 时视图尚未附着，当时登记的临时观察者在
                // 附着时已被合并并作废，沿用它移除会静默失效，导致放行后每一帧都重复回调退场。
                val liveObserver = content.viewTreeObserver
                if (liveObserver.isAlive) liveObserver.removeOnPreDrawListener(this)
                onSplashScreenDismissed()
                return true
            }
        })
    }

    /**
     * 注册受控的 `ActivityResult` 启动器。
     *
     * 必须在页面进入 `STARTED` 之前调用，通常放在字段初始化或 `onCreate` 前段。
     */
    @MainThread
    protected fun <I, O> registerControlledLauncher(
        contract: ActivityResultContract<I, O>,
        onResult: (O) -> Unit,
    ): ActivityResultLauncher<I> = registerForActivityResult(contract, onResult)
}
