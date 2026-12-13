/**
 * @projectName com.example.duskmvx.hiltdemo
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 注入 Set 的消费方
 *
 * `@JvmSuppressWildcards` 保证生成的 JVM 签名是 `Set<AnalyticsSink>` 而不是
 * `Set<? extends AnalyticsSink>`，这是 Dagger 多绑定 Set 注入的必要条件。
 */
package com.example.duskmvx.hiltdemo

import javax.inject.Inject

/**
 * 汇总所有注入渠道。
 *
 * @param sinks Hilt 通过 `@IntoSet` 汇总的全部渠道。
 */
class AnalyticsRegistry @Inject constructor(
    private val sinks: Set<@JvmSuppressWildcards AnalyticsSink>,
) {
    /** 已注入渠道名，排序后便于展示与断言。 */
    val sinkNames: List<String> get() = sinks.map { it.name }.sorted()

    /** 向全部渠道广播一条事件。 */
    fun track(event: String) {
        sinks.forEach { sink -> sink.track(event) }
    }
}
