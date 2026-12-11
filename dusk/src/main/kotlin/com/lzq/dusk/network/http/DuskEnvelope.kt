/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:12
 * @version 2.0.0
 * @description: 通用响应信封
 *
 * 只描述 `code` / `message` / `data` 三个字段，业务数据由调用方通过
 * `kotlinx.serialization` 序列化器显式给出，因此不需要任何反射或代码生成器。
 */
package com.lzq.dusk.network.http

import kotlinx.serialization.Serializable

/**
 * 通用响应信封。
 *
 * @param T 业务数据类型，允许为空以兼容「成功但无数据」的接口。
 */
@Serializable
data class DuskEnvelope<T>(
    /** 业务码，默认零代表成功。 */
    val code: Int = 0,
    /** 业务提示信息。 */
    val message: String? = null,
    /** 业务数据。 */
    val data: T? = null,
)
