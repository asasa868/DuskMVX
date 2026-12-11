/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 启动配方
 *
 * 零配置启动与 App Startup 协作的可编译示例；两种方式择一，DuskMVX.initialize 本身幂等。
 */
package com.example.duskmvx.wanandroid.core.recipes

import android.app.Application
import android.content.Context
import androidx.startup.Initializer
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.DuskMVX

// region snippet:recipe.zero-config
/** 零配置启动：不覆写任何插件，全部内置能力直接使用安全默认值。 */
class MinimalDuskApplication : DuskApplication()
// endregion

// region snippet:recipe.app-startup
/**
 * App Startup 协作：把框架初始化排进统一依赖图。
 *
 * 使用本类时宿主应继承普通 `Application`，避免与 [DuskApplication] 的默认初始化重复；
 * 即使重复调用，`DuskMVX.initialize` 也会直接返回同一份脱敏快照。
 */
class DuskStartupInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        DuskMVX.initialize(context.applicationContext as Application)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
// endregion
