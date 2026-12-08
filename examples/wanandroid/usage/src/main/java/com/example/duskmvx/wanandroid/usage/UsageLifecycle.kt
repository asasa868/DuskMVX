package com.example.duskmvx.wanandroid.usage

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.google.auto.service.AutoService
import com.lzq.dawn.base.app.BaseApplicationLifecycle

/** 公开同坐标处理器生成服务资源，压缩包启动后仍可真实发现此模块。 */
@AutoService(BaseApplicationLifecycle::class)
class UsageLifecycle : BaseApplicationLifecycle {
    override fun attachBaseContext(context: Context?) = Unit
    override fun onCreate(application: Application) = Unit
    override fun onTerminate(application: Application) = Unit
    override fun onLowMemory(application: Application) = Unit
    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun initForeground(): MutableList<() -> String> = mutableListOf({ "API 用法模块" })
    override fun initBackground() = Unit
}
