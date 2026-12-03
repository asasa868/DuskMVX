package com.lzq.dawn.util.toast

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * @projectName com.lzq.dawn.util.toast
 * @author Lzq
 * @description: 框架内置的轻量 Toast 门面，避免运行时依赖第三方 JitPack 组件。
 *
 * 必须在应用初始化时调用 [init]；未初始化时 [show] 直接忽略，不抛出异常。
 */
object ToastUtils {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var application: Application? = null

    /**
     * 保存应用上下文；重复调用以最后一次为准。
     */
    @JvmStatic
    fun init(application: Application) {
        this.application = application
    }

    internal fun applicationForInitialization(): Application? = application

    internal fun restoreApplicationForInitialization(application: Application?) {
        this.application = application
    }

    /**
     * 在主线程显示短 Toast；非主线程调用会自动切回主线程。
     */
    @JvmStatic
    fun show(message: CharSequence?) {
        val text = message?.toString()?.takeIf { it.isNotBlank() } ?: return
        val context = application ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        } else {
            mainHandler.post { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
        }
    }

    /**
     * 通过字符串资源显示短 Toast。
     */
    @JvmStatic
    fun show(resId: Int) {
        show(application?.getString(resId))
    }
}
