package com.lzq.dawn

import android.app.Application

/**
 * @projectName DuskMVX
 * @description 插件初始化的单一门面；先收集、校验和冻结，再执行有限安装。
 */
object DuskMVX {
    /** 完整执行配置块后安装；配置错误不触发运行时副作用。 */
    fun initialize(
        application: Application,
        configure: DawnConfiguration.Builder.() -> Unit = {},
    ): DawnInitializationResult {
        val configuration = DawnConfiguration.Builder().apply(configure).build()
        return initialize(application, configuration)
    }

    /** 应用已冻结的配置；重复与冲突通过脱敏结果表达。 */
    fun initialize(application: Application, configuration: DawnConfiguration): DawnInitializationResult =
        DawnInitializationRuntime.initialize(application, configuration)

    /** 只读取进程内状态，不准备日志或访问宿主路径。 */
    fun snapshot(): DawnInitializationSnapshot = DawnInitializationRuntime.snapshot()
}
