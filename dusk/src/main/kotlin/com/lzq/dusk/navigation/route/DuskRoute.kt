/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 强类型路由与结果回传契约
 *
 * 路由实现类必须是 `@Serializable` 的 data class / data object，才能随返回栈一起保存与恢复；
 * 结果回传只携带不透明字符串载荷，类型解析由调用方显式传入序列化器完成，框架不做反射。
 */
package com.lzq.dusk.navigation.route

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 强类型路由标记。
 *
 * 实现类必须是 `@Serializable` 的 data class 或 data object，且字段类型本身可序列化，
 * 否则进程重建后无法恢复返回栈。
 */
interface DuskRoute : NavKey

/**
 * 目的地回传结果。
 *
 * @param key 宿主自定义的结果标签，用于日志与宿主侧分流；[DuskNavController.results] 不按键过滤。
 * @param payload 已序列化的结果载荷，空值表示只回传一个无内容信号。
 */
@Serializable
data class DuskRouteResult(val key: String, val payload: String? = null)

/**
 * 计算路由对应的稳定条目标识。
 *
 * 与 Navigation 3 的 `NavEntry.contentKey` 默认值保持一致（`"$key:$kclass"`），
 * 因此同一路由实例在进程重建前后得到相同标识，结果不会投递到错误目的地。
 */
internal fun DuskRoute.routeKey(): String = "$this:${this::class}"
