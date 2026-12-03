package com.example.duskmvx.plugins

import android.app.Application
import com.lzq.dawn.*

/** 保留宿主应用，在业务初始化序列中显式安装所需插件。 */
class PluginExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initializationResult = DuskMVX.initialize(this, exampleConfiguration())
        check(initializationResult == DawnInitializationResult.APPLIED)
    }

    var initializationResult: DawnInitializationResult? = null
        private set
}

/** 调试与日志是独立选项；未安装日志与安装后关闭属于不同配置。 */
fun exampleConfiguration(): DawnConfiguration = DawnConfiguration.Builder().apply {
    install(Core) { debug = BuildConfig.FRAMEWORK_DEBUG }
    if (BuildConfig.LOGGING_MODE != 0) install(Logging) { enabled = BuildConfig.LOGGING_MODE == 2 }
}.build()

