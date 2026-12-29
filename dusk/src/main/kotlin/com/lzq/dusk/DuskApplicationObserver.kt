/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:50
 * @version 2.0.0
 * @description: 无法更换基类时的等效托管
 *
 * 通过注册组件回调补齐 `DuskApplication` 的内存压力与配置变化转发，
 * 让必须继承三方 `Application` 的宿主也能获得同等的框架托管能力。
 */
package com.lzq.dusk

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import androidx.annotation.MainThread
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import java.util.concurrent.ConcurrentHashMap

/** 应用托管观察者。 */
object DuskApplicationObserver {
    private val callbacks = ConcurrentHashMap<Application, ComponentCallbacks2>()

    /**
     * 初始化框架并挂载等效托管回调。
     *
     * 重复挂载同一应用时只替换回调，不会重复执行插件。
     */
    @MainThread
    fun attach(
        application: Application,
        configure: DuskConfiguration.Builder.() -> Unit = {},
    ): DuskInitializationSnapshot {
        val snapshot = DuskMVX.initialize(application, configure)
        val previous = callbacks.remove(application)
        if (previous != null) application.unregisterComponentCallbacks(previous)
        val observer = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                DuskContainer.current().publishMemoryTrim(level)
            }

            override fun onConfigurationChanged(newConfig: Configuration) {
                DuskContainer.current().appearanceController.onConfigurationChanged(newConfig)
            }

            override fun onLowMemory() = Unit
        }
        application.registerComponentCallbacks(observer)
        callbacks[application] = observer
        return snapshot
    }

    /** 卸载等效托管回调。 */
    @MainThread
    fun detach(application: Application) {
        callbacks.remove(application)?.let { application.unregisterComponentCallbacks(it) }
    }
}
