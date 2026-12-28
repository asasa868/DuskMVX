/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:22
 * @version 2.1.0
 * @description: 离线操作入队请求
 *
 * 幂等键既是去重依据，也是唯一工作名的一部分；
 * 载荷随 `WorkRequest` 的 `Data` 持久化，必须保持小体积。
 */
package com.lzq.dusk.work.operation

/**
 * 一次离线操作入队请求。
 *
 * @param idempotencyKey 幂等键，同键任务在完成前不会重复入队。
 * @param handlerId 处理该操作的处理器标识，启动恢复窗口结束前须通过 [DuskWork.registerHandler] 注册。
 * @param payload 传给处理器的字符串载荷，通常为小体积 JSON。
 */
data class DuskOperationRequest(
    val idempotencyKey: String,
    val handlerId: String,
    val payload: String = "",
) {
    init {
        require(idempotencyKey.isNotBlank()) { "幂等键不得为空" }
        require(idempotencyKey.length <= MAX_KEY_LENGTH) { "幂等键过长：${idempotencyKey.length}" }
        require(handlerId.isNotBlank()) { "处理器标识不得为空" }
        require(handlerId.length <= MAX_KEY_LENGTH) { "处理器标识过长：${handlerId.length}" }
        val payloadBytes = payload.toByteArray(Charsets.UTF_8).size
        require(payloadBytes <= MAX_PAYLOAD_BYTES) {
            "载荷不得超过 $MAX_PAYLOAD_BYTES 字节，实际为 $payloadBytes 字节；大对象请落盘后只传引用"
        }
    }
}

/** 幂等键与处理器标识的最大长度。 */
private const val MAX_KEY_LENGTH = 256

/** 载荷上限，低于 `Data` 的 10 KiB 上限并留出键名余量。 */
private const val MAX_PAYLOAD_BYTES = 8 * 1024
