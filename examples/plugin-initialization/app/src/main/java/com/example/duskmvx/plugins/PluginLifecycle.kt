package com.example.duskmvx.plugins

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.google.auto.service.AutoService
import com.lzq.dawn.base.app.BaseApplicationLifecycle

/** 处理器生成服务注册，由真实服务发现加载；没有额外的应用保留规则。 */
@AutoService(BaseApplicationLifecycle::class)
class PluginLifecycle : BaseApplicationLifecycle {
    override fun attachBaseContext(context: Context?) { ExampleCallbacks.record("attach") }
    override fun onCreate(application: Application) { ExampleCallbacks.record("create") }
    override fun onTerminate(application: Application) { ExampleCallbacks.record("terminate") }
    override fun onLowMemory(application: Application) { ExampleCallbacks.record("lowMemory") }
    override fun onConfigurationChanged(newConfig: Configuration) { ExampleCallbacks.record("configuration") }
    override fun initForeground(): MutableList<() -> String> {
        ExampleCallbacks.record("foregroundRequested")
        return mutableListOf({ ExampleCallbacks.record("foregroundExecuted"); "前台任务已完成" })
    }
    override fun initBackground() { ExampleCallbacks.record("background") }
}

internal object ExampleCallbacks {
    val events = mutableListOf<String>()
    fun record(event: String) { events.add(event) }
}
