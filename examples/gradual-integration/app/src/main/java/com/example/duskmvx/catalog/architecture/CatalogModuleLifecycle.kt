package com.example.duskmvx.catalog.architecture

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import java.util.concurrent.CopyOnWriteArrayList

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 用标准服务描述文件注册模块，避免依赖未发布的注解处理器。
 */
class CatalogModuleLifecycle : BaseApplicationLifecycle {
    val events = CopyOnWriteArrayList<String>()
    private var initialized = false

    override fun attachBaseContext(context: Context?) {
        requireNotNull(context) { "模块初始化需要宿主上下文" }
        events += "附加:${context.packageName}"
    }

    override fun onCreate(application: Application) {
        if (!initialized) { initialized = true; events += "创建:${application.packageName}" }
    }

    override fun initForeground(): MutableList<() -> String> = mutableListOf({ events += "前台"; "缓存就绪" })
    override fun initBackground() { check(initialized); events += "后台" }
    override fun onLowMemory(application: Application) { events += "内存不足" }
    override fun onConfigurationChanged(newConfig: Configuration) { events += "配置:${newConfig.fontScale}" }
    override fun onTerminate(application: Application) { initialized = false; events += "终止" }
}
