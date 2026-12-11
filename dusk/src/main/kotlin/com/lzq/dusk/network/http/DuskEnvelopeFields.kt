/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:40
 * @version 2.0.0
 * @description: 可配置的响应信封字段名
 *
 * 真实服务的信封字段并不统一（例如玩安卓使用 `errorCode` / `errorMsg`），
 * 固定按 `code` / `message` / `data` 解码会把未知字段忽略、把失败静默当成成功；
 * 这里把字段名显式建模，宿主按自己的服务端契约声明，框架仍负责统一分类。
 */
package com.lzq.dusk.network.http

/**
 * 响应信封的字段名映射。
 *
 * @param code 业务码字段名。
 * @param message 业务提示字段名。
 * @param data 业务数据字段名。
 */
data class DuskEnvelopeFields(
    val code: String = "code",
    val message: String = "message",
    val data: String = "data",
) {
    init {
        require(code.isNotBlank()) { "信封业务码字段名不得为空" }
        require(message.isNotBlank()) { "信封提示字段名不得为空" }
        require(data.isNotBlank()) { "信封数据字段名不得为空" }
    }
}
