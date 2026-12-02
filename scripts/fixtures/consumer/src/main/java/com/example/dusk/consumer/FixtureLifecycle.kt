package com.example.dusk.consumer

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.google.auto.service.AutoService
import com.lzq.dawn.base.app.BaseApplicationLifecycle

/** 仅用于验证 dawn 自带 KSP 处理器能按注解生成服务注册文件。 */
@AutoService(BaseApplicationLifecycle::class)
class FixtureLifecycle : BaseApplicationLifecycle {
    override fun attachBaseContext(context: Context?) = Unit
    override fun onCreate(application: Application) = Unit
    override fun onTerminate(application: Application) = Unit
    override fun onLowMemory(application: Application) = Unit
    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun initForeground(): MutableList<() -> String> = mutableListOf()
    override fun initBackground() = Unit
}
