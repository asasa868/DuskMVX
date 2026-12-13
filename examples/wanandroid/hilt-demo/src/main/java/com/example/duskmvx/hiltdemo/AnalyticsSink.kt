/**
 * @projectName com.example.duskmvx.hiltdemo
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 多绑定接口与实现
 *
 * 演示「一个接口、多个实现、以 Set 注入」：新增渠道只需新增实现并在模块里 @IntoSet 绑定，
 * 消费方 [AnalyticsRegistry] 不需要改动。
 */
package com.example.duskmvx.hiltdemo

import android.content.Context
import android.util.Log
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

/** 埋点出口；每个实现代表一个上报渠道。 */
interface AnalyticsSink {
    /** 渠道名，用于展示注入结果。 */
    val name: String

    /** 上报一条事件。 */
    fun track(event: String)
}

/** 调试日志渠道。 */
class LogAnalyticsSink @Inject constructor() : AnalyticsSink {
    override val name: String = "log"

    override fun track(event: String) {
        Log.d("HiltDemo", "event=$event")
    }
}

/** 本地偏好渠道：用 SharedPreferences 记录最近一次事件，证明实现可以依赖应用上下文。 */
class PreferencesAnalyticsSink @Inject constructor(
    @ApplicationContext private val context: Context,
) : AnalyticsSink {
    override val name: String = "preferences"

    override fun track(event: String) {
        context.getSharedPreferences("hilt-demo", Context.MODE_PRIVATE)
            .edit()
            .putString("last_event", event)
            .apply()
    }
}

/** 把多个实现绑定进 `Set<AnalyticsSink>`；缺失任一实现时 Dagger 在编译期报错。 */
// region snippet:recipes.hilt-into-set
@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds
    @IntoSet
    abstract fun bindLogSink(impl: LogAnalyticsSink): AnalyticsSink

    @Binds
    @IntoSet
    abstract fun bindPreferencesSink(impl: PreferencesAnalyticsSink): AnalyticsSink
}
// endregion snippet:recipes.hilt-into-set
