package com.example.duskmvx.migration

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.google.auto.service.AutoService
import com.lzq.dawn.base.app.BaseApplicationLifecycle

/** 用公开处理器生成服务资源，验证缩减后的真实发现。 */
@AutoService(BaseApplicationLifecycle::class)
class MigrationModule : BaseApplicationLifecycle {
    override fun attachBaseContext(context: Context?) = Unit
    override fun onCreate(application: Application) = Unit
    override fun onTerminate(application: Application) = Unit
    override fun onLowMemory(application: Application) = Unit
    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun initForeground(): MutableList<() -> String> = mutableListOf({ "迁移消费者" })
    override fun initBackground() = Unit
}
