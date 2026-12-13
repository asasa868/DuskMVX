/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 插件模板索引
 *
 * 宿主按需把模板加入自己的 `DuskConfiguration.Builder`，本模块不替宿主做默认注册。
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin

/** 模板清单：三个能力都以 DEFERRED 阶段安装，且不依赖其它插件。 */
object RecipePluginCatalog {
    /** 当前提供的全部插件模板。 */
    val plugins: List<DuskPlugin<*>> = listOf(LocationPlugin, SharePlugin, PayPlugin)

    /**
     * 校验模板 id 不与内置插件冲突。
     *
     * 宿主在注册前调用即可提前发现命名冲突，失败时抛出异常。
     */
    fun requireNoBuiltInConflict() {
        val builtInIds = setOf(
            BuiltInPluginIds.CORE,
            BuiltInPluginIds.LOGGING,
            BuiltInPluginIds.CRASH,
            BuiltInPluginIds.NETWORK,
            BuiltInPluginIds.STORAGE,
            BuiltInPluginIds.WEBVIEW,
            BuiltInPluginIds.WORK,
            BuiltInPluginIds.NAVIGATION,
            BuiltInPluginIds.AUTH,
            BuiltInPluginIds.MEDIA,
            BuiltInPluginIds.CAMERA,
        )
        plugins.forEach { plugin ->
            require(plugin.id !in builtInIds) { "插件 id 与内置插件冲突：${plugin.id}" }
        }
    }
}
