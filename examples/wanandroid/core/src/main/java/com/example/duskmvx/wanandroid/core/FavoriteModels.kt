/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 收藏请求、同步状态与队列事件模型
 *
 * 收藏队列与界面共用的不可变数据模型；持久化字段、序列化格式和幂等键规则保持与既有载荷一致。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.Serializable

/**
 * 一次收藏变更，也是离线队列的持久化载荷。
 *
 * @param userId 发起操作的用户编号，恢复同步时与当前会话不一致就丢弃。
 * @param identity 文章身份（站内编号或完整链接），也是同篇文章去重的依据。
 * @param baseUrl 入队时的服务地址，调试切换地址后旧任务不再打到新服务。
 * @param desired 期望状态：true 表示收藏，false 表示取消收藏。
 */
@Serializable
data class FavoriteRequest(
    val userId: Int,
    val identity: String,
    val articleId: Int = 0,
    val originId: Int = -1,
    val collectionEntry: Boolean = false,
    val linkOnly: Boolean = false,
    val link: String = "",
    val title: String = "",
    val author: String = "",
    val desired: Boolean = true,
    val baseUrl: String = "",
    /** 目标版本，旧载荷缺失时按 0 处理。 */
    val revision: Long = 0L,
    /** 登录会话代次，旧载荷缺失时按 0 处理。 */
    val sessionGeneration: Long = 0L,
    /** 环境标识，通常为服务地址。 */
    val environment: String = "",
) {
    /** 幂等键：用户 + 文章身份 + 期望状态，重复入队只保留一条。 */
    val idempotencyKey: String
        get() = "favorite:$userId:$identity:" + if (desired) "collect" else "uncollect"

    /**
     * 后台队列使用的键。
     *
     * 框架限制幂等键 256 字符，超长链接改用稳定摘要，保证同一请求重复入队仍能去重。
     */
    fun workKey(): String {
        if (idempotencyKey.length <= MAX_WORK_KEY_LENGTH) return idempotencyKey
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
            .take(32)
        return "favorite:" + userId + ":" + digest + ":" + if (desired) "collect" else "uncollect"
    }

    /** 站内文章编号；站外链接或无效地址返回空值。 */
    fun internalArticleId(): Int? {
        if (linkOnly) return null
        return if (collectionEntry || originId > 0) originId.takeIf { it > 0 } else articleId.takeIf { it > 0 }
    }

    /** 编码为队列载荷。 */
    fun encode(): String = WanJson.encodeToString(serializer(), this)

    companion object {
        /** 框架允许的幂等键长度。 */
        private const val MAX_WORK_KEY_LENGTH = 256

        /** 从队列载荷还原。 */
        fun decode(text: String): FavoriteRequest = WanJson.decodeFromString(serializer(), text)
    }
}

/** 待同步记录的状态。 */
enum class FavoriteSyncState {
    /** 已入队，等待执行或重试。 */
    PENDING,

    /** 正在执行，进程重启后必须重新对账。 */
    EXECUTING,

    /** 服务端确认前暂存的结果。 */
    AWAITING_CONFIRMATION,

    /** 服务端已确认的最终阶段。 */
    CONFIRMED,

    /** 最近一次执行失败，框架仍会按退避重试，也可由用户手动重试。 */
    FAILED,

    /** 仅用于迁移时隔离没有可验证会话的旧记录。 */
    ISOLATED,
}

/** 一条待同步记录。 */
@Serializable
data class FavoritePending(
    val request: FavoriteRequest,
    val state: FavoriteSyncState = FavoriteSyncState.PENDING,
    val message: String = "",
    val revision: Long = request.revision,
    val sessionGeneration: Long = request.sessionGeneration,
    val environment: String = request.environment.ifBlank { request.baseUrl },
    val confirmed: Boolean? = null,
) {
    /** 兼容观察方使用的阶段名称。 */
    val stage: FavoriteSyncState get() = state
    /** 目标状态的便捷读取。 */
    val desired: Boolean get() = request.desired
}

/** 收藏队列事件，供界面刷新列表与提示失败。 */
sealed interface FavoriteEvent {
    /** 服务端已同步成功。 */
    data class Synced(val request: FavoriteRequest) : FavoriteEvent

    /** 一次同步失败，后续可能自动重试。 */
    data class Failed(val request: FavoriteRequest, val message: String) : FavoriteEvent
}
