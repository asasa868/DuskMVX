/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:20
 * @version 2.1.0
 * @description: 系统 Toast 兜底实现
 *
 * 只接受 Application 上下文，不持有任何 Activity 或 View；
 * 非主线程调用经主线程 Handler 转发，保证 Toast 始终在主线程创建与显示。
 */
package com.lzq.dusk.core.ui

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.AnyThread

/** 系统 Toast 的内部执行入口，是否展示由门面按 `toastEnabled` 决定。 */
@AnyThread
internal object DuskToast {
    /** 主线程处理器，首次使用时创建并复用。 */
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * 显示一条系统 Toast。
     *
     * @param application 应用上下文，为空表示框架尚未完成装配，此时静默跳过。
     * @param message 提示文案。
     * @param long 是否使用长时长。
     */
    fun show(application: Application?, message: String, long: Boolean) {
        val context = application ?: return
        val duration = if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, message, duration).show()
        } else {
            mainHandler.post { Toast.makeText(context, message, duration).show() }
        }
    }
}
