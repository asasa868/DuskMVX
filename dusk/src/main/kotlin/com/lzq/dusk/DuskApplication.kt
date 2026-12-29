/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:45
 * @version 2.0.0
 * @description: 单层应用基类
 *
 * 严格直接继承 `Application`，只有一层，完全兼容 `@HiltAndroidApp` 等注解处理场景；
 * 子类可以不覆写任何方法直接开箱使用，也可以只覆写 `configureDusk` 做增量定制。
 */
package com.lzq.dusk

import android.app.Application
import android.content.res.Configuration
import androidx.annotation.MainThread
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.di.DuskContainer

/** 框架应用基类。 */
@MainThread
open class DuskApplication : Application() {
    /**
     * 宿主增量配置入口。
     *
     * 默认空实现即代表「全部内置插件使用安全默认值」；覆写时只需写自己关心的插件。
     */
    open fun configureDusk(builder: DuskConfiguration.Builder) = Unit

    override fun onCreate() {
        super.onCreate()
        DuskMVX.initialize(this) { configureDusk(this) }
    }

    /** 把系统内存压力等级转发到全局事件流。 */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        DuskContainer.current().publishMemoryTrim(level)
    }

    /** 把系统配置变化同步到外观控制器。 */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DuskContainer.current().appearanceController.onConfigurationChanged(newConfig)
    }
}
