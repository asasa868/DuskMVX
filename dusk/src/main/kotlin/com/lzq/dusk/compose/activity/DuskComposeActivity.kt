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
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.lzq.dusk.core.system.ActivityResultPermissionRequester
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.compose.overlay.DuskOverlayHost
import com.lzq.dusk.compose.overlay.DuskCrashRecoveryHost
import com.lzq.dusk.compose.theme.DuskAppTheme

/** 单层 Compose 页面基类。 */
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
    @Composable
    protected abstract fun content()

    /**
     * 内容装配前的宿主钩子。
     *
     * 在 `setContent` 之前调用，宿主可在此完成服务地址覆盖、页面模型创建等准备工作；
     * 默认空实现，子类覆写时无需也不应再调用 `setContent`。
     */
    protected open fun beforeSetContent(savedInstanceState: Bundle?) = Unit

    /** 启动画面是否继续显示；返回 `false` 表示内容已就绪。 */
    protected open fun isReadyForContent(): Boolean = true

    /** 启动画面退场回调，宿主可在此开始首屏动画或埋点。 */
    protected open fun onSplashScreenDismissed() = Unit

    /**
     * 用首帧预绘制门闩实现启动画面停留钩子。
     *
     * Android 12 及以上系统启动画面会在首帧绘制后自动退场，这里在内容就绪前持续拦截首帧，
     * 与官方行为一致且不引入 AppCompat 资源依赖。宿主返回 `false` 后，需要在数据就绪时
     * 触发一次重绘（例如修改 `mutableStateOf` 或调用 `window.decorView.invalidate()`）以重新询问。
     */
    private fun holdFirstFrameUntilReady() {
        val content = findViewById<View>(android.R.id.content) ?: return
        val observer = content.viewTreeObserver
        observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (com.lzq.dusk.Dusk.container().crashRecovery?.pending?.value == null && !isReadyForContent()) return false
                if (observer.isAlive) observer.removeOnPreDrawListener(this)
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
    protected fun <I, O> registerControlledLauncher(
        contract: ActivityResultContract<I, O>,
        onResult: (O) -> Unit,
    ): ActivityResultLauncher<I> = registerForActivityResult(contract, onResult)
}
